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
const WS_ID = "me_central_hub";
const JOIN_HASH = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4";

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

test("Unauthenticated user and non-members cannot read or write shared workspace subcollections", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("workspaces").doc(WS_ID).set({
      workspaceId: WS_ID,
      userId: ALICE_UID,
      displayName: "ME Central Hub",
      shopName: "ME Central Distribution",
      apiBaseUrl: "https://api.mostafizur-rahman.online/api",
      paymentGatewayUrl: "https://pay.mostafizur-rahman.online",
      emergencyUpiPause: false,
      bannerTitle: "Monsoon Offer",
      bannerImageUrl: "",
      textAdLine: "TEXT AD: Same-day dispatch",
      minApkVersion: "1.0.0",
      joinCodeHash: JOIN_HASH,
      createdAt: past,
      updatedAt: past,
    });
    await ctx.firestore().collection("workspaces").doc(WS_ID).collection("accounts").doc("ret_1").set({
      userId: ALICE_UID,
      name: "Ramesh",
      shopName: "Gupta Mart",
      phone: "+91 98111 22334",
      email: "ramesh@meretail.in",
      role: "retailer",
      approvalStatus: "approved",
      creditLimit: 50000.0,
      rankingEnabled: true,
      banned: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("workspaces").doc(WS_ID).get());
  await assertFails(unauthDb.collection("workspaces").doc(WS_ID).collection("accounts").get());

  // Bob is signed in, but not a member of WS_ID yet -> denied!
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("workspaces").doc(WS_ID).collection("accounts").get());
  await assertFails(
    bobDb.collection("workspaces").doc(WS_ID).collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      workspaceId: WS_ID,
      joinCodeHash: "wrong_join_code_hash_000000",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated device with valid join code joins workspace and syncs accounts across devices", async () => {
  const created = new Date(Date.now() - 10000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("workspaces").doc(WS_ID).set({
      workspaceId: WS_ID,
      userId: ALICE_UID,
      displayName: "ME Central Hub",
      shopName: "ME Central Distribution",
      apiBaseUrl: "https://api.mostafizur-rahman.online/api",
      paymentGatewayUrl: "https://pay.mostafizur-rahman.online",
      emergencyUpiPause: false,
      bannerTitle: "Monsoon Offer",
      bannerImageUrl: "",
      textAdLine: "TEXT AD: Same-day dispatch",
      minApkVersion: "1.0.0",
      joinCodeHash: JOIN_HASH,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("workspaces").doc(WS_ID).collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      workspaceId: WS_ID,
      joinCodeHash: JOIN_HASH,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob joins with matching joinCodeHash
  await assertSucceeds(
    bobDb.collection("workspaces").doc(WS_ID).collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      workspaceId: WS_ID,
      joinCodeHash: JOIN_HASH,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob registers a retailer account; Alice (Admin) reads and approves it
  await assertSucceeds(
    bobDb.collection("workspaces").doc(WS_ID).collection("accounts").doc("ret_phone2").set({
      userId: BOB_UID,
      name: "Phone Two Retailer",
      shopName: "Two Shop",
      phone: "+91 90000 11111",
      email: "ret2@meretail.in",
      role: "retailer",
      approvalStatus: "pending",
      creditLimit: 30000.0,
      rankingEnabled: true,
      banned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("workspaces").doc(WS_ID).collection("accounts").doc("ret_phone2").update({
      approvalStatus: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Order creation and deletion succeed for workspace members
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(WS_ID).collection("orders").doc("ord_test").set({
      userId: ALICE_UID,
      orderNumber: "ME-9999",
      dealerId: "dealer_1",
      retailerId: "ret_phone2",
      retailerName: "Two Shop",
      status: "accepted",
      paymentMode: "credit",
      subtotal: 1000.0,
      finalTotal: 1000.0,
      dealerNote: "Mistakenly accepted",
      lineItems: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("workspaces").doc(WS_ID).collection("orders").doc("ord_test").delete()
  );
});
