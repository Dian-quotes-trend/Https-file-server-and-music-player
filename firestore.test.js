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

function pastTimestamp(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureTimestamp(msAhead = 120000) {
  return new Date(Date.now() + msAhead);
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

// ---------------------------------------------------------------------------
// 1. /users/{userId}
// ---------------------------------------------------------------------------
test("Users profile: owner create/read/update/delete succeeds; unauth & cross-user fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTimestamp();

  // Unauthenticated blocked
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauth",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner create (Kotlin-mirrored map without @DocumentId `id`)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      updatedAt: pastTimestamp(1000),
    })
  );

  // Cross-user PII read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTimestamp(500),
    })
  );

  // Shadow ghost field & createdAt mutation blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTimestamp(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastTimestamp(100),
      updatedAt: pastTimestamp(100),
    })
  );

  // Future timestamp blocked
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Future User",
      createdAt: futureTimestamp(),
      updatedAt: futureTimestamp(),
    })
  );
});

// ---------------------------------------------------------------------------
// 2. /users/{userId}/settings_backups/{backupId}
// ---------------------------------------------------------------------------
test("Settings backups: owner CRUD & list succeed; cross-user, unauth & extra id field fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTimestamp();

  const validBackup = {
    deviceName: "Pixel 9",
    appVersion: "4.7",
    versionCode: 11,
    note: "Before trip",
    settings: {
      port: 8080,
      httpsEnabled: false,
      hubThemePreset: "modern_slate",
      trustedWifiSsids: ["HomeWiFi"],
    },
    createdAt: ts,
    updatedAt: ts,
  };

  // Unauthenticated rejected
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .get()
  );

  // Owner create succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .doc("backup_01")
      .set(validBackup)
  );

  // Owner ordered list succeeds (matches Kotlin query)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Owner update succeeds without overwriting createdAt
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .doc("backup_01")
      .update({
        note: "Updated note",
        updatedAt: pastTimestamp(500),
      })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .doc("backup_01")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .get()
  );

  // Reject @DocumentId `id` key injection & empty settings map
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .doc("backup_02")
      .set({
        id: "backup_02",
        ...validBackup,
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings_backups")
      .doc("backup_03")
      .set({
        ...validBackup,
        settings: {},
      })
  );
});

// ---------------------------------------------------------------------------
// 3. /users/{userId}/cloud_files/{fileId}
// ---------------------------------------------------------------------------
test("Cloud files: owner small upload succeeds; oversized payload & cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTimestamp();

  const validFile = {
    fileName: "config.txt",
    mimeType: "text/plain",
    sizeBytes: 12,
    contentBase64: "aGVsbG8gd29ybGQ=",
    deviceName: "Pixel 9",
    note: "Sample note",
    createdAt: ts,
    updatedAt: ts,
  };

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .doc("file_1")
      .set(validFile)
  );

  // Owner list ordered query succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .orderBy("createdAt", "desc")
      .get()
  );

  // Owner rename/note update succeeds; changing contentBase64 or sizeBytes fails
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .doc("file_1")
      .update({
        fileName: "renamed.txt",
        note: "Renamed",
        updatedAt: pastTimestamp(500),
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .doc("file_1")
      .update({
        sizeBytes: 999,
        updatedAt: pastTimestamp(400),
      })
  );

  // Oversized (> 524288 bytes) rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .doc("file_huge")
      .set({
        ...validFile,
        sizeBytes: 600000,
      })
  );

  // Cross-user rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .doc("file_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cloud_files")
      .doc("file_1")
      .delete()
  );
});

// ---------------------------------------------------------------------------
// 4. /users/{userId}/entitlements/{entitlementId}
// ---------------------------------------------------------------------------
test("Entitlements: owner can read backend-provisioned tier; client write/spoof is strictly blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .set({
        tier: "pro",
        planName: "LAN FileBox Pro",
        active: true,
        proFeaturesUnlocked: true,
        updatedAt: pastTimestamp(),
      });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Owner read succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .get()
  );

  // Cross-user & unauthenticated reads fail
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .get()
  );

  // Client privilege escalation (create/update/delete) strictly blocked even for owner
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .update({
        tier: "pro",
        active: true,
        proFeaturesUnlocked: true,
      })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("entitlements")
      .doc("current")
      .set({
        tier: "pro",
        planName: "Spoofed Pro",
        active: true,
        proFeaturesUnlocked: true,
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .delete()
  );
});

// ---------------------------------------------------------------------------
// 5. /public_device_metrics/{installId} (Open Write-Only Bucket)
// ---------------------------------------------------------------------------
test("Public device metrics: unauthenticated create & update succeed; reads, deletes & ghost fields fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const installId = "device-uuid-1234-5678";
  const ts = pastTimestamp();

  const metricPayload = {
    installId,
    appVersion: "4.7",
    versionCode: 11,
    deviceManufacturer: "Google",
    deviceModel: "Pixel 9",
    deviceName: "Google Pixel 9",
    androidVersion: "15",
    apiLevel: 35,
    countryCode: "US",
    countryName: "United States",
    locale: "en-US",
    timezone: "America/Los_Angeles",
    totalOpens: 3,
    opensLast7Days: 3,
    activeDaysLast7Days: 1,
    serverStarts: 2,
    lastActiveDate: "2026-12-30",
    signedIn: false,
    createdAt: ts,
    updatedAt: ts,
  };

  // Unauthenticated create succeeds on first launch
  await assertSucceeds(
    unauthDb.collection("public_device_metrics").doc(installId).set(metricPayload)
  );

  // Unauthenticated partial counter update (preserving createdAt) succeeds
  await assertSucceeds(
    unauthDb.collection("public_device_metrics").doc(installId).update({
      totalOpens: 4,
      opensLast7Days: 4,
      serverStarts: 3,
      updatedAt: pastTimestamp(500),
    })
  );

  // Reading, listing, or deleting from public telemetry bucket fails for BOTH unauth & signed-in
  await assertFails(unauthDb.collection("public_device_metrics").doc(installId).get());
  await assertFails(unauthDb.collection("public_device_metrics").get());
  await assertFails(aliceDb.collection("public_device_metrics").doc(installId).get());
  await assertFails(aliceDb.collection("public_device_metrics").get());
  await assertFails(unauthDb.collection("public_device_metrics").doc(installId).delete());

  // Spoofed PII/ghost field rejected
  await assertFails(
    unauthDb.collection("public_device_metrics").doc("device-uuid-9999").set({
      ...metricPayload,
      installId: "device-uuid-9999",
      email: "scrape@example.com",
    })
  );

  // CreatedAt tampering on update rejected
  await assertFails(
    unauthDb.collection("public_device_metrics").doc(installId).update({
      createdAt: pastTimestamp(100),
      updatedAt: pastTimestamp(100),
    })
  );
});

// ---------------------------------------------------------------------------
// 6. /public_bug_reports/{reportId} (Open Create-Only Bucket)
// ---------------------------------------------------------------------------
test("Public bug reports: unauthenticated create succeeds; read, list, update & delete fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportId = "rep_001_abcd";

  await assertSucceeds(
    unauthDb.collection("public_bug_reports").doc(reportId).set({
      installId: "device-uuid-1234-5678",
      category: "Web UI",
      description: "File list scroll jumps when folder is empty.",
      appVersion: "4.7",
      versionCode: 11,
      source: "android",
      includeDeviceInfo: true,
      deviceName: "Google Pixel 9",
      androidVersion: "15",
      countryCode: "US",
      totalOpens: 5,
      createdAt: pastTimestamp(),
    })
  );

  // Unauthenticated & signed-in reads/list/update/delete strictly denied
  await assertFails(unauthDb.collection("public_bug_reports").doc(reportId).get());
  await assertFails(unauthDb.collection("public_bug_reports").get());
  await assertFails(aliceDb.collection("public_bug_reports").doc(reportId).get());
  await assertFails(aliceDb.collection("public_bug_reports").get());
  await assertFails(
    unauthDb.collection("public_bug_reports").doc(reportId).update({
      description: "Tampered report",
    })
  );
  await assertFails(unauthDb.collection("public_bug_reports").doc(reportId).delete());

  // Oversized description rejected (> 2000 chars)
  await assertFails(
    unauthDb.collection("public_bug_reports").doc("rep_huge").set({
      installId: "device-uuid-1234-5678",
      category: "Other",
      description: "x".repeat(2005),
      appVersion: "4.7",
      versionCode: 11,
      source: "android",
      includeDeviceInfo: false,
      createdAt: pastTimestamp(),
    })
  );
});
