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

function pastDate(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated user: denied across all BloxForge collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("worlds").where("published", "==", true).get());
  await assertFails(unauthDb.collection("rooms").where("listedInHub", "==", true).get());
  await assertFails(unauthDb.collection("global_chat").where("channel", "==", "global").get());
  await assertFails(
    unauthDb.collection("global_chat").doc("msg_1").set({
      channel: "global",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderColor: -16711681,
      text: "Hello",
      createdAt: pastDate(),
    })
  );
});

test("User profile: owner CRUD succeeds; cross-user read/write & ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "BloxAlice",
      headColor: 0xFFFFD166,
      torsoColor: 0xFF3B82F6,
      legColor: 0xFF1E293B,
      accessory: "visor",
      worldsCreated: 0,
      matchesPlayed: 0,
      gems: 100,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accessory: "crown",
      gems: 150,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read & write fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ gems: 9999, updatedAt: pastDate(500) }));

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      gems: 200,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Worlds: creator writes/updates; published worlds queryable; drafts isolated; play increment safe", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("worlds").doc("world_1").set({
      ownerId: ALICE_UID,
      ownerName: "BloxAlice",
      title: "Neon Sky Obby",
      description: "Jump across glowing neon platforms!",
      genre: "Obby",
      skyTheme: "Twilight",
      published: true,
      maxPlayers: 8,
      playsCount: 0,
      likesCount: 0,
      voxels: [1048577, 1048578],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("worlds").doc("world_draft").set({
      ownerId: ALICE_UID,
      ownerName: "BloxAlice",
      title: "Secret Arena",
      description: "WIP",
      genre: "Arena",
      skyTheme: "Cyber",
      published: false,
      maxPlayers: 6,
      playsCount: 0,
      likesCount: 0,
      voxels: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Published query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("worlds").where("published", "==", true).get());
  await assertFails(bobDb.collection("worlds").get());

  // Bob cannot read Alice's unpublished draft or overwrite Alice's published world
  await assertFails(bobDb.collection("worlds").doc("world_draft").get());
  await assertFails(
    bobDb.collection("worlds").doc("world_1").update({
      title: "Hacked",
      updatedAt: pastDate(1000),
    })
  );

  // Bob can increment playsCount by exactly +1 on published world
  await assertSucceeds(
    bobDb.collection("worlds").doc("world_1").update({
      playsCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  // Jumping playsCount by +100 fails
  await assertFails(
    bobDb.collection("worlds").doc("world_1").update({
      playsCount: 100,
      updatedAt: pastDate(500),
    })
  );
});

test("Rooms, Live Players & Chat: matchmaking, join/leave, terminal lock, and subcollections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_BLX101").set({
      roomCode: "BLX101",
      gameId: "builtin_sky_obby",
      gameTitle: "Skyline Mega Obby",
      gameGenre: "Obby",
      hostId: ALICE_UID,
      hostName: "BloxAlice",
      status: "waiting",
      listedInHub: true,
      maxPlayers: 8,
      playerCount: 1,
      memberUids: [ALICE_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Hub list query succeeds; unfiltered fails
  await assertSucceeds(bobDb.collection("rooms").where("listedInHub", "==", true).get());
  await assertFails(bobDb.collection("rooms").get());

  // Bob joins room
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_BLX101").update({
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      status: "playing",
      updatedAt: pastDate(2000),
    })
  );

  // Bob writes his own live player state; cannot spoof Alice's player doc
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_BLX101").collection("players").doc(BOB_UID).set({
      userId: BOB_UID,
      roomId: "room_BLX101",
      displayName: "BloxBob",
      headColor: 0xFFFFD166,
      torsoColor: 0xFF10B981,
      legColor: 0xFF0F172A,
      accessory: "jetpack",
      posX: 4.5,
      posY: 2.0,
      posZ: -3.2,
      yaw: 90.0,
      score: 10,
      checkpoint: 1,
      animState: "walk",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    bobDb.collection("rooms").doc("room_BLX101").collection("players").doc(ALICE_UID).set({
      userId: ALICE_UID,
      roomId: "room_BLX101",
      displayName: "Spoof",
      headColor: 0,
      torsoColor: 0,
      legColor: 0,
      accessory: "none",
      posX: 0,
      posY: 0,
      posZ: 0,
      yaw: 0,
      score: 0,
      checkpoint: 0,
      animState: "idle",
      updatedAt: pastDate(1000),
    })
  );

  // Filtered subcollection queries succeed
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_BLX101").collection("players").where("roomId", "==", "room_BLX101").get()
  );

  // Room chat create succeeds; update rejected (immutable)
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_BLX101").collection("messages").doc("m1").set({
      roomId: "room_BLX101",
      senderId: BOB_UID,
      senderName: "BloxBob",
      senderColor: 0xFF10B981,
      text: "Let's race to the top!",
      msgType: "chat",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_BLX101").collection("messages").doc("m1").update({
      text: "Edited",
    })
  );

  // Host closes room -> terminal state lock prevents further updates
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_BLX101").update({
      status: "closed",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("room_BLX101").update({
      status: "playing",
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      updatedAt: pastDate(200),
    })
  );
});

test("Global chat: valid message succeeds; spoofing senderId fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("global_chat").doc("g1").set({
      channel: "global",
      senderId: ALICE_UID,
      senderName: "BloxAlice",
      senderColor: 0xFF3B82F6,
      text: "Anyone up for Neon Laser Arena?",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("global_chat").where("channel", "==", "global").get()
  );
  await assertFails(
    aliceDb.collection("global_chat").doc("g2").set({
      channel: "global",
      senderId: BOB_UID,
      senderName: "FakeBob",
      senderColor: 0xFF3B82F6,
      text: "Spoofed!",
      createdAt: pastDate(1000),
    })
  );
});
