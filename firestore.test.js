const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const STAFF_UID = "staff_uid_002";
const OUTSIDER_UID = "outsider_uid_003";
const BRGY_ID = "brgy_san_isidro";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

async function seedWorkspaceAndStaff() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = pastDate(20000);
    await db.collection("barangays").doc(BRGY_ID).set({
      ownerId: ADMIN_UID,
      name: "Barangay San Isidro",
      municipality: "Quezon City",
      lowStockThresholdDefault: 5,
      memberUids: [ADMIN_UID, STAFF_UID],
      createdAt: now,
      updatedAt: now,
    });
    await db
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("members")
      .doc(ADMIN_UID)
      .set({
        barangayId: BRGY_ID,
        memberUid: ADMIN_UID,
        ownerId: ADMIN_UID,
        memberUids: [ADMIN_UID, STAFF_UID],
        displayName: "Kapitan Admin",
        email: "admin@barangay.ph",
        role: "ADMIN",
        status: "ACTIVE",
        createdAt: now,
        updatedAt: now,
      });
    await db
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("members")
      .doc(STAFF_UID)
      .set({
        barangayId: BRGY_ID,
        memberUid: STAFF_UID,
        ownerId: ADMIN_UID,
        memberUids: [ADMIN_UID, STAFF_UID],
        displayName: "Secretary Staff",
        email: "staff@barangay.ph",
        role: "STAFF",
        status: "ACTIVE",
        createdAt: now,
        updatedAt: now,
      });
  });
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

test("Unauthenticated user cannot read or write any collection", async () => {
  await seedWorkspaceAndStaff();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(
    unauthDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .where("memberUids", "array-contains", ADMIN_UID)
      .get()
  );
});

test("User profile PII isolation: owner can read/write, other user cannot", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: "admin@barangay.ph",
      displayName: "Kapitan Admin",
      activeBarangayId: BRGY_ID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(outsiderDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(
    outsiderDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );
});

test("Admin & Staff can create/query inventory items; Staff cannot delete or escalate role; Outsider denied", async () => {
  await seedWorkspaceAndStaff();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const ts = pastDate(5000);

  // Admin creates item (mirroring Kotlin payload without @DocumentId id)
  await assertSucceeds(
    adminDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_001")
      .set({
        barangayId: BRGY_ID,
        ownerId: ADMIN_UID,
        memberUids: [ADMIN_UID, STAFF_UID],
        itemCode: "BRGY-2026-0001",
        qrCode: "BRGY-QR:brgy_san_isidro:BRGY-2026-0001",
        name: "Portable Rescue Generator",
        categoryId: "cat_disaster",
        categoryName: "Disaster Response Equipment",
        description: "5kVA emergency generator",
        brand: "Honda",
        model: "EU3000i",
        serialNumber: "SN-99881",
        quantity: 3,
        availableQuantity: 3,
        minStockLevel: 1,
        unit: "units",
        acquisitionDate: "2026-01-15",
        acquisitionCost: 45000,
        condition: "GOOD",
        locationId: "loc_drrmo",
        locationName: "DRRMO Storage Room",
        personInCharge: "Kagawad Reyes",
        supplier: "Metro Civic Supply",
        status: "AVAILABLE",
        createdByUid: ADMIN_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject ghost `id` field or future timestamp
  await assertFails(
    adminDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_bad")
      .set({
        id: "item_bad",
        barangayId: BRGY_ID,
        ownerId: ADMIN_UID,
        memberUids: [ADMIN_UID],
        itemCode: "BRGY-2026-9999",
        qrCode: "QR-BAD",
        name: "Bad Item",
        categoryId: "cat_1",
        categoryName: "Other",
        quantity: 1,
        availableQuantity: 1,
        minStockLevel: 1,
        unit: "pcs",
        acquisitionCost: 100,
        condition: "GOOD",
        status: "AVAILABLE",
        createdByUid: ADMIN_UID,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Scoped query succeeds for Staff; unfiltered query fails
  await assertSucceeds(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .where("memberUids", "array-contains", STAFF_UID)
      .get()
  );
  await assertFails(
    staffDb.collection("barangays").doc(BRGY_ID).collection("items").get()
  );

  // Outsider cannot read or list
  await assertFails(
    outsiderDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_001")
      .get()
  );
  await assertFails(
    outsiderDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .where("memberUids", "array-contains", STAFF_UID)
      .get()
  );

  // Staff can update authorized operational fields (condition, status, availableQuantity)
  await assertSucceeds(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_001")
      .update({
        availableQuantity: 2,
        status: "PARTIALLY_BORROWED",
        updatedAt: pastDate(1000),
      })
  );

  // Staff CANNOT change itemCode/qrCode or delete item or promote themselves to ADMIN
  await assertFails(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_001")
      .update({
        qrCode: "HIJACKED_QR",
        updatedAt: pastDate(1000),
      })
  );
  await assertFails(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_001")
      .delete()
  );
  await assertFails(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("members")
      .doc(STAFF_UID)
      .update({
        role: "ADMIN",
        updatedAt: pastDate(1000),
      })
  );

  // Admin CAN delete
  await assertSucceeds(
    adminDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("items")
      .doc("item_001")
      .delete()
  );
});

test("Borrow record terminal state lock & tamper-proof audit logs", async () => {
  await seedWorkspaceAndStaff();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("borrow_records")
      .doc("borrow_1")
      .set({
        barangayId: BRGY_ID,
        ownerId: ADMIN_UID,
        memberUids: [ADMIN_UID, STAFF_UID],
        itemId: "item_001",
        itemCode: "BRGY-2026-0001",
        itemName: "Generator",
        quantity: 1,
        borrowerName: "Juan Dela Cruz",
        borrowDate: "2026-12-01",
        expectedReturnDate: "2026-12-05",
        status: "BORROWED",
        handledByUid: STAFF_UID,
        handledByName: "Secretary Staff",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Staff marks returned
  await assertSucceeds(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("borrow_records")
      .doc("borrow_1")
      .update({
        status: "RETURNED",
        actualReturnDate: "2026-12-06",
        returnedToName: "Secretary Staff",
        updatedAt: pastDate(1000),
      })
  );

  // Terminal state locked for Staff once RETURNED
  await assertFails(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("borrow_records")
      .doc("borrow_1")
      .update({
        status: "BORROWED",
        updatedAt: pastDate(500),
      })
  );

  // Audit logs are strictly append-only (no update/delete even by admin)
  await assertSucceeds(
    staffDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("audit_logs")
      .doc("audit_1")
      .set({
        barangayId: BRGY_ID,
        ownerId: ADMIN_UID,
        memberUids: [ADMIN_UID, STAFF_UID],
        actorUid: STAFF_UID,
        actorName: "Secretary Staff",
        action: "BORROW_RETURNED",
        entityType: "BORROW_RECORD",
        itemAffected: "Generator",
        previousInfo: "BORROWED",
        updatedInfo: "RETURNED",
        createdAt: pastDate(1000),
      })
  );

  await assertFails(
    adminDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("audit_logs")
      .doc("audit_1")
      .update({ action: "TAMPERED" })
  );
  await assertFails(
    adminDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("audit_logs")
      .doc("audit_1")
      .delete()
  );
});

test("Email spoofing test: unverified bootstrap email cannot bypass staff restrictions", async () => {
  await seedWorkspaceAndStaff();
  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "jazsy608@gmail.com",
      email_verified: false,
    })
    .firestore();
  await assertFails(
    spoofedDb
      .collection("barangays")
      .doc(BRGY_ID)
      .collection("members")
      .doc(STAFF_UID)
      .update({
        role: "ADMIN",
        updatedAt: pastDate(1000),
      })
  );
});

test("Fresh user onboarding: get non-existent default workspace, initialize workspace/member/categories/profile, and lookup new member", async () => {
  const newUid = "VT2nim9IjebRxZdVCQI6EtVFLpK2";
  const defaultBrgyId = `brgy_${newUid}`;
  const db = testEnv
    .authenticatedContext(newUid, {
      email: "officer@barangay.ph",
      email_verified: true,
    })
    .firestore();
  const ts = pastDate(3000);

  // 1. Pre-flight gets on non-existent docs must succeed without crashing on resource.data
  await assertSucceeds(db.collection("users").doc(newUid).get());
  await assertSucceeds(db.collection("barangays").doc(defaultBrgyId).get());
  await assertSucceeds(
    db.collection("barangays").doc(defaultBrgyId).collection("members").doc(newUid).get()
  );

  // 2. Create workspace first, then owner ADMIN member, then starter category + user profile
  await assertSucceeds(
    db.collection("barangays").doc(defaultBrgyId).set({
      ownerId: newUid,
      name: "Barangay Hall Inventory",
      municipality: "City / Municipality",
      lowStockThresholdDefault: 5,
      memberUids: [newUid],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    db.collection("barangays").doc(defaultBrgyId).collection("members").doc(newUid).set({
      barangayId: defaultBrgyId,
      memberUid: newUid,
      ownerId: newUid,
      memberUids: [newUid],
      displayName: "Barangay Officer",
      email: "officer@barangay.ph",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const batch = db.batch();
  batch.set(
    db.collection("barangays").doc(defaultBrgyId).collection("categories").doc("cat_office"),
    {
      barangayId: defaultBrgyId,
      ownerId: newUid,
      memberUids: [newUid],
      name: "Office Equipment",
      description: "Printers and filing tools",
      iconKey: "cat_office",
      createdAt: ts,
      updatedAt: ts,
    }
  );
  batch.set(db.collection("users").doc(newUid), {
    userId: newUid,
    email: "officer@barangay.ph",
    displayName: "Barangay Officer",
    activeBarangayId: defaultBrgyId,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // 3. Admin checking non-existent staff member before invite must succeed (outsider still denied)
  await assertSucceeds(
    db.collection("barangays").doc(defaultBrgyId).collection("members").doc(STAFF_UID).get()
  );
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  await assertFails(
    outsiderDb.collection("barangays").doc(defaultBrgyId).collection("members").doc(STAFF_UID).get()
  );
});

test("Atomic counter, permanent Item ID registry, and preserved Item IDs on edit", async () => {
  await seedWorkspaceAndStaff();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ts = pastDate(5000);

  const brgyRef = staffDb.collection("barangays").doc(BRGY_ID);
  const counterRef = brgyRef.collection("counters").doc("inventory_seq");

  // 1. Staff initializes sequential counter
  await assertSucceeds(
    counterRef.set({
      barangayId: BRGY_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      nextNumber: 2,
      updatedAt: ts,
    })
  );

  // Cannot decrement or delete counter
  await assertFails(
    counterRef.update({
      nextNumber: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(adminDb.collection("barangays").doc(BRGY_ID).collection("counters").doc("inventory_seq").delete());

  // 2. Reserve unique Item ID BRGY-2026-DRRM-000001 and create item
  const itemCode = "BRGY-2026-DRRM-000001";
  const regRef = brgyRef.collection("item_id_registry").doc(itemCode);
  await assertSucceeds(
    regRef.set({
      barangayId: BRGY_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      itemCode,
      qrCodeValue: itemCode,
      itemDocId: "item_gen_1",
      createdByUid: STAFF_UID,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    brgyRef.collection("items").doc("item_gen_1").set({
      barangayId: BRGY_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      itemCode,
      qrCode: itemCode,
      name: "Emergency Megaphone",
      categoryId: "cat_disaster",
      categoryName: "Disaster Response Equipment",
      quantity: 2,
      availableQuantity: 2,
      minStockLevel: 1,
      unit: "pcs",
      dateRegistered: "2026-12-07",
      acquisitionCost: 3500,
      condition: "GOOD",
      status: "AVAILABLE",
      createdByUid: STAFF_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Even Admin cannot change itemCode or qrCode when editing an existing item
  await assertFails(
    adminDb.collection("barangays").doc(BRGY_ID).collection("items").doc("item_gen_1").update({
      itemCode: "BRGY-2026-DRRM-999999",
      updatedAt: pastDate(500),
    })
  );

  // Even after Admin deletes the item, its item_id_registry entry cannot be deleted or reused
  await assertSucceeds(
    adminDb.collection("barangays").doc(BRGY_ID).collection("items").doc("item_gen_1").delete()
  );
  await assertFails(
    adminDb.collection("barangays").doc(BRGY_ID).collection("item_id_registry").doc(itemCode).delete()
  );
  await assertFails(
    regRef.set({
      barangayId: BRGY_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, STAFF_UID],
      itemCode,
      qrCodeValue: itemCode,
      itemDocId: "item_gen_2",
      createdByUid: STAFF_UID,
      createdAt: pastDate(500),
    })
  );
});


