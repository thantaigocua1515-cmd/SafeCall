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

// --- 1. UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("community_reports")
      .where("visibility", "==", "community")
      .get()
  );
  await assertFails(
    unauthDb.collection("community_reports").doc("rep_0909123456").set({
      reporterId: ALICE_UID,
      normalizedPhone: "+84909123456",
      displayPhone: "0909 123 456",
      category: "BANK_OTP",
      riskLevel: "DANGER",
      description: "Giả mạo ngân hàng đòi OTP",
      reportCount: 1,
      visibility: "community",
      createdAt: now,
      updatedAt: now,
    })
  );
});

// --- 2. USER PROTECTION PROFILE ISOLATION & SCHEMA ---

test("Owner can create and update their protection profile; cross-user & shadow updates fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid create matching Kotlin ProtectionProfile write payload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      autoBlockCalls: true,
      smsScanEnabled: true,
      communityAlertsEnabled: true,
      blockThreshold: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoBlockCalls: false,
      blockThreshold: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user read & write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      autoBlockCalls: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject listing /users root
  await assertFails(aliceDb.collection("users").get());

  // Reject shadow field injection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoBlockCalls: true,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

// --- 3. PRIVATE ALERT HISTORY SUBCOLLECTION ---

test("Owner can manage private alert_history; cross-user & malformed writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid Kotlin AlertHistoryEvent create payload (no `id` key)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .doc("evt_1")
      .set({
        userId: ALICE_UID,
        phoneNumber: "+84912345678",
        eventType: "SMS_ALERT",
        riskLevel: "DANGER",
        riskScore: 92,
        category: "BANK_OTP",
        reasonSummary: "Phát hiện đường link giả mạo ngân hàng và yêu cầu mã OTP",
        messageSnippet: "Tai khoan bi khoa, truy cap http://vcb-verify.xyz de xac minh OTP",
        acknowledged: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Valid list on user-scoped subcollection (no filter needed, wildcard isolated)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alert_history").get()
  );

  // Valid partial update (acknowledged toggle)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .doc("evt_1")
      .update({
        acknowledged: true,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject writing @DocumentId `id` field inside document body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .doc("evt_2")
      .set({
        id: "evt_2",
        userId: ALICE_UID,
        phoneNumber: "+84912345678",
        eventType: "CALL_BLOCKED",
        riskLevel: "DANGER",
        riskScore: 88,
        category: "IMPERSONATION",
        reasonSummary: "Số trong danh sách đen cộng đồng",
        acknowledged: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject cross-user list, get, update, delete
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("alert_history").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .doc("evt_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .doc("evt_1")
      .delete()
  );

  // Owner can delete own history item
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alert_history")
      .doc("evt_1")
      .delete()
  );
});

// --- 4. SHARED COMMUNITY SCAM BLACKLIST ---

test("Community blacklist enforces query filter, Tier 1/Tier 2 updates, and anti-spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Alice creates a community scam report (doc ID sanitized without '+')
  await assertSucceeds(
    aliceDb.collection("community_reports").doc("phone_84988777666").set({
      reporterId: ALICE_UID,
      normalizedPhone: "+84988777666",
      displayPhone: "0988 777 666",
      category: "IMPERSONATION",
      riskLevel: "SUSPICIOUS",
      description: "Giả danh cán bộ thuế yêu cầu cài ứng dụng lạ",
      reportCount: 1,
      visibility: "community",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered community list query succeeds for both Alice and Bob
  await assertSucceeds(
    bobDb
      .collection("community_reports")
      .where("visibility", "==", "community")
      .get()
  );

  // Unfiltered list query MUST fail (rules are not filters)
  await assertFails(bobDb.collection("community_reports").get());

  // Tier 2: Bob can confirm/upvote (+1) and escalate riskLevel to DANGER
  await assertSucceeds(
    bobDb.collection("community_reports").doc("phone_84988777666").update({
      reportCount: 2,
      riskLevel: "DANGER",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Tier 2 abuse: Bob CANNOT jump reportCount by +10 or overwrite description
  await assertFails(
    bobDb.collection("community_reports").doc("phone_84988777666").update({
      reportCount: 12,
      riskLevel: "DANGER",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("community_reports").doc("phone_84988777666").update({
      description: "Tampered description",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob CANNOT delete Alice's report
  await assertFails(
    bobDb.collection("community_reports").doc("phone_84988777666").delete()
  );

  // Identity spoofing on create: Bob cannot impersonate Alice as reporterId
  await assertFails(
    bobDb.collection("community_reports").doc("phone_84911222333").set({
      reporterId: ALICE_UID,
      normalizedPhone: "+84911222333",
      displayPhone: "0911 222 333",
      category: "SPAM_CALL",
      riskLevel: "SUSPICIOUS",
      description: "Spoofed",
      reportCount: 1,
      visibility: "community",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Tier 1: Alice (owner) can edit description and delete her report
  await assertSucceeds(
    aliceDb.collection("community_reports").doc("phone_84988777666").update({
      description: "Đã xác nhận giả danh cơ quan thuế và gửi link độc hại",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("community_reports").doc("phone_84988777666").delete()
  );
});
