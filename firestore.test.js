const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write any user profile, conversation, or message", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauth
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "Hack",
        mode: "GENERAL",
        language: "AUTO",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("User profile create, partial update, immutable guards, and shadow field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Archana",
      email: "archana@example.com",
      themeMode: "DARK",
      preferredLanguage: "MARATHI",
      autoSpeakReplies: true,
      speechRate: 1.0,
      autoListenVoice: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      preferredLanguage: "HINDI",
      speechRate: 1.25,
      updatedAt: pastDate(1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject invalid speechRate
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      speechRate: 5.0,
      updatedAt: pastDate(500),
    })
  );
});

test("Conversation CRUD and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Empty list query succeeds on owner subcollection
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        title: "3D Fantasy RPG Design",
        mode: "GAMING",
        language: "ENGLISH",
        lastMessagePreview: "Create a floating island world",
        messageCount: 2,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Rename and update preview
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .update({
        title: "Sky Citadel RPG",
        lastMessagePreview: "Add boss missions",
        messageCount: 4,
        updatedAt: pastDate(1000),
      })
  );

  // Reject @DocumentId `id` field inside create payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_bad")
      .set({
        id: "conv_bad",
        userId: ALICE_UID,
        title: "Bad Doc",
        mode: "GENERAL",
        language: "AUTO",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bob cannot read, list, update, or delete Alice's conversation
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .update({
        title: "Hijacked",
        updatedAt: pastDate(500),
      })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .delete()
  );

  // Alice can delete her own conversation
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .delete()
  );
});

test("Messages create, update, optional attachments, list, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(8000);
  const msgPath = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1")
    .collection("messages");

  // User message with attachment metadata
  await assertSucceeds(
    msgPath.doc("msg_1").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      text: "कृपया हे गणित सोडवून दाखवा",
      attachmentName: "homework.jpg",
      attachmentMime: "image/jpeg",
      messageType: "IMAGE_ANALYSIS",
      createdAt: created,
    })
  );

  // Assistant reply without optional attachment keys
  await assertSucceeds(
    msgPath.doc("msg_2").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "ASSISTANT",
      text: "नक्कीच! येथे पायरी-दर-पायरी उत्तर आहे.",
      messageType: "TEXT",
      createdAt: pastDate(7000),
    })
  );

  // Regenerate assistant answer (partial update text only)
  await assertSucceeds(
    msgPath.doc("msg_2").update({
      text: "अद्ययावत पायरी-दर-पायरी उत्तर.",
    })
  );

  // Owner list query succeeds
  await assertSucceeds(msgPath.orderBy("createdAt", "asc").get());

  // Cross-user read/write denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .get()
  );

  // Oversized text rejected (>32000 chars)
  await assertFails(
    msgPath.doc("msg_big").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      text: "a".repeat(32001),
      messageType: "TEXT",
      createdAt: pastDate(1000),
    })
  );

  // Mismatched conversationId rejected
  await assertFails(
    msgPath.doc("msg_bad_conv").set({
      userId: ALICE_UID,
      conversationId: "other_conv",
      role: "USER",
      text: "Mismatch",
      messageType: "TEXT",
      createdAt: pastDate(1000),
    })
  );
});
