const fs = require("node:fs");
const test = require("node:test");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

let testEnv;

const USER_A = "store_owner_a";
const USER_B = "store_owner_b";

function validProduct(nowDate) {
  return {
    name: "دفتر 100 ورقة",
    category: "STATIONERY",
    wholesalePrice: 400,
    retailPrice: 600,
    stockQuantity: 25,
    barcode: "629100001",
    imagePath: "",
    createdAt: nowDate,
    updatedAt: nowDate,
  };
}

function validSale(nowDate) {
  return {
    productId: 1001,
    productName: "دفتر 100 ورقة",
    quantitySold: 2,
    unitWholesalePrice: 400,
    unitRetailPrice: 600,
    totalAmount: 1200,
    totalProfit: 400,
    cashierName: "كاشير 1",
    soldAt: Date.now(),
    createdAt: nowDate,
  };
}

function validInvoice(nowDate) {
  return {
    invoiceNumber: "INV-261216-001",
    customerName: "أحمد علي",
    paymentMethod: "CASH",
    subtotal: 1200,
    discount: 0,
    totalAmount: 1200,
    totalProfit: 400,
    itemCount: 2,
    cashierName: "كاشير 1",
    notes: "",
    items: [
      {
        productId: 1001,
        productName: "دفتر 100 ورقة",
        quantity: 2,
        unitWholesalePrice: 400,
        unitRetailPrice: 600,
        lineTotal: 1200,
        lineProfit: 400,
      },
    ],
    createdAtMillis: Date.now(),
    createdAt: nowDate,
  };
}

function validDebt(nowDate) {
  return {
    customerName: "محمد سعيد",
    amount: 5000,
    dueDateMillis: Date.now() + 86400000,
    notes: "شراء آجل",
    isPaid: false,
    paidAmount: 0,
    lastPaymentMethod: "",
    lastPaidAt: 0,
    createdAtMillis: Date.now(),
    createdAt: nowDate,
    updatedAt: nowDate,
  };
}

function validDebtPayment(nowDate) {
  return {
    debtId: 2001,
    customerName: "محمد سعيد",
    amountPaid: 2000,
    paymentMethod: "CASH",
    referenceNumber: "",
    notes: "دفعة أولى",
    paidAt: Date.now(),
    createdAt: nowDate,
  };
}

function validSupplier(nowDate) {
  return {
    name: "مؤسسة الأمل للجملة",
    phone: "777123456",
    category: "أدوات مكتبية",
    notes: "",
    createdAtMillis: Date.now(),
    createdAt: nowDate,
    updatedAt: nowDate,
  };
}

function validSupplierDebt(nowDate) {
  return {
    supplierId: 3001,
    supplierName: "مؤسسة الأمل للجملة",
    description: "بضاعة دفاتر",
    totalAmount: 150000,
    paidAmount: 0,
    dueDateMillis: Date.now() + 86400000 * 7,
    isSettled: false,
    lastPaymentMethod: "",
    lastPaidAt: 0,
    notes: "",
    createdAtMillis: Date.now(),
    createdAt: nowDate,
    updatedAt: nowDate,
  };
}

function validSupplierPayment(nowDate) {
  return {
    supplierId: 3001,
    supplierDebtId: 4001,
    supplierName: "مؤسسة الأمل للجملة",
    amountPaid: 50000,
    paymentMethod: "TRANSFER",
    referenceNumber: "REF-99",
    notes: "",
    paidAt: Date.now(),
    createdAt: nowDate,
  };
}

function validPinsConfig(nowDate) {
  return {
    managerPin: "1111",
    cashierPin: "2222",
    inventoryPin: "3333",
    createdAt: nowDate,
    updatedAt: nowDate,
  };
}

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "demo-no-project",
    firestore: {
      host: "127.0.0.1",
      port: 8085,
      rules: fs.readFileSync("firestore.rules", "utf8"),
    },
  });
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test.after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

test("denies unauthenticated read and write across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection(`users/${USER_A}/products`).get());
  await assertFails(unauthDb.doc(`users/${USER_A}/products/1001`).set(validProduct(now)));
  await assertFails(unauthDb.doc(`users/${USER_A}/store_config/pins`).get());
  await assertFails(unauthDb.doc(`users/${USER_A}/debts/2001`).set(validDebt(now)));
});

test("denies cross-user read and write (zero-trust isolation)", async () => {
  const dbA = testEnv.authenticatedContext(USER_A).firestore();
  const dbB = testEnv.authenticatedContext(USER_B).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(dbA.doc(`users/${USER_A}/products/1001`).set(validProduct(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/store_config/pins`).set(validPinsConfig(now)));

  await assertFails(dbB.doc(`users/${USER_A}/products/1001`).get());
  await assertFails(dbB.collection(`users/${USER_A}/products`).get());
  await assertFails(dbB.doc(`users/${USER_A}/products/1001`).update({ stockQuantity: 99, updatedAt: now }));
  await assertFails(dbB.doc(`users/${USER_A}/products/1001`).delete());
  await assertFails(dbB.doc(`users/${USER_A}/store_config/pins`).get());
});

test("allows full CRUD and queries for owner across all store collections", async () => {
  const dbA = testEnv.authenticatedContext(USER_A).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(dbA.doc(`users/${USER_A}/products/1001`).set(validProduct(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/sales/5001`).set(validSale(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/invoices/6001`).set(validInvoice(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/debts/2001`).set(validDebt(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/debt_payments/2101`).set(validDebtPayment(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/suppliers/3001`).set(validSupplier(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/supplier_debts/4001`).set(validSupplierDebt(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/supplier_payments/4101`).set(validSupplierPayment(now)));
  await assertSucceeds(dbA.doc(`users/${USER_A}/store_config/pins`).set(validPinsConfig(now)));

  // Mirror Kotlin list queries
  await assertSucceeds(dbA.collection(`users/${USER_A}/products`).orderBy("name").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/sales`).orderBy("soldAt", "desc").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/invoices`).orderBy("createdAtMillis", "desc").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/debts`).orderBy("dueDateMillis").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/debt_payments`).orderBy("paidAt", "desc").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/suppliers`).orderBy("name").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/supplier_debts`).orderBy("dueDateMillis").get());
  await assertSucceeds(dbA.collection(`users/${USER_A}/supplier_payments`).orderBy("paidAt", "desc").get());

  // Valid updates preserving createdAt
  const later = new Date(Date.now() - 1000);
  await assertSucceeds(
    dbA.doc(`users/${USER_A}/products/1001`).update({
      stockQuantity: 20,
      updatedAt: later,
    })
  );
  await assertSucceeds(
    dbA.doc(`users/${USER_A}/debts/2001`).update({
      paidAmount: 2000,
      lastPaymentMethod: "CASH",
      lastPaidAt: Date.now(),
      updatedAt: later,
    })
  );
  await assertSucceeds(
    dbA.doc(`users/${USER_A}/store_config/pins`).update({
      managerPin: "9999",
      cashierPin: "8888",
      inventoryPin: "7777",
      updatedAt: later,
    })
  );

  // Valid deletes
  await assertSucceeds(dbA.doc(`users/${USER_A}/products/1001`).delete());
  await assertSucceeds(dbA.doc(`users/${USER_A}/invoices/6001`).delete());
  await assertSucceeds(dbA.doc(`users/${USER_A}/debt_payments/2101`).delete());
});

test("rejects invalid schemas, ghost fields, immutable createdAt changes, and duplicate PINs", async () => {
  const dbA = testEnv.authenticatedContext(USER_A).firestore();
  const now = new Date(Date.now() - 2000);

  // Ghost field rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1002`).set({
      ...validProduct(now),
      extraHackField: "nope",
    })
  );

  // Negative stock rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1003`).set({
      ...validProduct(now),
      stockQuantity: -5,
    })
  );

  // Oversized name rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1004`).set({
      ...validProduct(now),
      name: "أ".repeat(151),
    })
  );

  // Future timestamp rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1005`).set(validProduct(new Date(Date.now() + 600000)))
  );

  // Immutable createdAt mutation rejected
  await assertSucceeds(dbA.doc(`users/${USER_A}/products/1006`).set(validProduct(now)));
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1006`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Duplicate PINs rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/store_config/pins`).set({
      ...validPinsConfig(now),
      managerPin: "1111",
      cashierPin: "1111",
    })
  );

  // Non-numeric PIN rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/store_config/pins`).set({
      ...validPinsConfig(now),
      managerPin: "abcd",
    })
  );

  // Wrong config document ID rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/store_config/other`).set(validPinsConfig(now))
  );

  // Valid product with packSize and packPrice allowed, and legacy product update adding pack fields allowed
  await assertSucceeds(
    dbA.doc(`users/${USER_A}/products/1007`).set({
      ...validProduct(now),
      packSize: 12,
      packPrice: 6500,
    })
  );
  await assertSucceeds(
    dbA.doc(`users/${USER_A}/products/1006`).update({
      packSize: 10,
      packPrice: 5500,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid packSize (0) and negative packPrice rejected
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1008`).set({
      ...validProduct(now),
      packSize: 0,
      packPrice: 5000,
    })
  );
  await assertFails(
    dbA.doc(`users/${USER_A}/products/1009`).set({
      ...validProduct(now),
      packSize: 12,
      packPrice: -10,
    })
  );
});
