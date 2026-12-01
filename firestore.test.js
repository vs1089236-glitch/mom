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
const ADMIN_UID = "admin_uid_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validUserPayload(uid, mobile = "9876543210", referralCode = "SDALICE1") {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "Alice Kumar",
    email: "alice@example.com",
    mobileNumber: mobile,
    passwordHash: "a".repeat(64),
    passwordSalt: "b".repeat(32),
    balance: 0,
    totalDeposited: 0,
    totalCommission: 0,
    totalWithdrawn: 0,
    referralCode,
    referralEarnings: 0,
    referralCount: 0,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("depositRequests").get());
  await assertFails(unauthDb.collection("withdrawalRequests").get());
  await assertFails(unauthDb.collection("liveFeed").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
});

test("User registration enforces zero initial balance and rejects self-inflation or ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Valid create
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  // Reject non-zero starting balance
  const inflated = validUserPayload(BOB_UID, "9123456789", "SDBOB123");
  inflated.balance = 50000;
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(BOB_UID).set(inflated));

  // Reject ghost field (isAdmin)
  const shadow = validUserPayload(BOB_UID, "9123456789", "SDBOB123");
  shadow.isAdmin = true;
  await assertFails(bobDb.collection("users").doc(BOB_UID).set(shadow));

  // Reject owner trying to update their own balance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      balance: 100000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Allow owner updating mobile/password hash only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("PII isolation: Bob cannot read Alice profile or transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(bobDb.collection("users").get());
});

test("Deposit request enforces 10k-100k bounds, 8% commission, OTP, and admin-only approval", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));

  const now = new Date(Date.now() - 1000);

  // Below minimum 10,000 fails
  await assertFails(
    aliceDb.collection("depositRequests").doc("dep_low").set({
      userId: ALICE_UID,
      mobileNumber: "9876543210",
      userName: "Alice Kumar",
      amount: 5000,
      commission: 400,
      totalCredit: 5400,
      upiId: "vishalkumar90@upi",
      utrNumber: "UTR123456789",
      otpVerified: true,
      status: "pending",
      userTxId: "tx_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Tampered commission (not 8%) fails
  await assertFails(
    aliceDb.collection("depositRequests").doc("dep_bad_comm").set({
      userId: ALICE_UID,
      mobileNumber: "9876543210",
      userName: "Alice Kumar",
      amount: 10000,
      commission: 2000,
      totalCredit: 12000,
      upiId: "vishalkumar90@upi",
      utrNumber: "UTR123456789",
      otpVerified: true,
      status: "pending",
      userTxId: "tx_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid 25,000 deposit with 8% (2,000) commission succeeds
  await assertSucceeds(
    aliceDb.collection("depositRequests").doc("dep_1").set({
      userId: ALICE_UID,
      mobileNumber: "9876543210",
      userName: "Alice Kumar",
      amount: 25000,
      commission: 2000,
      totalCredit: 27000,
      upiId: "vishalkumar90@upi",
      utrNumber: "UTR412985741234",
      otpVerified: true,
      status: "pending",
      userTxId: "tx_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds, unfiltered query fails for regular user
  await assertSucceeds(aliceDb.collection("depositRequests").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("depositRequests").get());

  // Regular user cannot self-approve
  await assertFails(
    aliceDb.collection("depositRequests").doc("dep_1").update({
      status: "approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Spoofed admin (email_verified: false) fails
  const spoofAdminDb = testEnv.authenticatedContext("spoof", {
    email: "vs1089236@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofAdminDb.collection("depositRequests").doc("dep_1").update({
      status: "approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified admin succeeds & cannot re-approve once terminal
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "vs1089236@gmail.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    adminDb.collection("depositRequests").doc("dep_1").update({
      status: "approved",
      adminNote: "UTR verified",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    adminDb.collection("depositRequests").doc("dep_1").update({
      status: "rejected",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Withdrawal request enforces balance check and 1,000-100,000 bounds", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const u = validUserPayload(ALICE_UID);
    u.balance = 5000;
    await db.collection("users").doc(ALICE_UID).set(u);
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Exceeding balance fails
  await assertFails(
    aliceDb.collection("withdrawalRequests").doc("w_over").set({
      userId: ALICE_UID,
      mobileNumber: "9876543210",
      userName: "Alice Kumar",
      amount: 10000,
      payoutDestination: "alice@okaxis",
      otpVerified: true,
      status: "pending",
      userTxId: "tx_w1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Below 1,000 fails
  await assertFails(
    aliceDb.collection("withdrawalRequests").doc("w_low").set({
      userId: ALICE_UID,
      mobileNumber: "9876543210",
      userName: "Alice Kumar",
      amount: 500,
      payoutDestination: "alice@okaxis",
      otpVerified: true,
      status: "pending",
      userTxId: "tx_w2",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid withdrawal within balance succeeds
  await assertSucceeds(
    aliceDb.collection("withdrawalRequests").doc("w_ok").set({
      userId: ALICE_UID,
      mobileNumber: "9876543210",
      userName: "Alice Kumar",
      amount: 2500,
      payoutDestination: "alice@okaxis",
      otpVerified: true,
      status: "pending",
      userTxId: "tx_w3",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Live feed enforces visibility query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("liveFeed").doc("feed_1").set({
      userId: ALICE_UID,
      maskedPhone: "******3210",
      eventType: "deposit_pending",
      amount: 10000,
      commission: 800,
      label: "Deposit ₹10,000 Submitted",
      visibility: "public",
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("liveFeed").where("visibility", "==", "public").get());
  await assertFails(aliceDb.collection("liveFeed").get());
});
