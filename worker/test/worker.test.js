// Run with: node --test   (no dependencies, no network, dummy keys only)
import test from "node:test";
import assert from "node:assert/strict";
import {
  handleRequest, signToken, verifyToken, hashCode, normalizeCode, generateCode,
  decideRedeem, decideCounters, engineAllowed, codeUsableFor, removeUidFromRecord, parseGeminiRoute,
  isValidChatModel, isValidGeminiModel, verifyFirebaseIdToken, validateFirebaseClaims,
  base64UrlEncode, sanitizeEngines, ERR,
} from "../src/index.js";

const PROJECT = "dummy-project";
const DUMMY = {
  GEMINI_API_KEY: "DUMMY-GEMINI-KEY-NOT-REAL",
  GROQ_API_KEY: "DUMMY-GROQ-KEY-NOT-REAL",
  OPENROUTER_API_KEY: "DUMMY-OPENROUTER-KEY-NOT-REAL",
  COHERE_API_KEY: "DUMMY-COHERE-KEY-NOT-REAL",
  TOKEN_SECRET: "dummy-token-secret-for-tests-only-0000",
  ADMIN_SECRET: "dummy-admin-secret-for-tests-only-0000",
};

// --- fake KV ---------------------------------------------------------------
function fakeKv() {
  const map = new Map();
  return {
    map,
    async get(k) { return map.has(k) ? map.get(k) : null; },
    async put(k, v) { map.set(k, String(v)); },
    async list({ prefix }) {
      return {
        keys: [...map.keys()].filter((k) => k.startsWith(prefix)).map((name) => ({ name })),
        list_complete: true,
      };
    },
  };
}
const makeEnv = (extra = {}) => ({
  MIDO_KV: fakeKv(), FIREBASE_PROJECT_ID: PROJECT, ...DUMMY, ...extra,
});

// --- a real RSA key, so Firebase verification is tested for real -----------
const keyPair = await crypto.subtle.generateKey(
  { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
  true, ["sign", "verify"],
);
const publicJwk = { ...(await crypto.subtle.exportKey("jwk", keyPair.publicKey)), kid: "test-kid", alg: "RS256" };

async function firebaseToken(uid, overrides = {}, header = {}) {
  const now = Math.floor(Date.now() / 1000);
  const h = base64UrlEncode(JSON.stringify({ alg: "RS256", kid: "test-kid", typ: "JWT", ...header }));
  const p = base64UrlEncode(JSON.stringify({
    iss: `https://securetoken.google.com/${PROJECT}`, aud: PROJECT, sub: uid,
    iat: now - 10, auth_time: now - 10, exp: now + 3600, ...overrides,
  }));
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5", keyPair.privateKey, new TextEncoder().encode(`${h}.${p}`),
  );
  return `${h}.${p}.${base64UrlEncode(sig)}`;
}

// --- mocked network: Google's JWKs plus whatever provider the test sets ----
let providerHandler = null;
let lastUpstream = null;
globalThis.fetch = async (url, init) => {
  if (String(url).includes("securetoken@system.gserviceaccount.com")) {
    return new Response(JSON.stringify({ keys: [publicJwk] }), {
      headers: { "content-type": "application/json", "cache-control": "public, max-age=3600" },
    });
  }
  lastUpstream = { url: String(url), init };
  return providerHandler ? providerHandler(url, init) : new Response("{}", { status: 200 });
};
const sse = (chunks, status = 200) => new Response(
  new ReadableStream({
    start(c) { for (const x of chunks) c.enqueue(new TextEncoder().encode(x)); c.close(); },
  }),
  { status, headers: { "content-type": "text/event-stream" } },
);

// --- small request helpers --------------------------------------------------
const req = (path, { method = "POST", body, token, headers = {} } = {}) => new Request(
  `https://worker.example${path}`,
  {
    method,
    headers: {
      "content-type": "application/json", "cf-connecting-ip": "203.0.113.7",
      ...(token ? { authorization: `Bearer ${token}` } : {}), ...headers,
    },
    body: body === undefined ? undefined : (typeof body === "string" ? body : JSON.stringify(body)),
  },
);
async function createCode(env, body = { label: "test" }) {
  const res = await handleRequest(req("/admin/codes", { body, token: DUMMY.ADMIN_SECRET }), env);
  return { res, data: await res.json() };
}
async function redeem(env, code, uid = "user-1", extra = {}) {
  const res = await handleRequest(
    req("/redeem", { body: { code, ...extra }, token: await firebaseToken(uid) }), env,
  );
  return { res, data: await res.json() };
}
const groqCall = (env, token, body = { model: "llama-3.3-70b-versatile", messages: [{ role: "user", content: "سلام" }], stream: true }) =>
  handleRequest(req("/ai/groq/chat/completions", { body, token }), env);

// ===========================================================================
test("code hashing is forgiving about case, spaces and dashes", async () => {
  assert.equal(normalizeCode(" mido-abcde fghjk "), "MIDOABCDEFGHJK");
  assert.equal(await hashCode("MIDO-ABCDE-FGHJK"), await hashCode(" mido abcdefghjk "));
  assert.notEqual(await hashCode("MIDO-ABCDE"), await hashCode("MIDO-ABCDF"));
  assert.match(generateCode(), /^MIDO-[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}$/);
});

test("server token signs, verifies, and refuses tampering and expiry", async () => {
  const token = await signToken({ uid: "u1", ch: "abc", exp: 2_000_000 }, DUMMY.TOKEN_SECRET);
  assert.equal((await verifyToken(token, DUMMY.TOKEN_SECRET, 1_000_000)).uid, "u1");
  assert.equal(await verifyToken(token, DUMMY.TOKEN_SECRET, 2_000_000), null);
  assert.equal(await verifyToken(token, "another-dummy-secret-000000", 1_000_000), null);
  const forged = `${base64UrlEncode(JSON.stringify({ uid: "boss", ch: "abc", exp: 9e12 }))}.${token.split(".")[1]}`;
  assert.equal(await verifyToken(forged, DUMMY.TOKEN_SECRET, 1_000_000), null);
  assert.equal(await verifyToken("garbage", DUMMY.TOKEN_SECRET), null);
  assert.equal(await verifyToken(null, DUMMY.TOKEN_SECRET), null);
});

test("redeem and counter decisions", () => {
  const rec = { maxRedemptions: 2, uids: ["a"], revoked: false, expiresAt: null };
  assert.deepEqual(decideRedeem(null, "a", 0), { ok: false, reason: "unknown" });
  assert.equal(decideRedeem({ ...rec, revoked: true }, "b", 0).reason, "revoked");
  assert.equal(decideRedeem({ ...rec, expiresAt: 100 }, "b", 100).reason, "expired");
  assert.deepEqual(decideRedeem(rec, "a", 0), { ok: true, needsSeat: false });
  assert.deepEqual(decideRedeem(rec, "b", 0), { ok: true, needsSeat: true });
  assert.equal(decideRedeem({ ...rec, uids: ["a", "b"] }, "c", 0).reason, "full");
  // a seat holder still gets in when the code is full
  assert.equal(decideRedeem({ ...rec, uids: ["a", "b"] }, "a", 0).ok, true);

  assert.equal(decideCounters([{ count: 0, limit: 1 }, { count: 5, limit: 9 }]).ok, true);
  assert.deepEqual(decideCounters([{ count: 1, limit: 1 }, { count: 0, limit: 9 }]), { ok: false, failedIndex: 0 });
  assert.deepEqual(decideCounters([{ count: 0, limit: 1 }, { count: 9, limit: 9 }]), { ok: false, failedIndex: 1 });

  assert.equal(engineAllowed({ engines: [] }, "cohere"), true);
  assert.equal(engineAllowed({ engines: ["groq"] }, "gemini"), false);
  assert.equal(codeUsableFor({ uids: ["a"], revoked: true }, "a", 0), false);
  assert.deepEqual(sanitizeEngines(["Groq", "groq", "gemini"]), ["groq", "gemini"]);
  assert.equal(sanitizeEngines(["chatgpt"]), null);
});

test("model names can't smuggle a path", () => {
  assert.equal(isValidGeminiModel("gemini-2.5-flash"), true);
  assert.equal(isValidGeminiModel("../secret"), false);
  assert.equal(isValidGeminiModel("a/b"), false);
  assert.equal(isValidChatModel("nvidia/nemotron-3-ultra:free"), true);
  assert.equal(isValidChatModel("command-a-03-2025"), true);
  assert.equal(isValidChatModel("../../etc"), false);
  assert.equal(isValidChatModel("model with spaces"), false);
  assert.deepEqual(parseGeminiRoute("/ai/gemini/models/gemini-2.5-flash:streamGenerateContent"),
    { model: "gemini-2.5-flash", action: "streamGenerateContent" });
  assert.equal(parseGeminiRoute("/ai/gemini/models/gemini-2.5-flash:generateContent").action, "generateContent");
  assert.equal(parseGeminiRoute("/ai/gemini/models/gemini-2.5-flash:delete"), null);
  assert.equal(parseGeminiRoute("/ai/gemini/models/..%2F..%2Fv1:generateContent"), null);
});

test("Firebase ID token: real RS256 signature, issuer, audience, expiry", async () => {
  const jwks = [publicJwk];
  assert.equal(await verifyFirebaseIdToken(await firebaseToken("uid-9"), PROJECT, { jwks }), "uid-9");
  assert.equal(await verifyFirebaseIdToken(await firebaseToken("uid-9", { aud: "other" }), PROJECT, { jwks }), null);
  assert.equal(await verifyFirebaseIdToken(
    await firebaseToken("uid-9", { iss: "https://securetoken.google.com/other" }), PROJECT, { jwks }), null);
  const now = Math.floor(Date.now() / 1000);
  assert.equal(await verifyFirebaseIdToken(await firebaseToken("uid-9", { exp: now - 3600 }), PROJECT, { jwks }), null);
  assert.equal(await verifyFirebaseIdToken(await firebaseToken(""), PROJECT, { jwks }), null);
  assert.equal(await verifyFirebaseIdToken(await firebaseToken("uid-9", {}, { kid: "nope" }), PROJECT, { jwks }), null);
  assert.equal(await verifyFirebaseIdToken(await firebaseToken("uid-9", {}, { alg: "none" }), PROJECT, { jwks }), null);
  // payload swapped after signing
  const good = (await firebaseToken("uid-9")).split(".");
  const evil = base64UrlEncode(JSON.stringify({
    iss: `https://securetoken.google.com/${PROJECT}`, aud: PROJECT, sub: "boss",
    iat: now, exp: now + 3600,
  }));
  assert.equal(await verifyFirebaseIdToken(`${good[0]}.${evil}.${good[2]}`, PROJECT, { jwks }), null);
  assert.equal(validateFirebaseClaims(null, PROJECT, now), null);
});

// ===========================================================================
test("admin: secret required, code shown once, KV keeps only the hash", async () => {
  const env = makeEnv();
  const denied = await handleRequest(req("/admin/codes", { body: { label: "x" }, token: "wrong-dummy-secret" }), env);
  assert.equal(denied.status, 403);

  const { res, data } = await createCode(env, { label: "صحابي", maxRedemptions: 3 });
  assert.equal(res.status, 201);
  assert.match(data.code, /^MIDO-/);
  assert.equal(data.engines.length, 0);
  const stored = JSON.stringify([...env.MIDO_KV.map.entries()]);
  assert.ok(!stored.includes(data.code), "the code itself must never be in KV");
  assert.ok(!stored.includes(normalizeCode(data.code)));

  assert.equal((await createCode(env, { label: "صحابي" })).res.status, 409);
  assert.equal((await createCode(env, { label: "y", engines: ["nope"] })).res.status, 400);
  assert.equal((await createCode(env, { label: "y", code: "short" })).res.status, 400);

  const list = await (await handleRequest(
    req("/admin/codes", { method: "GET", token: DUMMY.ADMIN_SECRET }), env)).json();
  assert.equal(list.codes.length, 1);
  assert.equal(list.codes[0].label, "صحابي");
  assert.ok(!JSON.stringify(list).includes(data.code));
});

test("redeem returns exactly the shape the app expects", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env, { label: "a", maxRedemptions: 1, engines: ["groq"] });

  const noAuth = await handleRequest(req("/redeem", { body: { code: made.code } }), env);
  assert.equal(noAuth.status, 401);

  // a uid the app merely claims is ignored; the signed token decides
  const { res, data } = await redeem(env, made.code.toLowerCase(), "user-1", { uid: "boss" });
  assert.equal(res.status, 200);
  assert.deepEqual(Object.keys(data).sort(), ["engines", "expiresAt", "token", "uid"]);
  assert.equal(data.uid, "user-1");
  assert.deepEqual(data.engines, ["groq"]);
  assert.ok(data.expiresAt > Date.now() + 29 * 86400e3 && data.expiresAt < Date.now() + 31 * 86400e3,
    "expiresAt is milliseconds since epoch");

  // same person again: fine, and no second seat
  assert.equal((await redeem(env, made.code, "user-1")).res.status, 200);
  const list = await (await handleRequest(req("/admin/codes", { method: "GET", token: DUMMY.ADMIN_SECRET }), env)).json();
  assert.equal(list.codes[0].redeemedCount, 1);

  // unknown, full and revoked are indistinguishable from outside
  const unknown = await redeem(env, "MIDO-XXXXX-XXXXX-XXXXX", "user-2");
  const full = await redeem(env, made.code, "user-2");
  await handleRequest(req("/admin/codes/revoke", { body: { label: "a" }, token: DUMMY.ADMIN_SECRET }), env);
  const revoked = await redeem(env, made.code, "user-3");
  for (const r of [unknown, full, revoked]) {
    assert.equal(r.res.status, 403);
    assert.deepEqual(r.data, { error: ERR.badCode });
  }
});

test("deactivation unlinks the account and frees the code for reuse", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env, { label: "deactivate", maxRedemptions: 1 });
  const { data } = await redeem(env, made.code, "user-1");

  // the seat is full for anyone else while user-1 holds it
  assert.equal((await redeem(env, made.code, "user-2")).res.status, 403);

  // somebody else's Firebase token cannot unlink user-1's activation
  const wrong = await handleRequest(req("/deactivate", {
    token: await firebaseToken("user-2"),
    headers: { "x-mido-token": data.token },
  }), env);
  assert.equal(wrong.status, 401);

  const res = await handleRequest(req("/deactivate", {
    token: await firebaseToken("user-1"),
    headers: { "x-mido-token": data.token },
  }), env);
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { ok: true, deactivated: true, codeReusable: true });

  // the old server token no longer reaches a provider
  assert.equal((await groqCall(env, data.token)).status, 403);

  // and the same code works again, for another account this time
  assert.equal((await redeem(env, made.code, "user-2")).res.status, 200);

  assert.deepEqual(removeUidFromRecord({ uids: ["a", "b"] }, "a"), {
    record: { uids: ["b"] },
    removed: true,
  });
  assert.equal(removeUidFromRecord({ uids: ["b"] }, "a").removed, false);
  assert.equal(removeUidFromRecord(null, "a").removed, false);
});

test("empty engines means all four, and a code's own expiry caps the token", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env, { label: "week", expiresInDays: 7 });
  const { data } = await redeem(env, made.code);
  assert.deepEqual(data.engines, []);
  assert.ok(Math.abs(data.expiresAt - (Date.now() + 7 * 86400e3)) < 60_000);
});

test("groq: body forwarded unchanged, key swapped in, SSE streamed back", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env);
  const { data } = await redeem(env, made.code);
  providerHandler = () => sse(["data: {\"a\":1}\n\n", "data: [DONE]\n\n"]);

  const raw = JSON.stringify({ model: "llama-3.3-70b-versatile", messages: [], temperature: 0.7, stream: true });
  const res = await groqCall(env, data.token, raw);
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("content-type"), "text/event-stream");
  assert.equal(await res.text(), "data: {\"a\":1}\n\ndata: [DONE]\n\n");
  assert.equal(lastUpstream.url, "https://api.groq.com/openai/v1/chat/completions");
  assert.equal(lastUpstream.init.headers.authorization, `Bearer ${DUMMY.GROQ_API_KEY}`);
  assert.equal(new TextDecoder().decode(lastUpstream.init.body), raw);
});

test("gemini, openrouter and cohere reach the right upstream with the right headers", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env);
  const { data } = await redeem(env, made.code);
  providerHandler = () => sse(["data: {}\n\n"]);

  await handleRequest(req(
    "/ai/gemini/models/gemini-2.5-flash:streamGenerateContent?alt=sse&key=SHOULD-NOT-TRAVEL",
    { body: { contents: [{ parts: [{ text: "سلام" }] }] }, token: data.token },
  ), env);
  assert.equal(lastUpstream.url,
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse");
  assert.equal(lastUpstream.init.headers["x-goog-api-key"], DUMMY.GEMINI_API_KEY);
  assert.equal(lastUpstream.init.headers.authorization, undefined);

  await handleRequest(req("/ai/openrouter/chat/completions",
    { body: { model: "nvidia/nemotron-3-ultra:free", messages: [] }, token: data.token }), env);
  assert.equal(lastUpstream.url, "https://openrouter.ai/api/v1/chat/completions");
  assert.equal(lastUpstream.init.headers["HTTP-Referer"], "https://mido.ai");
  assert.equal(lastUpstream.init.headers["X-Title"], "MIDO AI");
  assert.equal(lastUpstream.init.headers.authorization, `Bearer ${DUMMY.OPENROUTER_API_KEY}`);

  await handleRequest(req("/ai/cohere/chat/completions",
    { body: { model: "command-a-03-2025", messages: [] }, token: data.token }), env);
  assert.equal(lastUpstream.url, "https://api.cohere.ai/compatibility/v1/chat/completions");
  assert.equal(lastUpstream.init.headers.authorization, `Bearer ${DUMMY.COHERE_API_KEY}`);
});

test("revoking stops the next AI call, not the next token", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env);
  const { data } = await redeem(env, made.code);
  providerHandler = () => sse(["data: {}\n\n"]);
  assert.equal((await groqCall(env, data.token)).status, 200);

  await handleRequest(req("/admin/codes/revoke", { body: { code: made.code }, token: DUMMY.ADMIN_SECRET }), env);
  const res = await groqCall(env, data.token);
  assert.equal(res.status, 403);
  assert.equal((await res.json()).error, ERR.codeStopped);
});

test("limits: no app cap, engine list, guess rate", async () => {
  providerHandler = () => sse(["data: {}\n\n"]);

  const env = makeEnv();
  const { data: made } = await createCode(env, { label: "one", engines: ["groq"] });
  const { data } = await redeem(env, made.code);
  // no invented per-person cap: repeated calls keep working
  for (let i = 0; i < 5; i++) assert.equal((await groqCall(env, data.token)).status, 200);

  // an engine outside the code never reaches a provider and burns no quota
  const env2 = makeEnv();
  const made2 = (await createCode(env2, { label: "g", engines: ["groq"] })).data;
  const token2 = (await redeem(env2, made2.code)).data.token;
  const gemini = await handleRequest(req("/ai/gemini/models/gemini-2.5-flash:generateContent",
    { body: { contents: [] }, token: token2 }), env2);
  assert.equal(gemini.status, 403);
  assert.equal((await gemini.json()).error, ERR.engineNotAllowed);

  const env3 = makeEnv();
  const made3 = (await createCode(env3, { label: "all", maxRedemptions: 5 })).data;
  const t1 = (await redeem(env3, made3.code, "u1")).data.token;
  const t2 = (await redeem(env3, made3.code, "u2")).data.token;
  // no global cap either: two different people keep working side by side
  for (let i = 0; i < 3; i++) assert.equal((await groqCall(env3, t1)).status, 200);
  for (let i = 0; i < 3; i++) assert.equal((await groqCall(env3, t2)).status, 200);

  const env4 = makeEnv();
  let last;
  for (let i = 0; i < 11; i++) last = await redeem(env4, "MIDO-WRONG-WRONG-WRONG", "guesser");
  assert.equal(last.res.status, 429);
});

test("provider errors pass through; our own refusals don't reach the provider", async () => {
  const env = makeEnv();
  const { data: made } = await createCode(env);
  const { data } = await redeem(env, made.code);
  providerHandler = () => new Response(JSON.stringify({ error: { message: "rate limited" } }),
    { status: 429, headers: { "content-type": "application/json" } });
  const res = await groqCall(env, data.token);
  assert.equal(res.status, 429);
  assert.equal((await res.json()).error.message, "rate limited");

  providerHandler = () => { throw new Error("must not be called"); };
  assert.equal((await groqCall(env, "not-a-token")).status, 401);
  assert.equal((await groqCall(env, data.token, { model: "../../etc", messages: [] })).status, 400);
  assert.equal((await groqCall(env, data.token, "{not json")).status, 400);
  assert.equal((await handleRequest(req("/ai/gemini/models/x:delete", { body: {}, token: data.token }), env)).status, 400);
  assert.equal((await handleRequest(req("/nope", { method: "GET" }), env)).status, 404);
  assert.equal((await handleRequest(req("/health", { method: "GET" }), env)).status, 200);

  const big = await handleRequest(req("/ai/groq/chat/completions", {
    body: { model: "m", messages: [] }, token: data.token,
    headers: { "content-length": String(11 * 1024 * 1024) },
  }), env);
  assert.equal(big.status, 413);

  // a provider that can't be reached is a plain Arabic 502
  providerHandler = () => { const e = new Error("down"); throw e; };
  const down = await groqCall(env, data.token);
  assert.equal(down.status, 502);
  assert.equal((await down.json()).error, ERR.providerUnreachable);
});

test("a missing provider secret is a clear 503 and burns no quota", async () => {
  const env = makeEnv({ COHERE_API_KEY: undefined });
  const { data: made } = await createCode(env, { label: "x" });
  const { data } = await redeem(env, made.code);
  const res = await handleRequest(req("/ai/cohere/chat/completions",
    { body: { model: "command-a-03-2025", messages: [] }, token: data.token }), env);
  assert.equal(res.status, 503);
  providerHandler = () => sse(["data: {}\n\n"]);
  assert.equal((await groqCall(env, data.token)).status, 200);
});
