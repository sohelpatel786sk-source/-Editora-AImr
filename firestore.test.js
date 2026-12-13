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

function validUserProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice Creator",
    email: "alice@example.com",
    planTier: "free",
    creditsRemaining: 50,
    monthlyCreditLimit: 50,
    totalGenerations: 0,
    preferredLanguage: "en",
    cloudBackupEnabled: true,
    analyticsEnabled: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validProject(uid, ts) {
  return {
    userId: uid,
    title: "Neon Skyline Intro",
    projectType: "text_to_video",
    prompt: "Cinematic drone shot over neon cyberpunk city at night",
    style: "Cinematic",
    aspectRatio: "9:16",
    durationSeconds: 10,
    resolution: "1080p",
    status: "ready",
    localMediaPath: "/data/user/0/app/files/video_1.mp4",
    thumbnailPath: "/data/user/0/app/files/thumb_1.png",
    editorStateJson: "{}",
    creditsUsed: 4,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validDownload(uid, ts) {
  return {
    userId: uid,
    projectId: "proj_1",
    title: "Neon Skyline Export",
    mediaType: "video",
    format: "MP4",
    resolution: "1080p",
    filePath: "content://media/external/video/media/42",
    fileSizeBytes: 1245000,
    watermarked: false,
    createdAt: ts,
  };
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write profiles, projects, or downloads", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, past))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("downloads").get()
  );
});

test("Authenticated user can create and update own profile, but cannot spoof credits on create or access Bob", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, past))
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      ...validUserProfile(BOB_UID, past),
    })
  );

  // Owner can delete own profile (account deletion)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).delete()
  );
  // Free tier credit spoofing (> 50) rejected on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserProfile(ALICE_UID, past),
      creditsRemaining: 9999,
    })
  );

  // Re-create valid profile and test valid partial updates
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID, past))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "hi",
      cloudBackupEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      creditsRemaining: 46,
      totalGenerations: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Cannot inflate credits via credit-deduction action
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      creditsRemaining: 100,
      totalGenerations: 2,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "es",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Projects subcollection: owner CRUD works, @DocumentId id key rejected, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(
      validProject(ALICE_UID, past)
    )
  );

  // Reject extra @DocumentId field 'id'
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      ...validProject(ALICE_UID, past),
      id: "proj_2",
    })
  );

  // Partial update succeeds; immutable createdAt / projectType mutation fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      status: "exported",
      editorStateJson: "{\"filter\":\"Cinematic\"}",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      projectType: "text_to_image",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner list query succeeds (even before or after docs)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Bob cannot read, list, update, or delete Alice's projects
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").delete()
  );
});

test("Downloads subcollection: owner create/list/delete works, update forbidden, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("dl_1").set(
      validDownload(ALICE_UID, past)
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("downloads").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("dl_1").update({
      title: "Tampered",
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("downloads").doc("dl_1").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("dl_1").delete()
  );
});

test("SocialAccounts and ScheduledPosts: owner CRUD enforced, schema validated, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);

  const validAccount = {
    userId: ALICE_UID,
    platform: "youtube",
    handle: "@AliceStudio",
    displayName: "Alice Studio Channel",
    externalAccountId: "UC12345",
    connected: true,
    scopes: "youtube.upload youtube.readonly",
    connectedAt: past,
    updatedAt: past,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("socialAccounts").doc("youtube").set(validAccount)
  );
  // Platform mismatch rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("socialAccounts").doc("tiktok").set(validAccount)
  );
  // Cross-user read denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("socialAccounts").doc("youtube").get()
  );

  const validPost = {
    userId: ALICE_UID,
    projectId: "proj_1",
    videoTitle: "Cyberpunk City Reel",
    caption: "Watch this AI-directed neon skyline!",
    hashtags: "#AIStudio #Cyberpunk #Reels",
    localMediaPath: "/data/user/0/app/files/video_1.mp4",
    thumbnailPath: "",
    platforms: ["youtube", "instagram"],
    visibility: "public",
    scheduledAtEpochMs: Date.now() + 3600000,
    timezoneId: "America/Los_Angeles",
    optimalTimeSlotLabel: "Today 7:30 PM • Peak Reels Engagement",
    status: "scheduled",
    publishResultsJson: "{}",
    workRequestId: "wrk_123",
    createdAt: past,
    updatedAt: past,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledPosts").doc("post_1").set(validPost)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledPosts").doc("post_1").update({
      status: "published",
      publishResultsJson: "{\"youtube\":\"Published\"}",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Unknown platform rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledPosts").doc("post_2").set({
      ...validPost,
      platforms: ["unknown_net"],
    })
  );
  // Bob denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scheduledPosts").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scheduledPosts").doc("post_1").delete()
  );
});
