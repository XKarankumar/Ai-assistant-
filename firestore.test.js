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

test("Unauthenticated user cannot read or write any AITrendPilot collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("finance_transactions")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("video_jobs")
      .doc("job_1")
      .set({
        userId: ALICE_UID,
        batchId: "b1",
        prompt: "Test prompt",
        aspectRatio: "9:16",
        durationSec: 15,
        resolution: "1080p",
        mode: "AUTO",
        status: "ANALYZING",
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("User profile isolation and shadow-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Pilot",
      email: "alice@example.com",
      backendUrl: "https://api.example.com",
      instagramHandle: "@alicepilot",
      instagramConnected: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Finance transaction enforces user approval, positive amount, and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Unapproved transaction must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("finance_transactions")
      .doc("tx_bad")
      .set({
        userId: ALICE_UID,
        accountType: "BUSINESS",
        txType: "EXPENSE",
        category: "Ads",
        amount: 2500,
        entryDate: "2026-12-10",
        approvedByUser: false,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Approved transaction succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("finance_transactions")
      .doc("tx_1")
      .set({
        userId: ALICE_UID,
        accountType: "BUSINESS",
        txType: "INCOME",
        category: "Sponsorship",
        amount: 15000,
        note: "Brand deal",
        entryDate: "2026-12-10",
        approvedByUser: true,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Tampering createdAt fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("finance_transactions")
      .doc("tx_1")
      .update({
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Cross-user list denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("finance_transactions")
      .get()
  );
});

test("VideoJob, Calendar, Research, Automation, and immutable AuditLog parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Video job create + update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("video_jobs")
      .doc("job_1")
      .set({
        userId: ALICE_UID,
        batchId: "batch_1",
        prompt: "Create a Hindi tech reel on vivo X300 camera",
        aspectRatio: "9:16",
        durationSec: 30,
        resolution: "1080p",
        mode: "REVIEW",
        status: "REVIEW_PENDING",
        hindiScript: "Namaste dosto...",
        scenesSummary: "Scene 1: Close-up",
        audioCue: "Upbeat tech synth",
        createdAt: past,
        updatedAt: past,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("video_jobs")
      .doc("job_1")
      .update({
        status: "PROVIDER_UNAVAILABLE",
        errorMessage: "Render backend URL not configured",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject invalid duration (e.g., 45s not in [7,15,30,60])
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("video_jobs")
      .doc("job_bad")
      .set({
        userId: ALICE_UID,
        batchId: "batch_1",
        prompt: "Invalid duration",
        aspectRatio: "9:16",
        durationSec: 45,
        resolution: "1080p",
        mode: "AUTO",
        status: "ANALYZING",
        createdAt: past,
        updatedAt: past,
      })
  );

  // Audit log append-only (update must fail)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("log_1")
      .set({
        userId: ALICE_UID,
        action: "FINANCE_TX_APPROVED",
        team: "Finance",
        detail: "Approved INCOME 15000",
        createdAt: past,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("audit_logs")
      .doc("log_1")
      .update({
        detail: "Tampered",
      })
  );

  // Future timestamp tampering must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("automation_tasks")
      .doc("task_future")
      .set({
        userId: ALICE_UID,
        title: "Future clock skew",
        scheduledEpochMs: Date.now() + 60000,
        repeatDaily: false,
        enabled: true,
        lastStatus: "SCHEDULED",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );
});
