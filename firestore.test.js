const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    wellName: "منقب الفجوة رقم 1",
    ownerName: "أحمد بن علي",
    permitNumber: "R-2025-104",
    locationName: "بسكرة - طولقة",
    wellCoordinates: "X=732450, Y=3845120",
    wellCoordSystem: "UTM 31N",
    landCoordinates: "A(732400,3845100) B(732500,3845100)",
    flowRate: "12 ل/ث",
    area: "4.5 هكتار",
    depth: "185 م",
    waterLevel: "42 م",
    casingDiameter: "200 مم",
    pumpDetails: "مضخة غاطسة 25 حصان",
    waterUse: "سقي فلاحي",
    aquiferType: "الألبيان",
    drillingDate: "2024-06-15",
    status: "مستغل",
    extraDetails: "مياه عذبة، تم تجريب الضخ بنجاح",
    sourceType: "ai_scan",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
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

test("Unauthenticated user cannot read or write boreholes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/boreholes`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/boreholes`).doc("well_1").set(validPayload(ALICE_UID)));
});

test("Owner can create, list, read, partially update, and delete valid borehole", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection(`users/${ALICE_UID}/boreholes`).doc("well_1");

  // Create
  await assertSucceeds(ref.set(validPayload(ALICE_UID)));
  // List (empty & non-empty subcollection)
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/boreholes`).get());
  // Get
  await assertSucceeds(ref.get());
  // Partial update preserving immutable fields
  await assertSucceeds(ref.update({
    flowRate: "15 ل/ث",
    area: "6 هكتار",
    extraDetails: "تم تحديث القياس الميداني",
    updatedAt: new Date(Date.now() - 500),
  }));
  // Delete
  await assertSucceeds(ref.delete());
});

test("Owner cannot spoof userId, mutate createdAt, inject extra keys, or use future timestamp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection(`users/${ALICE_UID}/boreholes`);

  // Wrong userId
  await assertFails(col.doc("bad_uid").set(validPayload(BOB_UID)));
  // Extra @DocumentId 'id' field
  await assertFails(col.doc("with_id").set(validPayload(ALICE_UID, { id: "with_id" })));
  // Ghost field
  await assertFails(col.doc("ghost").set(validPayload(ALICE_UID, { isVerified: true })));
  // Invalid sourceType
  await assertFails(col.doc("bad_src").set(validPayload(ALICE_UID, { sourceType: "import" })));
  // Oversized extraDetails (>3000)
  await assertFails(col.doc("too_big").set(validPayload(ALICE_UID, { extraDetails: "x".repeat(3001) })));
  // Future timestamp
  await assertFails(col.doc("future_ts").set(validPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })));

  // Valid create, then attempt immutable createdAt change
  await assertSucceeds(col.doc("well_imm").set(validPayload(ALICE_UID)));
  await assertFails(col.doc("well_imm").update({
    createdAt: new Date(Date.now() - 100),
    updatedAt: new Date(Date.now() - 100),
  }));
  // Attempt sourceType change
  await assertFails(col.doc("well_imm").update({
    sourceType: "manual",
    updatedAt: new Date(Date.now() - 100),
  }));
});

test("Cross-user access is completely denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection(`users/${BOB_UID}/boreholes`).doc("bob_well").set(validPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/boreholes`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/boreholes`).doc("bob_well").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/boreholes`).doc("bob_well").update({
    flowRate: "99",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(aliceDb.collection(`users/${BOB_UID}/boreholes`).doc("bob_well").delete());
});
