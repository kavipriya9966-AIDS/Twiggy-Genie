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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Ananya Rao",
    address: "100 Feet Road, Indiranagar",
    city: "Bengaluru",
    diet: "veg",
    allergens: ["peanut"],
    defaultBudget: 500,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCartItem(uid, ts) {
  return {
    userId: uid,
    dishId: "D0001",
    restaurantId: "R001",
    restaurantName: "Chaat Hub 1",
    dishName: "Mysore Masala Dosa",
    unitPrice: 343,
    quantity: 1,
    vegType: "veg",
    jainFriendly: false,
    spiceLevel: 4,
    prepMinutes: 10,
    allergens: [],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validOrder(uid, ts) {
  return {
    userId: uid,
    orderNumber: "TWG-1001",
    restaurantId: "R001",
    restaurantName: "Chaat Hub 1",
    confirmationId: "CONF-abcdef123456",
    status: "PLACED",
    deliveryAddress: "100 Feet Road, Indiranagar",
    city: "Bengaluru",
    subtotal: 343,
    deliveryFee: 35,
    total: 378,
    etaMinutes: 24,
    itemsSummary: "1x Mysore Masala Dosa",
    itemCount: 1,
    items: [{ dishId: "D0001", dishName: "Mysore Masala Dosa", quantity: 1, unitPrice: 343 }],
    highValueConfirmed: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("cartItems").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("orders").get());
});

test("User profile: owner create, partial update, cross-user denied, shadow field denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get()); // no blanket list

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      diet: "jain",
      allergens: ["peanut", "dairy"],
      defaultBudget: 650,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field denied
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfile(BOB_UID, ts),
      isAdmin: true,
    })
  );

  // Future timestamp denied
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(validProfile(BOB_UID, new Date(Date.now() + 60000)))
  );
});

test("Cart items: owner CRUD succeeds, cross-user denied, id field rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("D0001").set(validCartItem(ALICE_UID, ts))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("D0001").update({
      quantity: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cartItems").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cartItems").doc("D0002").set({
      ...validCartItem(ALICE_UID, ts),
      id: "D0002",
    })
  );
});

test("Orders: strict state progression and terminal locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  const orderRef = aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc("ORD_1");
  await assertSucceeds(orderRef.set(validOrder(ALICE_UID, ts)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("orders").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("orders").doc("ORD_1").get());

  // Cannot skip directly from PLACED to DELIVERED
  await assertFails(
    orderRef.update({ status: "DELIVERED", etaMinutes: 0, updatedAt: new Date(Date.now() - 1000) })
  );

  // Valid lifecycle progression
  for (const [status, eta] of [
    ["ACCEPTED", 20],
    ["PREPARING", 14],
    ["OUT_FOR_DELIVERY", 8],
    ["DELIVERED", 1],
  ]) {
    await assertSucceeds(
      orderRef.update({ status, etaMinutes: eta, updatedAt: new Date(Date.now() - 500) })
    );
  }

  // Terminal state locked: cannot cancel or mutate DELIVERED
  await assertFails(
    orderRef.update({ status: "CANCELLED", etaMinutes: 0, updatedAt: new Date(Date.now() - 200) })
  );

  // Cannot delete order
  await assertFails(orderRef.delete());
});

test("Chat messages: create/list/delete scoped to owner, no updates allowed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 3000);
  const msgRef = aliceDb.collection("users").doc(ALICE_UID).collection("chatMessages").doc("MSG_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "user",
      text: "order something spicy under 300",
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("chatMessages").get());
  await assertFails(msgRef.update({ text: "tampered" }));
  await assertSucceeds(msgRef.delete());
});
