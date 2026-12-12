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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated users cannot read or write profiles or saved items", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("items").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("items")
      .doc("post_1")
      .set({
        userId: ALICE_UID,
        apiPostId: 1,
        title: "Unauthorized",
        body: "Body",
        authorLabel: "User 1",
        priority: "MEDIUM",
        tags: [],
        favorite: false,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Authenticated user can create and update own profile, but cannot mutate immutable fields or inject ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Valid create matching UserRepository.ensureUserProfile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Dev",
      email: "alice@example.com",
      bio: "Mobile engineer",
      savedCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Cloud",
      bio: "Cloud & Android",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable email modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      email: "spoof@example.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field (Shadow Update test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated user can CRUD own saved items and list subcollection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const itemRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("items")
    .doc("post_42");

  // Valid create matching ItemRepository.saveItem
  await assertSucceeds(
    itemRef.set({
      userId: ALICE_UID,
      apiPostId: 42,
      title: "Cloud Architecture Patterns",
      body: "Detailed breakdown of offline-first Firestore listeners.",
      authorLabel: "Author #4",
      note: "Revisit section 2",
      priority: "HIGH",
      tags: ["cloud", "android"],
      favorite: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid list query on user subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("items").get()
  );

  // Valid action-based updates: note, favorite, priority
  await assertSucceeds(
    itemRef.update({
      note: "Updated personal cloud note",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    itemRef.update({
      favorite: false,
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    itemRef.update({
      priority: "LOW",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid delete
  await assertSucceeds(itemRef.delete());
});

test("Security bounds reject cross-user access, @DocumentId id key, invalid enums, oversized tags, and future timestamps", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      createdAt: created,
      updatedAt: created,
    });
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("items")
      .doc("bob_item")
      .set({
        userId: BOB_UID,
        apiPostId: 7,
        title: "Bob Private Note",
        body: "Secret body",
        authorLabel: "Author #1",
        priority: "MEDIUM",
        tags: [],
        favorite: false,
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Cross-user isolation
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("items").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("items")
      .doc("bob_item")
      .update({ note: "Hijack", updatedAt: new Date(Date.now() - 1000) })
  );

  // Reject @DocumentId "id" key inside payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("items")
      .doc("post_99")
      .set({
        id: "post_99",
        userId: ALICE_UID,
        apiPostId: 99,
        title: "Invalid ID Key",
        body: "Body",
        authorLabel: "Author #1",
        priority: "MEDIUM",
        tags: [],
        favorite: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid priority enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("items")
      .doc("post_100")
      .set({
        userId: ALICE_UID,
        apiPostId: 100,
        title: "Invalid Priority",
        body: "Body",
        authorLabel: "Author #1",
        priority: "CRITICAL",
        tags: [],
        favorite: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject >5 tags
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("items")
      .doc("post_101")
      .set({
        userId: ALICE_UID,
        apiPostId: 101,
        title: "Too Many Tags",
        body: "Body",
        authorLabel: "Author #1",
        priority: "LOW",
        tags: ["1", "2", "3", "4", "5", "6"],
        favorite: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("items")
      .doc("post_102")
      .set({
        userId: ALICE_UID,
        apiPostId: 102,
        title: "Future Clock",
        body: "Body",
        authorLabel: "Author #1",
        priority: "LOW",
        tags: [],
        favorite: false,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});
