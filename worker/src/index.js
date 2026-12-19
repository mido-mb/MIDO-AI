// MIDO AI — Cloudflare Worker (server mode)
//
// The app never sees a provider API key. A person types a code in the app,
// the app trades that code (plus its Firebase ID token) for a short-lived
// server token here, and this Worker calls Gemini / Groq / OpenRouter /
// Cohere itself with keys held only as Worker secrets.
//
// Everything lives in this one file on purpose: it can be pasted whole into
// the Cloudflare dashboard editor, and `node --test` can import the pure
// functions below without a build step. No dependencies, WebCrypto only.
//
// Secrets (Worker secrets, never in this file, never in git):
//   GEMINI_API_KEY, GROQ_API_KEY, OPENROUTER_API_KEY, COHERE_API_KEY,
//   TOKEN_SECRET, ADMIN_SECRET
// Vars: FIREBASE_PROJECT_ID
// KV binding: MIDO_KV

export const ENGINES = ["gemini", "groq", "openrouter", "cohere"];

// Base64 images make chat bodies big, so the cap is generous but finite.
export const MAX_AI_BODY_BYTES = 10 * 1024 * 1024; // 10 MB
const MAX_SMALL_BODY_BYTES = 16 * 1024;
const TOKEN_LIFETIME_MS = 30 * 24 * 60 * 60 * 1000; // 30 days
const REDEEM_IP_LIMIT_PER_HOUR = 20;
const REDEEM_UID_LIMIT_PER_HOUR = 10;
const ADMIN_FAIL_LIMIT_PER_HOUR = 20;

const PROVIDERS = {
  groq: {
    url: "https://api.groq.com/openai/v1/chat/completions",
    secret: "GROQ_API_KEY",
  },
  openrouter: {
    url: "https://openrouter.ai/api/v1/chat/completions",
    secret: "OPENROUTER_API_KEY",
    extraHeaders: { "HTTP-Referer": "https://mido.ai", "X-Title": "MIDO AI" },
  },
  cohere: {
    url: "https://api.cohere.ai/compatibility/v1/chat/completions",
    secret: "COHERE_API_KEY",
  },
};

const FIREBASE_JWK_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

// Arabic messages the app can show as-is. The code error is deliberately one
// plain sentence for every failure (unknown, full, revoked, expired) so a
// guesser learns nothing from the answer.
export const ERR = {
  badCode: "الكود هذا ما يخدمش. تأكد منو وعاود جرّب.",
  notSignedIn: "لازم تسجل دخولك قبل ما تدخل الكود.",
  badToken: "الجلسة تاعك سالات. عاود أدخل الكود.",
  codeStopped: "الكود تاعك ما عادش يخدم. كلم صاحب التطبيق.",
  engineNotAllowed: "المحرك هذا ما هوش داخل في الكود تاعك.",
  tooManyTries: "جرّبت بزاف مرات. استنى شوية وعاود.",
  bodyTooLarge: "الرسالة كبيرة بزاف. نقص من الصور ولا من حجمها وعاود.",
  badRequest: "الطلب ما هوش صحيح.",
  badModel: "الموديل هذا ما هوش مقبول.",
  engineNotConfigured: "المحرك هذا ما هوش مهيأ في السيرفر دروك.",
  serverNotConfigured: "السيرفر ما هوش مهيأ كامل دروك.",
  providerUnreachable: "ما قدرناش نوصلو للمحرك. عاود جرّب بعد شوية.",
  notFound: "الطريق هذا ما كانش.",
  methodNotAllowed: "الطريقة هذي ما هيش مقبولة هنا.",
  forbidden: "ما عندكش الحق تدير هذي.",
  serverError: "وقع مشكل في السيرفر. عاود جرّب بعد شوية.",
};

// ---------------------------------------------------------------------------
// Pure helpers (exported for the tests)
// ---------------------------------------------------------------------------

const encoder = new TextEncoder();
const decoder = new TextDecoder();

export function base64UrlEncode(bytes) {
  const arr = typeof bytes === "string" ? encoder.encode(bytes) : new Uint8Array(bytes);
  let bin = "";
  for (const b of arr) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function base64UrlDecode(str) {
  const b64 = str.replace(/-/g, "+").replace(/_/g, "/");
  const padded = b64 + "=".repeat((4 - (b64.length % 4)) % 4);
  const bin = atob(padded);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

export async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

// Forgiving on purpose: case, spaces and dashes don't matter, so
// "mido-abcde fghjk" and "MIDOABCDEFGHJK" are the same code.
export function normalizeCode(code) {
  return String(code ?? "").trim().toUpperCase().replace(/[\s-]+/g, "");
}

export async function hashCode(code) {
  return sha256Hex(normalizeCode(code));
}

// 32 characters, no 0/O/1/I to misread. 15 random chars = 75 bits.
const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
export function generateCode(randomBytes = crypto.getRandomValues(new Uint8Array(15))) {
  const chars = [...randomBytes].map((b) => CODE_ALPHABET[b % 32]);
  const groups = [chars.slice(0, 5), chars.slice(5, 10), chars.slice(10, 15)]
    .map((g) => g.join(""));
  return `MIDO-${groups.join("-")}`;
}

export function sanitizeEngines(engines) {
  if (!Array.isArray(engines)) return null;
  const clean = [];
  for (const e of engines) {
    const id = String(e).trim().toLowerCase();
    if (!ENGINES.includes(id)) return null;
    if (!clean.includes(id)) clean.push(id);
  }
  return clean; // [] means all four
}

export function engineAllowed(record, engine) {
  const engines = record?.engines ?? [];
  return engines.length === 0 || engines.includes(engine);
}

export function utcHour(nowMs) {
  return new Date(nowMs).toISOString().slice(0, 13); // 2026-12-19T01
}

// One decision for a set of counters, used by the code-guess and admin
// rate limits.
// entries: [{count, limit}] -> {ok:true} | {ok:false, failedIndex}
export function decideCounters(entries) {
  for (let i = 0; i < entries.length; i++) {
    const { count, limit } = entries[i];
    if (Number.isFinite(limit) && limit >= 0 && count >= limit) {
      return { ok: false, failedIndex: i };
    }
  }
  return { ok: true };
}

// Why a redemption fails stays server-side; the caller answers every failure
// with the same Arabic sentence.
export function decideRedeem(record, uid, nowMs) {
  if (!record) return { ok: false, reason: "unknown" };
  if (record.revoked) return { ok: false, reason: "revoked" };
  if (record.expiresAt && nowMs >= record.expiresAt) return { ok: false, reason: "expired" };
  const uids = record.uids ?? [];
  if (uids.includes(uid)) return { ok: true, needsSeat: false };
  if (uids.length >= record.maxRedemptions) return { ok: false, reason: "full" };
  return { ok: true, needsSeat: true };
}

// Re-checked on every AI call, which is what makes revocation immediate.
export function codeUsableFor(record, uid, nowMs) {
  if (!record || record.revoked) return false;
  if (record.expiresAt && nowMs >= record.expiresAt) return false;
  return (record.uids ?? []).includes(uid);
}

// Deactivation frees the seat instead of burning the code: removing the uid
// unlinks this account, the old server token stops working on the next AI
// call (codeUsableFor re-checks the record), and the code can be redeemed
// again by this person or someone else.
export function removeUidFromRecord(record, uid) {
  const uids = record?.uids ?? [];
  if (!record || !uids.includes(uid)) return { record, removed: false };
  return {
    record: { ...record, uids: uids.filter((u) => u !== uid) },
    removed: true,
  };
}

export function tokenExpiry(record, nowMs) {
  const own = nowMs + TOKEN_LIFETIME_MS;
  return record?.expiresAt ? Math.min(own, record.expiresAt) : own;
}

// Gemini model ids go in the URL path, so this is strict: no slash, no
// traversal, no query tricks. OpenAI-compatible ids ride in the JSON body and
// legitimately contain "/" and ":" (nvidia/nemotron-...:free), so they get a
// wider but still sane pattern.
const GEMINI_MODEL_RE = /^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$/;
const CHAT_MODEL_RE = /^[A-Za-z0-9][A-Za-z0-9._:/-]{0,119}$/;
export function isValidGeminiModel(model) {
  return typeof model === "string" && GEMINI_MODEL_RE.test(model) && !model.includes("..");
}
export function isValidChatModel(model) {
  return typeof model === "string" && CHAT_MODEL_RE.test(model) && !model.includes("..");
}

export function parseGeminiRoute(pathname) {
  const m = pathname.match(
    /^\/ai\/gemini\/models\/([^/:]+):(streamGenerateContent|generateContent)$/,
  );
  if (!m) return null;
  let model;
  try {
    model = decodeURIComponent(m[1]);
  } catch {
    return null;
  }
  if (!isValidGeminiModel(model)) return null;
  return { model, action: m[2] };
}

// ---------------------------------------------------------------------------
// Server token: base64url(payload).base64url(HMAC-SHA256)
// ---------------------------------------------------------------------------

async function hmacKey(secret) {
  return crypto.subtle.importKey(
    "raw",
    encoder.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"],
  );
}

export async function signToken(payload, secret) {
  const body = base64UrlEncode(JSON.stringify(payload));
  const sig = await crypto.subtle.sign("HMAC", await hmacKey(secret), encoder.encode(body));
  return `${body}.${base64UrlEncode(sig)}`;
}

export async function verifyToken(token, secret, nowMs = Date.now()) {
  if (typeof token !== "string") return null;
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const [body, sig] = parts;
  let valid;
  try {
    valid = await crypto.subtle.verify(
      "HMAC",
      await hmacKey(secret),
      base64UrlDecode(sig),
      encoder.encode(body),
    );
  } catch {
    return null;
  }
  if (!valid) return null;
  let payload;
  try {
    payload = JSON.parse(decoder.decode(base64UrlDecode(body)));
  } catch {
    return null;
  }
  if (!payload || typeof payload.uid !== "string" || typeof payload.ch !== "string") return null;
  if (typeof payload.exp !== "number" || nowMs >= payload.exp) return null;
  return payload;
}

// Constant-time enough for a secret comparison: compare hashes, never the
// strings themselves, and never bail out early on a length difference.
export async function secretsMatch(given, expected) {
  if (typeof given !== "string" || typeof expected !== "string" || !expected) return false;
  const [a, b] = await Promise.all([sha256Hex(given), sha256Hex(expected)]);
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

// ---------------------------------------------------------------------------
// Firebase ID token verification
// ---------------------------------------------------------------------------

export function validateFirebaseClaims(payload, projectId, nowSec) {
  if (!payload || typeof payload !== "object") return null;
  const leeway = 60;
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) return null;
  if (payload.aud !== projectId) return null;
  if (typeof payload.exp !== "number" || payload.exp + leeway <= nowSec) return null;
  if (typeof payload.iat !== "number" || payload.iat - 300 > nowSec) return null;
  if (payload.auth_time !== undefined &&
      (typeof payload.auth_time !== "number" || payload.auth_time - 300 > nowSec)) return null;
  const sub = payload.sub;
  if (typeof sub !== "string" || sub.length === 0 || sub.length > 128) return null;
  return sub;
}

let jwkCache = { keys: null, expiresAt: 0 };

async function fetchGoogleJwks() {
  if (jwkCache.keys && Date.now() < jwkCache.expiresAt) return jwkCache.keys;
  const res = await fetch(FIREBASE_JWK_URL);
  if (!res.ok) throw new Error(`jwk fetch ${res.status}`);
  const data = await res.json();
  const maxAge = /max-age=(\d+)/.exec(res.headers.get("cache-control") ?? "");
  jwkCache = {
    keys: data.keys ?? [],
    expiresAt: Date.now() + (maxAge ? Number(maxAge[1]) * 1000 : 60 * 60 * 1000),
  };
  return jwkCache.keys;
}

// Returns the verified uid, or null. The uid always comes out of the signed
// token — nothing the app merely claims is trusted.
export async function verifyFirebaseIdToken(token, projectId, opts = {}) {
  const nowSec = Math.floor((opts.nowMs ?? Date.now()) / 1000);
  if (typeof token !== "string" || !projectId) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  let header, payload;
  try {
    header = JSON.parse(decoder.decode(base64UrlDecode(parts[0])));
    payload = JSON.parse(decoder.decode(base64UrlDecode(parts[1])));
  } catch {
    return null;
  }
  if (header.alg !== "RS256" || typeof header.kid !== "string") return null;
  const uid = validateFirebaseClaims(payload, projectId, nowSec);
  if (!uid) return null;

  const keys = opts.jwks ?? (await fetchGoogleJwks());
  const jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) return null;
  let key;
  try {
    key = await crypto.subtle.importKey(
      "jwk",
      { kty: jwk.kty, n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"],
    );
  } catch {
    return null;
  }
  let valid;
  try {
    valid = await crypto.subtle.verify(
      "RSASSA-PKCS1-v1_5",
      key,
      base64UrlDecode(parts[2]),
      encoder.encode(`${parts[0]}.${parts[1]}`),
    );
  } catch {
    return null;
  }
  return valid ? uid : null;
}

// ---------------------------------------------------------------------------
// HTTP plumbing
// ---------------------------------------------------------------------------

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}
const fail = (message, status) => json({ error: message }, status);

function bearer(request) {
  const header = request.headers.get("authorization") ?? "";
  const m = /^Bearer\s+(.+)$/i.exec(header.trim());
  return m ? m[1].trim() : null;
}

async function readBody(request, maxBytes) {
  const declared = Number(request.headers.get("content-length"));
  if (Number.isFinite(declared) && declared > maxBytes) return { tooLarge: true };
  const buf = await request.arrayBuffer();
  if (buf.byteLength > maxBytes) return { tooLarge: true };
  return { buf };
}

function parseJson(buf) {
  try {
    const value = JSON.parse(decoder.decode(buf));
    return value && typeof value === "object" ? value : null;
  } catch {
    return null;
  }
}

async function readCounter(kv, key) {
  const raw = await kv.get(key);
  const n = Number(raw);
  return Number.isFinite(n) && n > 0 ? Math.floor(n) : 0;
}

// KV has no atomic increment and reads can lag writes, so these counters are
// approximate under concurrency: a burst of parallel requests can slip a few
// past a limit. They stop draining and guessing, they aren't billing-grade.
async function checkAndIncrement(kv, entries) {
  const counts = await Promise.all(entries.map((e) => readCounter(kv, e.key)));
  const decision = decideCounters(entries.map((e, i) => ({ count: counts[i], limit: e.limit })));
  if (!decision.ok) return decision;
  await Promise.all(
    entries.map((e, i) =>
      kv.put(e.key, String(counts[i] + 1), { expirationTtl: e.ttlSeconds }),
    ),
  );
  return { ok: true };
}

const codeKey = (hash) => `code:${hash}`;

async function getRecord(kv, hash) {
  const raw = await kv.get(codeKey(hash));
  if (!raw) return null;
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

async function listRecords(kv) {
  const out = [];
  let cursor;
  do {
    const page = await kv.list({ prefix: "code:", cursor });
    for (const key of page.keys) {
      const hash = key.name.slice("code:".length);
      const record = await getRecord(kv, hash);
      if (record) out.push({ hash, record });
    }
    cursor = page.list_complete ? undefined : page.cursor;
  } while (cursor);
  return out;
}

// ---------------------------------------------------------------------------
// Routes
// ---------------------------------------------------------------------------

async function handleRedeem(request, env) {
  const kv = env.MIDO_KV;
  const now = Date.now();
  const ip = request.headers.get("cf-connecting-ip") ?? "unknown";
  const ipKey = `rl:redeem:ip:${(await sha256Hex(ip)).slice(0, 32)}:${utcHour(now)}`;
  const ipCheck = await checkAndIncrement(kv, [
    { key: ipKey, limit: REDEEM_IP_LIMIT_PER_HOUR, ttlSeconds: 2 * 60 * 60 },
  ]);
  if (!ipCheck.ok) return fail(ERR.tooManyTries, 429);

  let uid;
  try {
    uid = await verifyFirebaseIdToken(bearer(request), env.FIREBASE_PROJECT_ID);
  } catch {
    return fail(ERR.serverError, 502); // Google's keys were unreachable
  }
  if (!uid) return fail(ERR.notSignedIn, 401);

  const uidCheck = await checkAndIncrement(kv, [
    { key: `rl:redeem:uid:${uid}:${utcHour(now)}`, limit: REDEEM_UID_LIMIT_PER_HOUR, ttlSeconds: 2 * 60 * 60 },
  ]);
  if (!uidCheck.ok) return fail(ERR.tooManyTries, 429);

  const { buf, tooLarge } = await readBody(request, MAX_SMALL_BODY_BYTES);
  if (tooLarge) return fail(ERR.badRequest, 413);
  const body = parseJson(buf);
  if (!body || typeof body.code !== "string" || normalizeCode(body.code).length === 0) {
    return fail(ERR.badCode, 403);
  }

  const hash = await hashCode(body.code);
  const record = await getRecord(kv, hash);
  const decision = decideRedeem(record, uid, now);
  if (!decision.ok) return fail(ERR.badCode, 403);

  if (decision.needsSeat) {
    record.uids = [...(record.uids ?? []), uid];
    await kv.put(codeKey(hash), JSON.stringify(record));
  }

  const expiresAt = tokenExpiry(record, now);
  const token = await signToken({ uid, ch: hash, exp: expiresAt }, env.TOKEN_SECRET);
  return json({
    token,
    uid,
    expiresAt,
    engines: record.engines ?? [],
  });
}

async function handleDeactivate(request, env) {
  const kv = env.MIDO_KV;
  const now = Date.now();

  let uid;
  try {
    uid = await verifyFirebaseIdToken(bearer(request), env.FIREBASE_PROJECT_ID);
  } catch {
    return fail(ERR.serverError, 502); // Google's keys were unreachable
  }
  if (!uid) return fail(ERR.notSignedIn, 401);

  // Both proofs must agree: the Firebase token says who is asking, and the
  // server token says which code their activation came from. Nobody can
  // unlink somebody else's account by guessing a code.
  const claims = await verifyToken(request.headers.get("x-mido-token"), env.TOKEN_SECRET, now);
  if (!claims || claims.uid !== uid) return fail(ERR.badToken, 401);

  const uidCheck = await checkAndIncrement(kv, [
    { key: `rl:deactivate:uid:${uid}:${utcHour(now)}`, limit: REDEEM_UID_LIMIT_PER_HOUR, ttlSeconds: 2 * 60 * 60 },
  ]);
  if (!uidCheck.ok) return fail(ERR.tooManyTries, 429);

  const record = await getRecord(kv, claims.ch);
  const { record: updated, removed } = removeUidFromRecord(record, uid);
  if (removed) await kv.put(codeKey(claims.ch), JSON.stringify(updated));

  // Idempotent: deactivating twice, or after an admin already unlinked the
  // seat, still succeeds and the code stays reusable.
  return json({ ok: true, deactivated: true, codeReusable: true });
}

async function handleAi(request, env, url, engine, geminiRoute) {
  const kv = env.MIDO_KV;
  const now = Date.now();

  const claims = await verifyToken(bearer(request), env.TOKEN_SECRET, now);
  if (!claims) return fail(ERR.badToken, 401);

  // The record is the source of truth, not the token, so a revoked code
  // stops working on the very next request.
  const record = await getRecord(kv, claims.ch);
  if (!codeUsableFor(record, claims.uid, now)) return fail(ERR.codeStopped, 403);
  if (!engineAllowed(record, engine)) return fail(ERR.engineNotAllowed, 403);

  const secretName = engine === "gemini" ? "GEMINI_API_KEY" : PROVIDERS[engine].secret;
  const apiKey = env[secretName];
  if (!apiKey) return fail(ERR.engineNotConfigured, 503);

  const { buf, tooLarge } = await readBody(request, MAX_AI_BODY_BYTES);
  if (tooLarge) return fail(ERR.bodyTooLarge, 413);
  const body = parseJson(buf);
  if (!body) return fail(ERR.badRequest, 400);
  if (engine !== "gemini" && !isValidChatModel(body.model)) return fail(ERR.badModel, 400);

  // No app-side cap: the providers' own limits decide. The code-guess and
  // admin rate limits above stay in place.

  let upstreamUrl;
  const headers = { "content-type": "application/json" };
  if (engine === "gemini") {
    // Only alt=sse is forwarded; anything else in the query (a stray key=,
    // say) stays here.
    const alt = url.searchParams.get("alt") === "sse" ? "?alt=sse" : "";
    upstreamUrl =
      `https://generativelanguage.googleapis.com/v1beta/models/` +
      `${encodeURIComponent(geminiRoute.model)}:${geminiRoute.action}${alt}`;
    headers["x-goog-api-key"] = apiKey;
  } else {
    upstreamUrl = PROVIDERS[engine].url;
    headers["authorization"] = `Bearer ${apiKey}`;
    Object.assign(headers, PROVIDERS[engine].extraHeaders ?? {});
  }

  let upstream;
  try {
    upstream = await fetch(upstreamUrl, { method: "POST", headers, body: buf });
  } catch {
    return fail(ERR.providerUnreachable, 502);
  }

  // Streamed straight through, status and all: the app reads SSE lines as
  // they arrive, and its existing HTTP error mapping still sees the
  // provider's real status and error body. Only safe headers come back.
  const responseHeaders = { "cache-control": "no-store" };
  const contentType = upstream.headers.get("content-type");
  if (contentType) responseHeaders["content-type"] = contentType;
  return new Response(upstream.body, { status: upstream.status, headers: responseHeaders });
}

async function requireAdmin(request, env) {
  const given = bearer(request) ?? request.headers.get("x-admin-secret");
  if (await secretsMatch(given, env.ADMIN_SECRET)) return true;
  // Only failures are counted, so the owner never locks himself out by
  // using the admin endpoints a lot.
  const ip = request.headers.get("cf-connecting-ip") ?? "unknown";
  const key = `rl:admin:ip:${(await sha256Hex(ip)).slice(0, 32)}:${utcHour(Date.now())}`;
  const check = await checkAndIncrement(env.MIDO_KV, [
    { key, limit: ADMIN_FAIL_LIMIT_PER_HOUR, ttlSeconds: 2 * 60 * 60 },
  ]);
  return check.ok ? false : "rate-limited";
}

function publicRecord(record) {
  return {
    label: record.label,
    maxRedemptions: record.maxRedemptions,
    redeemedCount: (record.uids ?? []).length,
    engines: record.engines ?? [],
    expiresAt: record.expiresAt ?? null,
    revoked: Boolean(record.revoked),
    createdAt: record.createdAt ?? null,
  };
}

async function handleAdminCreate(request, env) {
  const kv = env.MIDO_KV;
  const { buf, tooLarge } = await readBody(request, MAX_SMALL_BODY_BYTES);
  if (tooLarge) return fail(ERR.badRequest, 413);
  const body = parseJson(buf);
  if (!body || typeof body.label !== "string" || body.label.trim().length === 0) {
    return fail("لازم تعطي اسم للكود (label).", 400);
  }
  const label = body.label.trim().slice(0, 80);

  const maxRedemptions = body.maxRedemptions === undefined ? 1 : Number(body.maxRedemptions);
  if (!Number.isInteger(maxRedemptions) || maxRedemptions < 1 || maxRedemptions > 10000) {
    return fail("maxRedemptions لازم يكون رقم صحيح من 1 لـ 10000.", 400);
  }
  const engines = body.engines === undefined ? [] : sanitizeEngines(body.engines);
  if (!engines) return fail("engines فيها محرك ما نعرفوهش. المسموح: gemini, groq, openrouter, cohere.", 400);

  let expiresAt = null;
  if (body.expiresAt !== undefined && body.expiresAt !== null) {
    expiresAt = Number(body.expiresAt);
    if (!Number.isFinite(expiresAt) || expiresAt <= Date.now()) {
      return fail("expiresAt لازم يكون وقت في المستقبل بالميلي ثانية.", 400);
    }
  } else if (body.expiresInDays !== undefined) {
    const days = Number(body.expiresInDays);
    if (!Number.isFinite(days) || days <= 0) return fail("expiresInDays لازم يكون رقم موجب.", 400);
    expiresAt = Date.now() + days * 24 * 60 * 60 * 1000;
  }

  const existing = await listRecords(kv);
  if (existing.some(({ record }) => record.label === label)) {
    return fail("الاسم هذا مستعمل من قبل. بدّل الاسم باش ما تتخلطش الأكواد.", 409);
  }

  let code;
  if (body.code !== undefined && body.code !== null && body.code !== "") {
    if (typeof body.code !== "string" || normalizeCode(body.code).length < 8) {
      return fail("الكود اللي تخيرو بنفسك لازم يكون 8 حروف على الأقل، وكل ما طوال خير.", 400);
    }
    code = body.code.trim();
    if (await getRecord(kv, await hashCode(code))) {
      return fail("الكود هذا موجود من قبل.", 409);
    }
  } else {
    code = generateCode();
    while (await getRecord(kv, await hashCode(code))) code = generateCode();
  }

  const record = {
    label,
    maxRedemptions,
    uids: [],
    engines,
    expiresAt,
    revoked: false,
    createdAt: Date.now(),
  };
  await kv.put(codeKey(await hashCode(code)), JSON.stringify(record));
  // The one and only time the code itself is shown: KV keeps its hash alone,
  // so nobody (including the owner) can read it back later.
  return json({ code, ...publicRecord(record) }, 201);
}

async function handleAdminRevoke(request, env) {
  const kv = env.MIDO_KV;
  const { buf, tooLarge } = await readBody(request, MAX_SMALL_BODY_BYTES);
  if (tooLarge) return fail(ERR.badRequest, 413);
  const body = parseJson(buf);
  if (!body || (typeof body.code !== "string" && typeof body.label !== "string")) {
    return fail("أعطيني الكود (code) ولا الاسم تاعو (label).", 400);
  }

  let hash, record;
  if (typeof body.code === "string" && body.code) {
    hash = await hashCode(body.code);
    record = await getRecord(kv, hash);
  } else {
    const found = (await listRecords(kv)).find(({ record: r }) => r.label === body.label.trim());
    if (found) ({ hash, record } = found);
  }
  if (!record) return fail("ما لقيتش كود بهذا.", 404);

  record.revoked = body.revoked === false ? false : true;
  record.revokedAt = record.revoked ? Date.now() : null;
  await kv.put(codeKey(hash), JSON.stringify(record));
  return json(publicRecord(record));
}

async function handleAdminList(env) {
  const kv = env.MIDO_KV;
  const records = await listRecords(kv);
  const codes = records.map(({ record }) => publicRecord(record));
  codes.sort((a, b) => (a.createdAt ?? 0) - (b.createdAt ?? 0));
  return json({ codes });
}

export async function handleRequest(request, env) {
  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";

  if (path === "/" || path === "/health") {
    return json({ ok: true, service: "MIDO AI" });
  }
  if (!env.MIDO_KV || !env.TOKEN_SECRET || env.TOKEN_SECRET.length < 16 || !env.FIREBASE_PROJECT_ID) {
    return fail(ERR.serverNotConfigured, 503);
  }

  try {
    if (path === "/redeem") {
      if (request.method !== "POST") return fail(ERR.methodNotAllowed, 405);
      return await handleRedeem(request, env);
    }
    if (path === "/deactivate") {
      if (request.method !== "POST") return fail(ERR.methodNotAllowed, 405);
      return await handleDeactivate(request, env);
    }

    if (path.startsWith("/admin/")) {
      if (!env.ADMIN_SECRET || env.ADMIN_SECRET.length < 16) return fail(ERR.serverNotConfigured, 503);
      const admin = await requireAdmin(request, env);
      if (admin === "rate-limited") return fail(ERR.tooManyTries, 429);
      if (!admin) return fail(ERR.forbidden, 403);
      if (path === "/admin/codes" && request.method === "POST") return await handleAdminCreate(request, env);
      if (path === "/admin/codes" && request.method === "GET") return await handleAdminList(env);
      if (path === "/admin/codes/revoke" && request.method === "POST") return await handleAdminRevoke(request, env);
      return fail(ERR.notFound, 404);
    }

    const geminiRoute = parseGeminiRoute(path);
    if (geminiRoute) {
      if (request.method !== "POST") return fail(ERR.methodNotAllowed, 405);
      return await handleAi(request, env, url, "gemini", geminiRoute);
    }
    if (path.startsWith("/ai/gemini/")) return fail(ERR.badModel, 400);

    const chat = /^\/ai\/(groq|openrouter|cohere)\/chat\/completions$/.exec(path);
    if (chat) {
      if (request.method !== "POST") return fail(ERR.methodNotAllowed, 405);
      return await handleAi(request, env, url, chat[1], null);
    }

    return fail(ERR.notFound, 404);
  } catch (err) {
    console.error("mido-ai worker error", err?.message ?? err);
    return fail(ERR.serverError, 500);
  }
}

export default {
  fetch(request, env) {
    return withCors(request, env);
  },
};

// CORS for the MIDO AI website (web/ on GitHub Pages). Android ignores these
// headers; secrets and all routes above are unchanged. Redeploy the Worker
// for this to take effect on the live endpoint.
const CORS_ORIGINS = new Set([
  "https://mido-mb.github.io",
  "http://localhost:8000",
  "http://127.0.0.1:8000",
]);
function corsHeaders(request) {
  const origin = request.headers.get("Origin");
  if (!origin || !CORS_ORIGINS.has(origin)) return {};
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Access-Control-Max-Age": "86400",
    Vary: "Origin",
  };
}
async function withCors(request, env) {
  const headers = corsHeaders(request);
  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers });
  }
  const response = await handleRequest(request, env);
  const merged = new Headers(response.headers);
  for (const [key, value] of Object.entries(headers)) merged.set(key, value);
  return new Response(response.body, {
    status: response.status,
    statusText: response.statusText,
    headers: merged,
  });
}
