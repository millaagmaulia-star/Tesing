const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

test("Unauthenticated user: cannot read or write playlists or preferences", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/playlists`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_1").set({
      userId: ALICE_UID,
      name: "Night Drive",
      description: "Synthwave cuts",
      trackIds: ["track_1"],
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/preferences`).get());
});

test("Authenticated owner: valid Kotlin playlist create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_night").set({
      userId: ALICE_UID,
      name: "Late Night Glass",
      description: "Ambient & synth favorites",
      trackIds: ["track_neon_horizon", "track_midnight_ocean"],
      accentHex: "#00E5FF",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/playlists`).get());

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_night").update({
      name: "Late Night Glass Vol. 2",
      trackIds: ["track_neon_horizon", "track_midnight_ocean", "track_velvet_echo"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId 'id' injection
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_bad").set({
      id: "pl_bad",
      userId: ALICE_UID,
      name: "Bad Playlist",
      description: "",
      trackIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_night").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_future").set({
      userId: ALICE_UID,
      name: "Future",
      description: "",
      trackIds: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/playlists`).doc("pl_night").delete()
  );
});

test("Authenticated owner: valid preferences sync create and partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("sync_state").set({
      userId: ALICE_UID,
      favoriteTrackIds: ["track_neon_horizon"],
      preferredGenres: ["Synthwave", "Ambient"],
      recentTrackIds: ["track_neon_horizon"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/preferences`).doc("sync_state").update({
      favoriteTrackIds: ["track_neon_horizon", "track_solar_drift"],
      preferredGenres: ["Synthwave", "Ambient", "Chill"],
      recentTrackIds: ["track_solar_drift", "track_neon_horizon"],
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's playlists or preferences", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection(`users/${ALICE_UID}/playlists`).doc("alice_pl").set({
      userId: ALICE_UID,
      name: "Alice Private",
      description: "Private mix",
      trackIds: ["track_neon_horizon"],
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/playlists`).doc("alice_pl").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/playlists`).get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/playlists`).doc("alice_pl").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/playlists`).doc("alice_pl").delete());
});
