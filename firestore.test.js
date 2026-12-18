const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const VAULT_ID = "default";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write API key vaults", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ref = unauthDb.collection("users").doc(ALICE_UID).collection("api_keys").doc(VAULT_ID);

  await assertFails(ref.get());
  await assertFails(
    ref.set({
      userId: ALICE_UID,
      geminiKey: "AIza-secret",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("api_keys").get());
});

test("Authenticated owner can create, read, list, update, and delete own vault", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc(VAULT_ID);

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      geminiKey: "AIza-test-key",
      groqKey: "gsk_test_key",
      openRouterKey: "",
      cohereKey: "cohere_test_key",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(ref.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").get());

  await assertSucceeds(
    ref.update({
      groqKey: "gsk_updated_key",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to another user's API key vault is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).collection("api_keys").doc(VAULT_ID).set({
      userId: BOB_UID,
      geminiKey: "AIza-bob-private",
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobRef = aliceDb.collection("users").doc(BOB_UID).collection("api_keys").doc(VAULT_ID);

  await assertFails(bobRef.get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("api_keys").get());
  await assertFails(bobRef.update({ geminiKey: "hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobRef.delete());
});

test("Invalid payloads, spoofed userId, ghost fields, immutable mutation, oversized keys, and future timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc(VAULT_ID);

  // Spoofed userId
  await assertFails(
    ref.set({
      userId: BOB_UID,
      geminiKey: "AIza-spoof",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unexpected ghost field (e.g., isAdmin or @DocumentId `id`)
  await assertFails(
    ref.set({
      id: VAULT_ID,
      userId: ALICE_UID,
      geminiKey: "AIza-key",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Oversized API key (> 512 chars)
  await assertFails(
    ref.set({
      userId: ALICE_UID,
      geminiKey: "x".repeat(513),
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp
  await assertFails(
    ref.set({
      userId: ALICE_UID,
      geminiKey: "AIza-key",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Create valid doc first, then test immutable field updates
  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      geminiKey: "AIza-key",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mutating createdAt must fail
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating userId must fail
  await assertFails(
    ref.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid vaultId characters must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("api_keys").doc("bad.id").set({
      userId: ALICE_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
});
