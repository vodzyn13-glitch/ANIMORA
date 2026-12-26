const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_animora";
const BOB_UID = "bob_animora";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, created) {
  return {
    userId: uid,
    title: "Legenda Lentera Bambu",
    topic: "Dongeng Nusantara",
    premise: "Anak penjelajah menemukan lentera ajaib di hutan bambu ungu.",
    style: "3D Kartun",
    aspectRatio: "RATIO_16_9",
    status: "STORY_READY",
    narration: "Di malam yang sunyi, cahaya ungu menari di antara rumpun bambu.",
    dialogueSummary: "Rara: 'Lentera ini menunjukkan jalan pulang!'",
    environment: "Hutan bambu senja berkabut ungu dengan kunang-kunang hangat.",
    characters: [
      {
        name: "Rara",
        role: "Protagonis",
        visualPrompt: "Young Indonesian girl explorer with warm amber lantern",
        voiceTone: "Ceria dan berani",
      },
    ],
    scenes: [
      {
        sceneNumber: 1,
        title: "Cahaya Pertama",
        narration: "Rara melangkah ke hutan bambu.",
        dialogue: "Rara: 'Indahnya kunang-kunang ini!'",
        imagePrompt: "Stylized 3D animated Indonesian twilight bamboo forest",
        videoPrompt: "Slow dolly in following girl explorer holding glowing lantern",
        durationSeconds: 8,
        imageAssetId: "",
        videoAssetId: "",
      },
    ],
    imageCount: 0,
    videoCount: 0,
    estimatedCostUsd: 0.0,
    createdAt: created,
    updatedAt: created,
  };
}

function validImagePayload(uid, created) {
  return {
    userId: uid,
    projectId: "proj_1",
    title: "Rara di Hutan Bambu",
    prompt: "Stylized 3D animated girl holding glowing amber lantern",
    mode: "TEXT_TO_IMAGE",
    modelName: "gemini-nano-banana-2.1",
    aspectRatio: "RATIO_16_9",
    resolution: "SIZE_1K",
    localFilePath: "/data/user/0/app/files/animora_images/img_1.png",
    characterName: "Rara",
    sceneNumber: 1,
    estimatedCostUsd: 0.039,
    createdAt: created,
    updatedAt: created,
  };
}

function validVideoPayload(uid, created, status = "DRAFT_SPEC") {
  return {
    userId: uid,
    projectId: "proj_1",
    title: "Adegan 1 - Lentera",
    prompt: "Slow dolly in through violet bamboo forest with fireflies",
    mode: "IMAGE_TO_VIDEO",
    modelName: "veo-3.1-generate-001",
    aspectRatio: "RATIO_16_9",
    resolution: "RES_720P",
    durationSeconds: 8,
    status,
    progressPercent: 0,
    operationName: "",
    videoUri: "",
    localFilePath: "",
    sourceImagePath: "",
    errorMessage: "",
    estimatedCostUsd: 2.8,
    createdAt: created,
    updatedAt: created,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID, now))
  );
  await assertFails(db.collection(`users/${ALICE_UID}/images`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/videos`).get());
});

test("Owner can CRUD projects with valid schema and immutable fields protected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const projectRef = aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`);

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertSucceeds(
    projectRef.update({
      title: "Legenda Lentera Bambu Eps. 2",
      imageCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_2`).set({
      ...validProjectPayload(ALICE_UID, created),
      id: "proj_2",
    })
  );

  // Reject createdAt mutation
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_future`).set(
      validProjectPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );
});

test("Cross-user access is denied for projects, images, and videos", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${BOB_UID}/projects/proj_b`).set(validProjectPayload(BOB_UID, created));
    await adminDb.doc(`users/${BOB_UID}/images/img_b`).set(validImagePayload(BOB_UID, created));
    await adminDb.doc(`users/${BOB_UID}/videos/vid_b`).set(validVideoPayload(BOB_UID, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/proj_b`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/projects`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/images/img_b`).delete());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/videos/vid_b`).get());
});

test("Video terminal state lock prevents rewriting prompt/status after SUCCEEDED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const videoRef = aliceDb.doc(`users/${ALICE_UID}/videos/vid_1`);

  await assertSucceeds(videoRef.set(validVideoPayload(ALICE_UID, created, "SUCCEEDED")));

  // Allowed: save downloaded localFilePath or rename title
  await assertSucceeds(
    videoRef.update({
      localFilePath: "/data/user/0/app/files/animora_videos/vid_1.mp4",
      title: "Klip Final Lentera",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Denied: change status or videoUri after SUCCEEDED
  await assertFails(
    videoRef.update({
      status: "FAILED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Image asset validation enforces bounds and rejects invalid enums", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const imgRef = aliceDb.doc(`users/${ALICE_UID}/images/img_1`);

  await assertSucceeds(imgRef.set(validImagePayload(ALICE_UID, created)));
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/images/img_bad`).set({
      ...validImagePayload(ALICE_UID, created),
      aspectRatio: "RATIO_4_3",
    })
  );
});
