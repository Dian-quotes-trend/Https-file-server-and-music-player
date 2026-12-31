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
// 6. /public_bug_reports/{reportId} (Guest Create + Admin Triage Bucket)
// ---------------------------------------------------------------------------
test("Public bug reports: unauthenticated create succeeds; non-admin read/update fail; verified admin can triage", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const spoofAdminDb = testEnv
    .authenticatedContext("spoof_uid_002", {
      email: "kakumba19@gmail.com",
      email_verified: false,
    })
    .firestore();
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
      status: "open",
      createdAt: pastTimestamp(),
    })
  );

  // Unauthenticated, signed-in user & unverified admin reads/list/update/delete strictly denied
  await assertFails(unauthDb.collection("public_bug_reports").doc(reportId).get());
  await assertFails(unauthDb.collection("public_bug_reports").get());
  await assertFails(aliceDb.collection("public_bug_reports").doc(reportId).get());
  await assertFails(aliceDb.collection("public_bug_reports").get());
  await assertFails(spoofAdminDb.collection("public_bug_reports").get());
  await assertFails(
    unauthDb.collection("public_bug_reports").doc(reportId).update({
      description: "Tampered report",
    })
  );
  await assertFails(
    aliceDb.collection("public_bug_reports").doc(reportId).update({
      status: "resolved",
    })
  );
  await assertFails(unauthDb.collection("public_bug_reports").doc(reportId).delete());

  // Verified Admin can get, list, and mark resolved or reopen
  await assertSucceeds(adminDb.collection("public_bug_reports").doc(reportId).get());
  await assertSucceeds(adminDb.collection("public_bug_reports").get());
  await assertSucceeds(
    adminDb.collection("public_bug_reports").doc(reportId).update({
      status: "resolved",
      resolvedBy: "Kakumba19@gmail.com",
      updatedAt: pastTimestamp(500),
    })
  );
  await assertSucceeds(
    adminDb.collection("public_bug_reports").doc(reportId).update({
      status: "open",
      resolvedBy: null,
      updatedAt: pastTimestamp(250),
    })
  );

  // Admin cannot set invalid status or alter reporter payload fields
  await assertFails(
    adminDb.collection("public_bug_reports").doc(reportId).update({
      status: "hacked",
    })
  );
  await assertFails(
    adminDb.collection("public_bug_reports").doc(reportId).update({
      description: "Altered by admin",
    })
  );

  // Guests cannot pre-mark a report as resolved on create
  await assertFails(
    unauthDb.collection("public_bug_reports").doc("rep_bad_status").set({
      installId: "device-uuid-1234-5678",
      category: "Other",
      description: "Spoof status",
      appVersion: "4.7",
      versionCode: 11,
      source: "android",
      includeDeviceInfo: false,
      status: "resolved",
      createdAt: pastTimestamp(),
    })
  );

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

// ---------------------------------------------------------------------------
// 7. Admin Operator Console & Subscription Locks (Kakumba19@gmail.com)
// ---------------------------------------------------------------------------
test("Admin verified email can list devices, users, proofs and grant/revoke plans; unverified spoof denied", async () => {
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const spoofAdminDb = testEnv
    .authenticatedContext("spoof_uid_002", {
      email: "kakumba19@gmail.com",
      email_verified: false,
    })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastTimestamp();

  // Seed device metric
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    unauthDb.collection("public_device_metrics").doc("dev_ug_001").set({
      installId: "dev_ug_001",
      appVersion: "4.7",
      versionCode: 11,
      deviceManufacturer: "Samsung",
      deviceModel: "A54",
      deviceName: "Samsung A54",
      androidVersion: "14",
      apiLevel: 34,
      countryCode: "UG",
      countryName: "Uganda",
      locale: "en-UG",
      timezone: "Africa/Kampala",
      totalOpens: 5,
      opensLast7Days: 5,
      activeDaysLast7Days: 2,
      serverStarts: 3,
      lastActiveDate: "2026-12-30",
      signedIn: false,
      planTier: "free",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unverified email spoof & normal user cannot list devices or users
  await assertFails(spoofAdminDb.collection("public_device_metrics").get());
  await assertFails(spoofAdminDb.collection("users").get());
  await assertFails(aliceDb.collection("public_device_metrics").get());

  // Verified Admin can list devices & users and manually grant/revoke Pro
  await assertSucceeds(adminDb.collection("public_device_metrics").get());
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .set({
        tier: "lifetime",
        planName: "Lifetime Pro",
        active: true,
        proFeaturesUnlocked: true,
        expiresAtMs: 0,
        source: "admin_manual",
        grantedBy: "kakumba19@gmail.com",
        updatedAt: ts,
      })
  );
  await assertSucceeds(
    adminDb.collection("public_device_metrics").doc("dev_ug_001").update({
      planTier: "lifetime",
      updatedAt: pastTimestamp(500),
    })
  );
  // Admin cannot delete public_device_metrics
  await assertFails(adminDb.collection("public_device_metrics").doc("dev_ug_001").delete());
});

test("Trial claim atomic batch succeeds once per device and blocks repeat claims", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTimestamp();
  const sevenDaysAheadMs = Date.now() + 7 * 24 * 60 * 60 * 1000;

  // Standalone entitlement spoof without trial_claims lock fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("current")
      .set({
        tier: "trial",
        planName: "7-Day Free Trial",
        active: true,
        proFeaturesUnlocked: true,
        expiresAtMs: sevenDaysAheadMs,
        source: "trial",
        trialInstallId: "inst_fake_01",
        updatedAt: ts,
      })
  );

  // Atomic batch creating trial_claims lock + entitlement succeeds
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("trial_claims").doc("inst_real_01"), {
    installId: "inst_real_01",
    userId: ALICE_UID,
    createdAt: ts,
  });
  batch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("current"),
    {
      tier: "trial",
      planName: "7-Day Free Trial",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: sevenDaysAheadMs,
      source: "trial",
      trialInstallId: "inst_real_01",
      updatedAt: ts,
    }
  );
  await assertSucceeds(batch.commit());

  // Second user trying to claim trial on same installId fails
  const bobBatch = bobDb.batch();
  bobBatch.set(bobDb.collection("trial_claims").doc("inst_real_01"), {
    installId: "inst_real_01",
    userId: BOB_UID,
    createdAt: ts,
  });
  bobBatch.set(
    bobDb.collection("users").doc(BOB_UID).collection("entitlements").doc("current"),
    {
      tier: "trial",
      planName: "7-Day Free Trial",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: sevenDaysAheadMs,
      source: "trial",
      trialInstallId: "inst_real_01",
      updatedAt: ts,
    }
  );
  await assertFails(bobBatch.commit());
});

test("Payment submissions: atomic AI auto-approve works once per TX ID; owner/admin isolation enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();
  const thirtyDaysAheadMs = Date.now() + 30 * 24 * 60 * 60 * 1000;

  const baseSub = {
    userId: ALICE_UID,
    userEmail: "alice@example.com",
    userDisplayName: "Alice",
    installId: "inst_pay_01",
    selectedPlan: "monthly",
    expectedAmountUgx: 4000,
    status: "auto_approved",
    network: "MTN Mobile Money",
    recipientName: "Teddy Kirabo",
    recipientPhone: "0754851585",
    amountUgx: 4000,
    currency: "UGX",
    transactionId: "TXN9988776655",
    receiptDate: "2026-12-30",
    confidenceScore: 0.96,
    aiSummary: "High-confidence MTN receipt match",
    createdAt: ts,
    updatedAt: ts,
  };

  // Atomic auto-approve batch succeeds
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("used_transactions").doc("TXN9988776655"), {
    txId: "TXN9988776655",
    userId: ALICE_UID,
    submissionId: "pay_001",
    planTier: "monthly",
    amountUgx: 4000,
    createdAt: ts,
  });
  batch.set(aliceDb.collection("payment_submissions").doc("pay_001"), baseSub);
  batch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("current"),
    {
      tier: "monthly",
      planName: "Monthly Pro",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: thirtyDaysAheadMs,
      source: "ai_verified",
      lastTransactionId: "TXN9988776655",
      submissionId: "pay_001",
      updatedAt: ts,
    }
  );
  await assertSucceeds(batch.commit());

  // Cross-user cannot read Alice's submission or replay TX ID
  await assertFails(bobDb.collection("payment_submissions").doc("pay_001").get());
  const replayBatch = bobDb.batch();
  replayBatch.set(bobDb.collection("used_transactions").doc("TXN9988776655"), {
    txId: "TXN9988776655",
    userId: BOB_UID,
    submissionId: "pay_002",
    planTier: "monthly",
    amountUgx: 4000,
    createdAt: ts,
  });
  replayBatch.set(bobDb.collection("payment_submissions").doc("pay_002"), {
    ...baseSub,
    userId: BOB_UID,
  });
  await assertFails(replayBatch.commit());

  // Alice cannot modify review status; Admin can read & reject
  await assertFails(
    aliceDb.collection("payment_submissions").doc("pay_001").update({
      status: "approved",
      updatedAt: pastTimestamp(100),
    })
  );
  await assertSucceeds(adminDb.collection("payment_submissions").doc("pay_001").get());
  await assertSucceeds(
    adminDb.collection("payment_submissions").doc("pay_001").update({
      status: "rejected",
      reviewNote: "Not found on MoMo statement",
      reviewedBy: "kakumba19@gmail.com",
      updatedAt: pastTimestamp(100),
    })
  );
});

// ---------------------------------------------------------------------------
// 8. Dynamic Admin Billing Configuration (/app_config/billing)
// ---------------------------------------------------------------------------
test("App billing config: public get allowed, list denied, only verified admin can write valid config", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();

  const validBilling = {
    recipientPhone: "0772112233",
    recipientName: "Kakumba Admin",
    countryNotice: "Uganda Mobile Money",
    monthlyPriceUgx: 5000,
    quarterlyPriceUgx: 12000,
    lifetimePriceUgx: 20000,
    currency: "UGX",
    updatedBy: "kakumba19@gmail.com",
    updatedAt: ts,
  };

  // Non-admin & unauthenticated writes strictly rejected
  await assertFails(unauthDb.collection("app_config").doc("billing").set(validBilling));
  await assertFails(aliceDb.collection("app_config").doc("billing").set(validBilling));

  // Admin cannot write to arbitrary docId or invalid low price
  await assertFails(adminDb.collection("app_config").doc("other_doc").set(validBilling));
  await assertFails(
    adminDb.collection("app_config").doc("billing").set({
      ...validBilling,
      monthlyPriceUgx: 100,
    })
  );

  // Verified Admin can create & update valid billing config
  await assertSucceeds(adminDb.collection("app_config").doc("billing").set(validBilling));
  await assertSucceeds(unauthDb.collection("app_config").doc("billing").get());
  await assertSucceeds(aliceDb.collection("app_config").doc("billing").get());

  // Collection list & delete strictly blocked
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(adminDb.collection("app_config").doc("billing").delete());
});

// ---------------------------------------------------------------------------
// 9. Admin Cloud Analytics (collectionGroup entitlements + trial_claims list)
// ---------------------------------------------------------------------------
test("Admin analytics: verified admin can list trial_claims and collectionGroup entitlements; non-admin blocked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();
  const sevenDaysAheadMs = Date.now() + 7 * 24 * 60 * 60 * 1000;

  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("trial_claims").doc("inst_analytics_01"), {
    installId: "inst_analytics_01",
    userId: ALICE_UID,
    createdAt: ts,
  });
  batch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("current"),
    {
      tier: "trial",
      planName: "7-Day Free Trial",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: sevenDaysAheadMs,
      source: "trial",
      trialInstallId: "inst_analytics_01",
      updatedAt: ts,
    }
  );
  await assertSucceeds(batch.commit());

  // Unauthenticated and non-admin cannot list trial_claims or collectionGroup entitlements
  await assertFails(unauthDb.collection("trial_claims").get());
  await assertFails(aliceDb.collection("trial_claims").get());
  await assertFails(unauthDb.collectionGroup("entitlements").get());
  await assertFails(aliceDb.collectionGroup("entitlements").get());

  // Verified Admin can list both for analytics dashboard
  await assertSucceeds(adminDb.collection("trial_claims").get());
  await assertSucceeds(adminDb.collectionGroup("entitlements").get());
});

// ---------------------------------------------------------------------------
// 10. Promo Codes & Atomic Redemption
// ---------------------------------------------------------------------------
test("Promo codes: admin manages codes; signed-in user redeems once via atomic batch; banned/duplicate/inactive blocked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();
  const thirtyDaysAheadMs = Date.now() + 30 * 24 * 60 * 60 * 1000;

  // Non-admin cannot create or list promo codes
  await assertFails(
    aliceDb.collection("promo_codes").doc("LANPRO2026").set({
      code: "LANPRO2026",
      tier: "monthly",
      planName: "Monthly Pro",
      active: true,
      maxUses: 5,
      usesCount: 0,
      expiresAtMs: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("promo_codes").get());
  await assertFails(unauthDb.collection("promo_codes").doc("LANPRO2026").get());

  // Admin creates active promo code
  await assertSucceeds(
    adminDb.collection("promo_codes").doc("LANPRO2026").set({
      code: "LANPRO2026",
      tier: "monthly",
      planName: "Monthly Pro",
      active: true,
      maxUses: 2,
      usesCount: 0,
      expiresAtMs: 0,
      note: "Launch campaign",
      createdBy: "kakumba19@gmail.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice redeems atomically (redemption + promo increment + entitlement)
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("promo_redemptions").doc(`LANPRO2026_${ALICE_UID}`), {
    code: "LANPRO2026",
    userId: ALICE_UID,
    userEmail: "alice@example.com",
    installId: "inst_promo_alice",
    tier: "monthly",
    createdAt: ts,
  });
  batch.update(aliceDb.collection("promo_codes").doc("LANPRO2026"), {
    usesCount: 1,
    updatedAt: pastTimestamp(500),
  });
  batch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("current"),
    {
      tier: "monthly",
      planName: "Monthly Pro (Promo)",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: thirtyDaysAheadMs,
      source: "promo_code",
      lastTransactionId: "LANPRO2026",
      updatedAt: ts,
    }
  );
  await assertSucceeds(batch.commit());

  // Duplicate redemption by Alice fails
  const dupBatch = aliceDb.batch();
  dupBatch.set(aliceDb.collection("promo_redemptions").doc(`LANPRO2026_${ALICE_UID}`), {
    code: "LANPRO2026",
    userId: ALICE_UID,
    installId: "inst_promo_alice",
    tier: "monthly",
    createdAt: ts,
  });
  dupBatch.update(aliceDb.collection("promo_codes").doc("LANPRO2026"), {
    usesCount: 2,
    updatedAt: pastTimestamp(200),
  });
  await assertFails(dupBatch.commit());

  // Standalone entitlement spoof claiming promo_code without promo_redemptions fails
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("entitlements").doc("current").set({
      tier: "lifetime",
      planName: "Lifetime Spoof",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: 0,
      source: "promo_code",
      lastTransactionId: "FAKEPROMO",
      updatedAt: ts,
    })
  );
});

// ---------------------------------------------------------------------------
// 11. Global Broadcast Notice (/app_config/broadcast)
// ---------------------------------------------------------------------------
test("Broadcast notice: public get allowed, admin write/delete succeeds, non-admin denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();

  const notice = {
    title: "Maintenance Window",
    message: "Cloud sync upgraded for faster receipts.",
    severity: "info",
    active: true,
    actionLabel: "Got it",
    updatedBy: "kakumba19@gmail.com",
    updatedAt: ts,
  };

  await assertFails(unauthDb.collection("app_config").doc("broadcast").set(notice));
  await assertFails(aliceDb.collection("app_config").doc("broadcast").set(notice));
  await assertSucceeds(adminDb.collection("app_config").doc("broadcast").set(notice));
  await assertSucceeds(unauthDb.collection("app_config").doc("broadcast").get());
  await assertSucceeds(adminDb.collection("app_config").doc("broadcast").delete());
});

// ---------------------------------------------------------------------------
// 12. Device Bans (/device_bans/{installId})
// ---------------------------------------------------------------------------
test("Device bans: admin blocks abusive device; blocked device cannot claim trial or submit payment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();
  const bannedInstall = "inst_abusive_99";

  await assertFails(
    aliceDb.collection("device_bans").doc(bannedInstall).set({
      installId: bannedInstall,
      banned: true,
      reason: "Fake receipts",
      bannedBy: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(aliceDb.collection("device_bans").get());

  await assertSucceeds(
    adminDb.collection("device_bans").doc(bannedInstall).set({
      installId: bannedInstall,
      banned: true,
      reason: "Repeated fake screenshots",
      deviceName: "Fake Device",
      bannedBy: "kakumba19@gmail.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Device can read its own ban doc
  await assertSucceeds(unauthDb.collection("device_bans").doc(bannedInstall).get());

  // Banned device blocked from trial claim
  const trialBatch = aliceDb.batch();
  trialBatch.set(aliceDb.collection("trial_claims").doc(bannedInstall), {
    installId: bannedInstall,
    userId: ALICE_UID,
    createdAt: ts,
  });
  trialBatch.set(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("current"),
    {
      tier: "trial",
      planName: "7-Day Free Trial",
      active: true,
      proFeaturesUnlocked: true,
      expiresAtMs: Date.now() + 7 * 24 * 60 * 60 * 1000,
      source: "trial",
      trialInstallId: bannedInstall,
      updatedAt: ts,
    }
  );
  await assertFails(trialBatch.commit());

  // Banned device blocked from payment submission
  await assertFails(
    aliceDb.collection("payment_submissions").doc("pay_banned_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userDisplayName: "Alice",
      installId: bannedInstall,
      selectedPlan: "monthly",
      expectedAmountUgx: 4000,
      status: "pending_review",
      network: "MTN Mobile Money",
      recipientName: "Teddy Kirabo",
      recipientPhone: "0754851585",
      amountUgx: 4000,
      currency: "UGX",
      transactionId: "TXBANNED1",
      receiptDate: "2026-12-30",
      confidenceScore: 0.5,
      aiSummary: "Test",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin unban restores access
  await assertSucceeds(
    adminDb.collection("device_bans").doc(bannedInstall).delete()
  );
});

// ---------------------------------------------------------------------------
// 13. Multi-country billing config optional fields
// ---------------------------------------------------------------------------
test("Billing config supports multi-country metadata while preserving legacy UGX fields", async () => {
  const adminDb = testEnv
    .authenticatedContext("admin_uid_001", {
      email: "Kakumba19@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ts = pastTimestamp();
  await assertSucceeds(
    adminDb.collection("app_config").doc("billing").set({
      recipientPhone: "0754851585",
      recipientName: "Teddy Kirabo",
      countryNotice: "East & West Africa Mobile Money",
      monthlyPriceUgx: 4000,
      quarterlyPriceUgx: 10000,
      lifetimePriceUgx: 15000,
      currency: "UGX",
      multiCountryEnabled: true,
      enabledCountries: ["UG", "KE", "TZ", "RW", "GH", "NG", "INTL"],
      countryConfigs: {
        KE: {
          phone: "+254700000000",
          name: "Teddy Kirabo",
          currency: "KES",
          monthlyPrice: 150,
        },
      },
      updatedBy: "kakumba19@gmail.com",
      updatedAt: ts,
    })
  );
});
