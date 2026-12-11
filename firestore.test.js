const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sos_001";
const BOB_UID = "bob_sos_002";
const CHARLIE_UID = "charlie_outsider_003";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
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

// 1. Unauthenticated denial across all collections
test("Unauthenticated user: denied on all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vault_records").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("linked_phones").get()
  );
  await assertFails(unauthDb.collection("pairing_codes").doc("AEG-123456").get());
  await assertFails(
    unauthDb
      .collection("in_app_alerts")
      .where("recipientUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    unauthDb.collection("nearby_beacons").where("status", "==", "ACTIVE").get()
  );
  await assertFails(
    unauthDb.collection("nearby_beacons").doc("beacon_1").set({
      senderUid: ALICE_UID,
      senderAlias: "Alice",
      gridCell: "3777_-12241",
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 8.5,
      radiusMeters: 100.0,
      alertMessage: "Emergency SOS triggered!",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
});

// 2. User Security Profile: owner CRUD, cross-user isolation, shadow field rejection
test("UserSecurityProfile: owner create/update succeeds; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice M.",
      biometricLockEnabled: true,
      autoCameraEnabled: true,
      nearbyRadiusMeters: 100.0,
      customSosMessage: "Need immediate help at my GPS location.",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      biometricLockEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Shadow update / ghost field blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Future timestamp blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Alice",
      updatedAt: futureDate(),
    })
  );
});

// 3. Emergency Contacts: strict PII isolation, owner CRUD & list
test("EmergencyContacts: owner CRUD succeeds; cross-user PII access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const contactRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("contacts")
    .doc("contact_01");

  await assertSucceeds(
    contactRef.set({
      name: "Dr. Priya Nair",
      phoneNumber: "+14155550199",
      relationship: "Emergency Contact",
      autoSmsEnabled: true,
      priorityOrder: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertSucceeds(
    contactRef.update({
      autoSmsEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user PII get/list/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_01")
      .get()
  );
});

// 4. Encrypted Vault Records: create, resolve, offline-resolved create, terminal state lock
test("EncryptedVaultRecords: owner create/resolve/offline-create succeed; terminal state locked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const recordRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("vault_records")
    .doc("vault_40c8a2b0b7c6427c");

  await assertSucceeds(
    recordRef.set({
      incidentId: "sos_2026_01",
      cipherTextBase64: "U29tZUVuY3J5cHRlZFBheWxvYWQ=",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      sha256Hash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      encryptionAlgo: "AES-256-GCM",
      hasPhotoEvidence: true,
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 6.2,
      smsRecipientsCount: 2,
      nearbyAlertSent: true,
      capturedOffline: false,
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner list succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault_records").get()
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vault_records")
      .doc("vault_40c8a2b0b7c6427c")
      .get()
  );

  // Transition to terminal RESOLVED state succeeds
  await assertSucceeds(
    recordRef.update({
      status: "RESOLVED",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state locking: cannot re-open or mutate after RESOLVED
  await assertFails(
    recordRef.update({
      status: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );

  // Offline-disarmed record created directly as RESOLVED succeeds
  const offlineResolvedRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("vault_records")
    .doc("vault_offline_02");
  await assertSucceeds(
    offlineResolvedRef.set({
      incidentId: "sos_offline_02",
      cipherTextBase64: "U29tZUVuY3J5cHRlZFBheWxvYWQ=",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      sha256Hash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      encryptionAlgo: "AES-256-GCM",
      hasPhotoEvidence: false,
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 10.0,
      smsRecipientsCount: 0,
      nearbyAlertSent: false,
      capturedOffline: true,
      status: "RESOLVED",
      createdAt: created,
      updatedAt: created,
    })
  );
});

// 5. Location Trail: append-only owner breadcrumbs
test("LocationTrail: owner create & list succeed; update & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const recorded = pastDate(2000);

  const pointRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("location_trail")
    .doc("pt_001");

  await assertSucceeds(
    pointRef.set({
      incidentId: "inc_2026_01",
      latitude: 37.7751,
      longitude: -122.4192,
      accuracyMeters: 4.5,
      speedMps: 1.2,
      recordedAt: recorded,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("location_trail").get()
  );
  await assertFails(pointRef.update({ latitude: 38.0 }));
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("location_trail").get()
  );
});

// 6. Nearby 100m Beacons: spatial filtered query succeeds, unfiltered fails, owner-only updates
test("NearbySosBeacons: active spatial query succeeds; unfiltered query & tampering fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  const beaconRef = aliceDb.collection("nearby_beacons").doc("beacon_alice_1");

  await assertSucceeds(
    beaconRef.set({
      senderUid: ALICE_UID,
      senderAlias: "Alice",
      gridCell: "3777_-12242",
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 5.0,
      radiusMeters: 100.0,
      alertMessage: "SOS! Urgent assistance needed within 100m.",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    bobDb
      .collection("nearby_beacons")
      .where("status", "==", "ACTIVE")
      .where("gridCell", "in", ["3777_-12242", "3777_-12241"])
      .get()
  );

  await assertFails(bobDb.collection("nearby_beacons").get());

  await assertFails(
    bobDb.collection("nearby_beacons").doc("beacon_alice_1").update({
      status: "RESOLVED",
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    beaconRef.update({
      latitude: 37.775,
      longitude: -122.4193,
      accuracyMeters: 4.1,
      gridCell: "3777_-12242",
      updatedAt: pastDate(1500),
    })
  );

  await assertSucceeds(
    beaconRef.update({
      status: "RESOLVED",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    bobDb.collection("nearby_beacons").doc("beacon_alice_1").get()
  );
});

// 7. Multi-Phone Pairing Codes & Linked Phones
test("PairingCodes & LinkedPhones: exact lookup works; list scraping and hijacking fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  // Alice registers her phone's pairing code
  await assertSucceeds(
    aliceDb.collection("pairing_codes").doc("AEG-7K9M2P").set({
      ownerUid: ALICE_UID,
      displayName: "Alice",
      deviceLabel: "Pixel 9 Pro",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob can look up Alice's exact code to link her phone
  await assertSucceeds(
    bobDb.collection("pairing_codes").doc("AEG-7K9M2P").get()
  );

  // Scraping / listing all pairing codes is strictly blocked
  await assertFails(bobDb.collection("pairing_codes").get());

  // Bob cannot hijack Alice's pairing code
  await assertFails(
    bobDb.collection("pairing_codes").doc("AEG-7K9M2P").update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Bob saves Alice under his owner-only linked_phones subcollection
  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("linked_phones")
      .doc(ALICE_UID)
      .set({
        peerUid: ALICE_UID,
        peerName: "Alice",
        peerDeviceLabel: "Pixel 9 Pro",
        pairingCode: "AEG-7K9M2P",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Alice cannot read Bob's private linked_phones list
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("linked_phones").get()
  );
});

// 8. Real-Time Multi-Phone In-App SOS Alerts
test("InAppSosAlerts: biometric SOS delivery, recipient ack, sender resolve succeed; outsider blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastDate(8000);

  const alertRef = aliceDb.collection("in_app_alerts").doc("alert_bio_001");

  // Alice triggers Biometric Sensor SOS targeting Bob's linked phone + Alice's other phones
  await assertSucceeds(
    alertRef.set({
      incidentId: "sos_bio_001",
      senderUid: ALICE_UID,
      senderName: "Alice",
      senderDevice: "Pixel 9 Pro",
      triggerMethod: "BIOMETRIC_SENSOR",
      alertMessage: "EMERGENCY SOS triggered via phone biometric sensor!",
      extraInfo: "Medical help needed near lobby entrance.",
      latitude: 37.7749,
      longitude: -122.4194,
      accuracyMeters: 5.5,
      hasPhoto: true,
      photoBase64: "LzlqLzRBQVNLU1pKUmc=",
      recipientUids: [ALICE_UID, BOB_UID],
      acknowledgedByUids: [],
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob's installed phone queries incoming in-app alerts via array-contains
  await assertSucceeds(
    bobDb
      .collection("in_app_alerts")
      .where("recipientUids", "array-contains", BOB_UID)
      .get()
  );

  // Charlie (unlinked outsider) is blocked from reading or querying
  await assertFails(charlieDb.collection("in_app_alerts").doc("alert_bio_001").get());
  await assertFails(charlieDb.collection("in_app_alerts").get());

  // Bob acknowledges receipt ("On My Way")
  await assertSucceeds(
    bobDb.collection("in_app_alerts").doc("alert_bio_001").update({
      acknowledgedByUids: [BOB_UID],
      updatedAt: pastDate(3000),
    })
  );

  // Bob cannot resolve or tamper with Alice's coordinates
  await assertFails(
    bobDb.collection("in_app_alerts").doc("alert_bio_001").update({
      status: "RESOLVED",
      updatedAt: pastDate(2000),
    })
  );

  // Alice updates live GPS & extra info while active
  await assertSucceeds(
    alertRef.update({
      latitude: 37.7752,
      longitude: -122.4191,
      accuracyMeters: 4.0,
      extraInfo: "Moved to 2nd floor east stairwell.",
      updatedAt: pastDate(2000),
    })
  );

  // Alice resolves alert -> terminal state locked
  await assertSucceeds(
    alertRef.update({
      status: "RESOLVED",
      updatedAt: pastDate(1000),
    })
  );

  // Cannot reopen resolved alert
  await assertFails(
    alertRef.update({
      status: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );
});
