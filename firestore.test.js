const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_performer_123";
const BOB_UID = "bob_performer_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Nexora Performer",
    email: "alice@nexora.magic",
    performerCode: "NX842K",
    planTier: "FREE",
    defaultReceiverMode: "WEB",
    defaultDelayMs: 2000,
    vibrationEnabled: true,
    soundEnabled: true,
    ttsEnabled: false,
    spellOutEnabled: false,
    localNotificationsEnabled: true,
    darkThemeEnabled: true,
    languageCode: "en",
    retentionHours: 24,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validEffect(uid, ts) {
  return {
    userId: uid,
    name: "Planet Prediction",
    description: "Reveal any thought-of planet instantaneously.",
    transmitterType: "SWIPE",
    receiverMode: "WEB",
    initialContent: "Search the Cosmos",
    templateUrl: "https://en.wikipedia.org/wiki/Special:Search?search=--value--",
    customImageUrl: "",
    matchingDelayMs: 2000,
    stickyMode: true,
    builtIn: true,
    sortOrder: 0,
    listItems: ["Mars|Mars", "Venus|Venus"],
    gestureEntries: ["1|Mercury", "2|Venus", "3|Mars"],
    setupInstructions: "Open the receiver link on the volunteer browser.",
    performanceInstructions: "Swipe the matching code and have them refresh.",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSession(uid, ts, overrides = {}) {
  return {
    userId: uid,
    sessionCode: "NX-4920",
    pairingMode: "KEYWORD",
    status: "ACTIVE",
    receiverMode: "WEB",
    keywords: ["aurora", "nebula", "cosmos"],
    matchedKeyword: "",
    volunteerConsentGranted: true,
    stickyMode: true,
    oneAheadEnabled: false,
    oneAheadCombined: true,
    oneAheadSeparator: " ",
    oneAheadBuffer: [],
    initialContent: "Welcome",
    currentValue: "",
    currentImageUrl: "",
    selectedAlbumId: "",
    selectedAlbumIndex: 0,
    expiresAtEpochMs: Date.now() + 180000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validTransmission(uid, ts, overrides = {}) {
  return {
    userId: uid,
    sessionId: "session_1",
    effectName: "Planet Prediction",
    transmitterType: "SWIPE",
    receiverMode: "WEB",
    rawValue: "Venus",
    renderedOutput: "https://en.wikipedia.org/wiki/Special:Search?search=Venus",
    gestureSequence: "2",
    deliveryStatus: "SENT",
    senderLabel: "Android Performer",
    receiverLabel: "Stage Browser",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validAlbum(uid, ts) {
  return {
    userId: uid,
    title: "ESP Gallery",
    themeStyle: "OBSIDIAN_GOLD",
    imageEntries: [
      "Star|https://example.com/star.png",
      "Circle|https://example.com/circle.png",
      "Waves|https://example.com/waves.png",
    ],
    activeIndex: 0,
    stickyMode: true,
    createdAt: ts,
    updatedAt: ts,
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

test("1. Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("effects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transmissions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("albums").get());
});

test("2. UserProfile: owner create, partial update, cross-user denial, and shadow field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      ttsEnabled: true,
      defaultDelayMs: 1500,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user PII read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("3. MagicEffects: owner CRUD, reorder, and @DocumentId id-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const effectsCol = aliceDb.collection("users").doc(ALICE_UID).collection("effects");

  await assertSucceeds(effectsCol.doc("eff_1").set(validEffect(ALICE_UID, created)));
  await assertSucceeds(effectsCol.get());

  await assertSucceeds(
    effectsCol.doc("eff_1").update({
      sortOrder: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    effectsCol.doc("eff_2").set({
      ...validEffect(ALICE_UID, created),
      id: "eff_2",
    })
  );

  // Verify 100-item Custom List succeeds and 101-item Custom List is rejected by rules
  const hundredList = Array.from({ length: 100 }, (_, i) => `Item ${i + 1}|Value_${i + 1}`);
  await assertSucceeds(
    effectsCol.doc("eff_100").set({
      ...validEffect(ALICE_UID, created),
      name: "100 Item Custom List",
      transmitterType: "LIST",
      listItems: hundredList,
    })
  );
  await assertFails(
    effectsCol.doc("eff_101").set({
      ...validEffect(ALICE_UID, created),
      name: "101 Item Overlimit",
      transmitterType: "LIST",
      listItems: [...hundredList, "Item 101|Overflow"],
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("effects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("effects").doc("eff_1").get());

  await assertSucceeds(effectsCol.doc("eff_1").delete());
});

test("4. Direct & 3-min Keyword Pairing: connect, disconnect, reconnect, expiry, terminal lock, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const sessionsCol = aliceDb.collection("users").doc(ALICE_UID).collection("sessions");

  // Direct Pairing session created CONNECTED
  await assertSucceeds(
    sessionsCol.doc("sess_direct").set(
      validSession(ALICE_UID, created, {
        sessionCode: "NX-DIRECT1",
        pairingMode: "DIRECT",
        status: "CONNECTED",
        keywords: [],
      })
    )
  );

  // Keyword Pairing session created ACTIVE with 3-minute TTL
  await assertSucceeds(sessionsCol.doc("sess_kw").set(validSession(ALICE_UID, created)));

  // Match keyword -> CONNECTED
  await assertSucceeds(
    sessionsCol.doc("sess_kw").update({
      status: "CONNECTED",
      matchedKeyword: "aurora",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Disconnect -> DISCONNECTED
  await assertSucceeds(
    sessionsCol.doc("sess_kw").update({
      status: "DISCONNECTED",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Reconnect -> CONNECTED
  await assertSucceeds(
    sessionsCol.doc("sess_kw").update({
      status: "CONNECTED",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  const reconnectedSnap = await assertSucceeds(sessionsCol.doc("sess_kw").get());
  assert.equal(reconnectedSnap.data().status, "CONNECTED");
  assert.equal(reconnectedSnap.data().matchedKeyword, "aurora");

  // Unauthorized user (BOB) cannot read, list, update, or delete ALICE's receiver sessions
  const bobSessionsCol = bobDb.collection("users").doc(ALICE_UID).collection("sessions");
  await assertFails(bobSessionsCol.doc("sess_kw").get());
  await assertFails(bobSessionsCol.get());
  await assertFails(
    bobSessionsCol.doc("sess_kw").update({
      currentValue: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobSessionsCol.doc("sess_kw").delete());

  // Transition to terminal EXPIRED status
  await assertSucceeds(
    sessionsCol.doc("sess_kw").update({
      status: "EXPIRED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Subsequent update after EXPIRED must be rejected
  await assertFails(
    sessionsCol.doc("sess_kw").update({
      status: "CONNECTED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Exceeding 10 keywords must be rejected
  await assertFails(
    sessionsCol.doc("sess_overlimit").set(
      validSession(ALICE_UID, created, {
        keywords: ["k1", "k2", "k3", "k4", "k5", "k6", "k7", "k8", "k9", "k10", "k11"],
      })
    )
  );
});

test("5. All 5 Transmitters + Album: persist events, delivery lifecycle (DELIVERED -> ACKNOWLEDGED -> REPLAYED), and rawValue immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const txCol = aliceDb.collection("users").doc(ALICE_UID).collection("transmissions");

  const samples = [
    {
      id: "tx_basic",
      transmitterType: "BASIC",
      receiverMode: "WEB",
      rawValue: "42",
      renderedOutput: "https://en.wikipedia.org/wiki/Special:Search?search=42",
      gestureSequence: "",
    },
    {
      id: "tx_swipe",
      transmitterType: "SWIPE",
      receiverMode: "WEB",
      rawValue: "Venus",
      renderedOutput: "https://en.wikipedia.org/wiki/Special:Search?search=Venus",
      gestureSequence: "2",
    },
    {
      id: "tx_list",
      transmitterType: "LIST",
      receiverMode: "MAPS",
      rawValue: "Tokyo",
      renderedOutput: "https://www.openstreetmap.org/search?query=Tokyo",
      gestureSequence: "",
    },
    {
      id: "tx_cards",
      transmitterType: "CARDS",
      receiverMode: "WEB",
      rawValue: "Ace of Spades",
      renderedOutput: "https://en.wikipedia.org/wiki/Special:Search?search=Ace%20of%20Spades",
      gestureSequence: "111",
    },
    {
      id: "tx_template",
      transmitterType: "TEMPLATE",
      receiverMode: "WEB",
      rawValue: "Saturn",
      renderedOutput: "https://example.com/search?q=Saturn",
      gestureSequence: "",
    },
    {
      id: "tx_album",
      transmitterType: "ALBUM",
      receiverMode: "ALBUM",
      rawValue: "Circle (#2)",
      renderedOutput: "https://example.com/circle.png",
      gestureSequence: "",
    },
  ];

  for (const sample of samples) {
    await assertSucceeds(
      txCol.doc(sample.id).set(
        validTransmission(ALICE_UID, created, {
          transmitterType: sample.transmitterType,
          receiverMode: sample.receiverMode,
          rawValue: sample.rawValue,
          renderedOutput: sample.renderedOutput,
          gestureSequence: sample.gestureSequence,
          deliveryStatus: "DELIVERED",
        })
      )
    );
  }

  const allSnap = await assertSucceeds(txCol.orderBy("createdAt", "desc").get());
  assert.equal(allSnap.size, 6);

  // Acknowledge delivery -> ACKNOWLEDGED
  await assertSucceeds(
    txCol.doc("tx_basic").update({
      deliveryStatus: "ACKNOWLEDGED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delayed Receiver replay -> REPLAYED
  await assertSucceeds(
    txCol.doc("tx_basic").update({
      deliveryStatus: "REPLAYED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating rawValue after transmission is forbidden
  await assertFails(
    txCol.doc("tx_basic").update({
      rawValue: "Tampered",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transmissions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transmissions").doc("tx_basic").get());
});

test("6. One-Ahead, Image Receiver, Web Album, and Sticky Mode session synchronization", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const sessionsCol = aliceDb.collection("users").doc(ALICE_UID).collection("sessions");
  const albumsCol = aliceDb.collection("users").doc(ALICE_UID).collection("albums");

  await assertSucceeds(sessionsCol.doc("sess_stage").set(validSession(ALICE_UID, created)));
  await assertSucceeds(albumsCol.doc("alb_1").set(validAlbum(ALICE_UID, created)));

  // One-Ahead combined value update
  await assertSucceeds(
    sessionsCol.doc("sess_stage").update({
      oneAheadEnabled: true,
      oneAheadCombined: true,
      oneAheadSeparator: " ",
      oneAheadBuffer: ["Frozen", "Venus"],
      currentValue: "Frozen Venus",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Image Receiver update
  await assertSucceeds(
    sessionsCol.doc("sess_stage").update({
      receiverMode: "IMAGES",
      currentImageUrl: "https://example.com/reveal-star.png",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Web Album index sync + Sticky Mode toggle (true -> false)
  await assertSucceeds(
    albumsCol.doc("alb_1").update({
      activeIndex: 2,
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    sessionsCol.doc("sess_stage").update({
      receiverMode: "ALBUM",
      selectedAlbumId: "alb_1",
      selectedAlbumIndex: 2,
      stickyMode: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const stageSnap = await assertSucceeds(sessionsCol.doc("sess_stage").get());
  assert.deepEqual(stageSnap.data().oneAheadBuffer, ["Frozen", "Venus"]);
  assert.equal(stageSnap.data().currentValue, "Frozen Venus");
  assert.equal(stageSnap.data().selectedAlbumIndex, 2);
  assert.equal(stageSnap.data().stickyMode, false);

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("albums").doc("alb_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("albums").doc("alb_1").update({
      activeIndex: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

function validLiveStage(uid, ts, overrides = {}) {
  return {
    ownerId: uid,
    sessionCode: "NX-4920",
    pairingMode: "DIRECT",
    status: "CONNECTED",
    receiverMode: "WEB",
    keywords: [],
    matchedKeyword: "",
    stickyMode: true,
    initialContent: "Stage Receiver Ready",
    eventId: "tx_1",
    effectName: "Planet Prediction",
    rawValue: "Venus",
    renderedOutput: "https://en.wikipedia.org/wiki/Special:Search?search=Venus",
    currentImageUrl: "",
    albumTitle: "",
    albumIndex: 0,
    albumEntries: [],
    oneAheadEnabled: false,
    expiresAtEpochMs: Date.now() + 180000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("7. Zero-PII /liveStages/{stageToken}: non-enumerable, short 4-char stage code, owner-only writes, and expiry revocation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 5000);
  const validToken = "56n7";
  const shortToken = "a1b";

  // Listing /liveStages is strictly forbidden for everyone (zero discovery/scraping)
  await assertFails(unauthDb.collection("liveStages").get());
  await assertFails(aliceDb.collection("liveStages").get());
  await assertFails(bobDb.collection("liveStages").get());

  // Short/guessable token rejected even for authenticated owner
  await assertFails(
    aliceDb.collection("liveStages").doc(shortToken).set(validLiveStage(ALICE_UID, created))
  );

  // Unauthenticated cannot read non-existent token or write anything
  await assertFails(unauthDb.collection("liveStages").doc(validToken).get());
  await assertFails(
    unauthDb.collection("liveStages").doc(validToken).set(validLiveStage(ALICE_UID, created))
  );

  // Owner (Alice) can check non-existent doc and create valid zero-PII live stage
  await assertSucceeds(aliceDb.collection("liveStages").doc(validToken).get());
  await assertSucceeds(
    aliceDb.collection("liveStages").doc(validToken).set(validLiveStage(ALICE_UID, created))
  );

  // Spectator browser holding exact 27-char random token can read active zero-PII stage
  const specSnap = await assertSucceeds(unauthDb.collection("liveStages").doc(validToken).get());
  assert.equal(specSnap.data().rawValue, "Venus");

  // Spectator browser and Bob can NEVER update or delete Alice's live stage
  await assertFails(
    unauthDb.collection("liveStages").doc(validToken).update({
      rawValue: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("liveStages").doc(validToken).update({
      rawValue: "HijackedByBob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("liveStages").doc(validToken).delete());

  // Shadow / PII field injection rejected even for owner
  await assertFails(
    aliceDb.collection("liveStages").doc(validToken).update({
      email: "leak@nexora.magic",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner updates live reveal value -> succeeds
  await assertSucceeds(
    aliceDb.collection("liveStages").doc(validToken).update({
      rawValue: "Mars",
      renderedOutput: "https://en.wikipedia.org/wiki/Special:Search?search=Mars",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Owner expires stage -> spectator read is immediately revoked and further updates blocked
  await assertSucceeds(
    aliceDb.collection("liveStages").doc(validToken).update({
      status: "EXPIRED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(unauthDb.collection("liveStages").doc(validToken).get());
  await assertFails(
    aliceDb.collection("liveStages").doc(validToken).update({
      status: "CONNECTED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Owner can clean up/delete expired stage
  await assertSucceeds(aliceDb.collection("liveStages").doc(validToken).delete());

  // Verify customReceiverBaseUrl on UserProfile and stageToken on PairingSession
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validProfile(ALICE_UID, created),
      customReceiverBaseUrl: "https://nexora-stage.web.app",
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_cloud").set({
      ...validSession(ALICE_UID, created),
      stageToken: validToken,
    })
  );
});

