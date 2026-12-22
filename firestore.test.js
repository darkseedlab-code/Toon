const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";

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

function validProjectPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Exam Night Chaos",
    topic: "Last night before math exam",
    language: "HINGLISH",
    aspectRatio: "LANDSCAPE_16_9",
    defaultBgKey: "bedroom",
    sceneCount: 4,
    totalDurationMs: 16000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validScenePayload(uid, projectId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    projectId,
    orderIndex: 0,
    speakerName: "Rohan",
    characterId: "preset_rohan",
    dialogue: "Bhai kal exam hai aur maine syllabus tak nahi khola!",
    emotion: "SHOCKED",
    cameraAction: "DRAMATIC_ZOOM",
    bgKey: "bedroom",
    sfxTag: "VINE_BOOM",
    durationMs: 4000,
    voiceName: "Puck",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validCharacterPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Chintu",
    stylePrompt: "funny Indian teenager doodle wearing orange hoodie",
    defaultEmotion: "HAPPY",
    hoodieColorHex: "#FF5A36",
    skinColorHex: "#F5C7A9",
    hairStyle: "SPIKY",
    voicePreset: "Puck",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("characters").get());
});

test("Owner can create, read, list, partially update, and delete projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(ref.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(ref.get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  await assertSucceeds(
    ref.update({
      title: "Hostel WiFi Band",
      sceneCount: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable field mutation
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_2")
      .set(validProjectPayload(ALICE_UID, { id: "proj_2" }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_3")
      .set(validProjectPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user access to projects, scenes, and characters is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .set(validProjectPayload(BOB_UID));
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .collection("scenes")
      .doc("bob_scene")
      .set(validScenePayload(BOB_UID, "bob_proj"));
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("characters")
      .doc("bob_char")
      .set(validCharacterPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .collection("scenes")
      .doc("bob_scene")
      .update({ dialogue: "Hijacked" })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("characters").get());
});

test("Owner can manage scenes and characters with strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sceneRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_1")
    .collection("scenes")
    .doc("scene_1");

  await assertSucceeds(sceneRef.set(validScenePayload(ALICE_UID, "proj_1")));
  await assertSucceeds(
    sceneRef.update({
      emotion: "LAUGHING",
      localVoicePath: "/data/user/0/app/files/voices/s1.wav",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    sceneRef.update({
      emotion: "UNKNOWN_EMOTION",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const charRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("characters")
    .doc("char_1");
  await assertSucceeds(charRef.set(validCharacterPayload(ALICE_UID)));
  await assertSucceeds(
    charRef.update({
      localImagePath: "/data/user/0/app/files/chars/char_1.png",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("characters")
      .doc("char_bad")
      .set(validCharacterPayload(ALICE_UID, { hairStyle: "INVALID" }))
  );
});
