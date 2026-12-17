const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const MANAGER_UID = "manager_zain_001";
const MANAGER_EMAIL = "zainmuteea@gmail.com";
const CASHIER_UID = "cashier_ali_002";
const CASHIER_EMAIL = "cashier.ali@gmail.com";
const OUTSIDER_UID = "outsider_bob_003";
const OUTSIDER_EMAIL = "outsider@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function managerDb() {
  return testEnv
    .authenticatedContext(MANAGER_UID, { email: MANAGER_EMAIL })
    .firestore();
}

function cashierDb() {
  return testEnv
    .authenticatedContext(CASHIER_UID, { email: CASHIER_EMAIL })
    .firestore();
}

function outsiderDb() {
  return testEnv
    .authenticatedContext(OUTSIDER_UID, { email: OUTSIDER_EMAIL })
    .firestore();
}

async function bootstrapShopAndCashier() {
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(5000);

  // 1. Manager creates shop + manager member doc + user_shops link in a batch
  const bootBatch = mDb.batch();
  bootBatch.set(mDb.collection("shops").doc(MANAGER_UID), {
    name: "متجر المصنعة",
    ownerUid: MANAGER_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  bootBatch.set(
    mDb.collection("shops").doc(MANAGER_UID).collection("members").doc(MANAGER_UID),
    {
      uid: MANAGER_UID,
      email: MANAGER_EMAIL,
      displayName: "المدير",
      role: "manager",
      active: true,
      addedByUid: MANAGER_UID,
      createdAt: ts,
      updatedAt: ts,
    }
  );
  bootBatch.set(mDb.collection("user_shops").doc(MANAGER_UID), {
    shopId: MANAGER_UID,
    role: "manager",
    email: MANAGER_EMAIL,
    displayName: "المدير",
    createdAt: ts,
  });
  await assertSucceeds(bootBatch.commit());

  // 2. Manager invites cashier by email
  const inviteBatch = mDb.batch();
  const invitePayload = {
    shopId: MANAGER_UID,
    shopName: "متجر المصنعة",
    email: CASHIER_EMAIL,
    employeeName: "علي كاشير",
    role: "cashier",
    status: "pending",
    invitedByUid: MANAGER_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  inviteBatch.set(mDb.collection("member_invites").doc(CASHIER_EMAIL), invitePayload);
  inviteBatch.set(
    mDb.collection("shops").doc(MANAGER_UID).collection("invites").doc(CASHIER_EMAIL),
    invitePayload
  );
  await assertSucceeds(inviteBatch.commit());

  // 3. Cashier claims invite atomically
  const claimTs = pastDate(2000);
  const claimBatch = cDb.batch();
  claimBatch.set(
    cDb.collection("shops").doc(MANAGER_UID).collection("members").doc(CASHIER_UID),
    {
      uid: CASHIER_UID,
      email: CASHIER_EMAIL,
      displayName: "علي كاشير",
      role: "cashier",
      active: true,
      addedByUid: MANAGER_UID,
      createdAt: claimTs,
      updatedAt: claimTs,
    }
  );
  claimBatch.set(cDb.collection("user_shops").doc(CASHIER_UID), {
    shopId: MANAGER_UID,
    role: "cashier",
    email: CASHIER_EMAIL,
    displayName: "علي كاشير",
    createdAt: claimTs,
  });
  claimBatch.update(cDb.collection("member_invites").doc(CASHIER_EMAIL), {
    status: "accepted",
    updatedAt: claimTs,
  });
  claimBatch.update(
    cDb.collection("shops").doc(MANAGER_UID).collection("invites").doc(CASHIER_EMAIL),
    {
      status: "accepted",
      updatedAt: claimTs,
    }
  );
  await assertSucceeds(claimBatch.commit());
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

test("Unauthenticated users are denied everywhere", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("shops").doc(MANAGER_UID).get());
  await assertFails(unauth.collection("shops").doc(MANAGER_UID).collection("products").get());
  await assertFails(unauth.collection("user_shops").doc(MANAGER_UID).get());
  await assertFails(unauth.collection("member_invites").doc(CASHIER_EMAIL).get());
});

test("Manager bootstraps shop, adds product + cost, invites cashier, and cashier claims invite", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(1000);

  // Manager writes cashier-safe product + separate manager-only cost
  const prodBatch = mDb.batch();
  prodBatch.set(mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("101"), {
    name: "قلم حبر أزرق",
    category: "STATIONERY",
    retailPrice: 150,
    stockQuantity: 20,
    barcode: "6291001",
    imagePath: "",
    packSize: 12,
    packPrice: 1600,
    createdAt: ts,
    updatedAt: ts,
  });
  prodBatch.set(mDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("101"), {
    wholesalePrice: 90,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(prodBatch.commit());

  // Cashier reads shared products cleanly
  await assertSucceeds(cDb.collection("shops").doc(MANAGER_UID).collection("products").get());
  await assertSucceeds(cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("101").get());

  // Manager reads product_costs cleanly
  await assertSucceeds(mDb.collection("shops").doc(MANAGER_UID).collection("product_costs").get());
});

test("Cashier is STRICTLY DENIED reading wholesale costs, sales/profits, and suppliers", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(1500);

  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("101").set({
      wholesalePrice: 90,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("501").set({
      productId: 101,
      productName: "قلم",
      quantitySold: 2,
      unitWholesalePrice: 90,
      unitRetailPrice: 150,
      totalAmount: 300,
      totalProfit: 120,
      cashierName: "المدير",
      cashierUid: MANAGER_UID,
      soldAt: Date.now(),
      createdAt: ts,
    })
  );
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("suppliers").doc("801").set({
      name: "مورد القرطاسية",
      phone: "777000111",
      category: "قرطاسية",
      notes: "",
      createdAtMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier MUST FAIL reading product_costs
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("101").get());

  // Cashier MUST FAIL reading or deleting sales (profits)
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("sales").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("501").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("501").delete());

  // Cashier MUST FAIL reading/writing suppliers
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("suppliers").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("suppliers").doc("801").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("supplier_debts").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("supplier_payments").get());
});

test("Cashier CAN sell (decrease stock + create sale & invoice + manage customer debts) but CANNOT edit prices, add stock, or delete", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(2000);

  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("201").set({
      name: "دفتر 100 ورقة",
      category: "STATIONERY",
      retailPrice: 300,
      stockQuantity: 10,
      barcode: "",
      imagePath: "",
      packSize: 10,
      packPrice: 2800,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier completes a sale atomically: decreases stockQuantity, creates profit-free invoice, creates sale doc
  const saleTs = pastDate(500);
  const saleBatch = cDb.batch();
  saleBatch.update(cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("201"), {
    stockQuantity: 8,
    updatedAt: saleTs,
  });
  saleBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("invoices").doc("9001"), {
    invoiceNumber: "INV-261217-001",
    customerName: "",
    paymentMethod: "CASH",
    subtotal: 600,
    discount: 0,
    totalAmount: 600,
    itemCount: 2,
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    notes: "",
    items: [
      {
        productId: 201,
        productName: "دفتر 100 ورقة",
        quantity: 2,
        unitRetailPrice: 300,
        lineTotal: 600,
      },
    ],
    createdAtMillis: Date.now(),
    createdAt: saleTs,
  });
  saleBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("9002"), {
    productId: 201,
    productName: "دفتر 100 ورقة",
    quantitySold: 2,
    unitWholesalePrice: 0,
    unitRetailPrice: 300,
    totalAmount: 600,
    totalProfit: 0,
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    soldAt: Date.now(),
    createdAt: saleTs,
  });
  await assertSucceeds(saleBatch.commit());

  // Cashier CANNOT edit product retailPrice or name
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("201").update({
      retailPrice: 50,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("201").update({
      name: "تلاعب",
      updatedAt: pastDate(200),
    })
  );

  // Cashier CANNOT increase stockQuantity
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("201").update({
      stockQuantity: 50,
      updatedAt: pastDate(200),
    })
  );

  // Cashier CANNOT create or delete products
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("201").delete()
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("202").set({
      name: "منتج كاشير",
      category: "STATIONERY",
      retailPrice: 100,
      stockQuantity: 5,
      barcode: "",
      imagePath: "",
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );

  // Cashier CANNOT delete invoices
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("invoices").doc("9001").delete()
  );

  // Cashier CAN create debt & record debt payment, but CANNOT delete debt or lower debt amount
  const debtTs = pastDate(400);
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("debts").doc("301").set({
      customerName: "أحمد",
      amount: 1000,
      dueDateMillis: Date.now() + 86400000,
      notes: "بيع آجل",
      isPaid: false,
      paidAmount: 0,
      lastPaymentMethod: "",
      lastPaidAt: 0,
      createdAtMillis: Date.now(),
      createdAt: debtTs,
      updatedAt: debtTs,
    })
  );
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("debt_payments").doc("401").set({
      debtId: 301,
      customerName: "أحمد",
      amountPaid: 400,
      paymentMethod: "CASH",
      referenceNumber: "",
      notes: "دفعة أولى",
      paidAt: Date.now(),
      createdAt: pastDate(200),
    })
  );
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("debts").doc("301").update({
      paidAmount: 400,
      isPaid: false,
      lastPaymentMethod: "CASH",
      lastPaidAt: Date.now(),
      updatedAt: pastDate(100),
    })
  );

  // Cashier CANNOT lower original debt amount or delete debt / payment
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("debts").doc("301").update({
      amount: 100,
      updatedAt: pastDate(50),
    })
  );
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("debts").doc("301").delete());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("debt_payments").doc("401").delete());
});

test("Cashier CANNOT escalate own role to manager or invite others; revoked cashier loses access immediately", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(300);

  // Cashier tries to update own member role -> manager
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("members").doc(CASHIER_UID).update({
      role: "manager",
      updatedAt: ts,
    })
  );

  // Cashier tries to update user_shops role -> manager
  await assertFails(
    cDb.collection("user_shops").doc(CASHIER_UID).update({
      role: "manager",
    })
  );

  // Cashier tries to invite another user
  await assertFails(
    cDb.collection("member_invites").doc(OUTSIDER_EMAIL).set({
      shopId: MANAGER_UID,
      shopName: "متجر المصنعة",
      email: OUTSIDER_EMAIL,
      employeeName: "شخص",
      role: "cashier",
      status: "pending",
      invitedByUid: CASHIER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Manager revokes cashier -> cashier loses access immediately
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("members").doc(CASHIER_UID).delete()
  );
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("products").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("debts").get());
});

test("Cross-shop isolation & shadow-field / future-timestamp guards", async () => {
  await bootstrapShopAndCashier();
  const oDb = outsiderDb();
  const mDb = managerDb();
  const ts = pastDate(1000);

  // Uninvited outsider cannot join shop or read any data
  await assertFails(oDb.collection("shops").doc(MANAGER_UID).get());
  await assertFails(oDb.collection("shops").doc(MANAGER_UID).collection("products").get());
  await assertFails(
    oDb.collection("shops").doc(MANAGER_UID).collection("members").doc(OUTSIDER_UID).set({
      uid: OUTSIDER_UID,
      email: OUTSIDER_EMAIL,
      displayName: "متسلل",
      role: "cashier",
      active: true,
      addedByUid: OUTSIDER_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    oDb.collection("user_shops").doc(OUTSIDER_UID).set({
      shopId: MANAGER_UID,
      role: "cashier",
      email: OUTSIDER_EMAIL,
      displayName: "متسلل",
      createdAt: ts,
    })
  );

  // Shadow field injection rejected on products (e.g., wholesalePrice or ghost field)
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("999").set({
      name: "قلم",
      category: "STATIONERY",
      wholesalePrice: 50,
      retailPrice: 100,
      stockQuantity: 5,
      barcode: "",
      imagePath: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Future timestamp rejected
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("998").set({
      name: "قلم",
      category: "STATIONERY",
      retailPrice: 100,
      stockQuantity: 5,
      barcode: "",
      imagePath: "",
      createdAt: futureDate(),
      updatedAt: futureDate(),
    })
  );
});

test("Legacy users/{uid} collections remain read-only for owner migration and non-deletable", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(MANAGER_UID)
      .collection("products")
      .doc("legacy_1")
      .set({
        name: "قلم قديم",
        category: "STATIONERY",
        wholesalePrice: 50,
        retailPrice: 100,
        stockQuantity: 15,
      });
  });

  const mDb = managerDb();
  const cDb = cashierDb();

  // Owner can read legacy data for migration
  await assertSucceeds(mDb.collection("users").doc(MANAGER_UID).collection("products").get());
  // Owner cannot delete legacy data (non-destructive migration guarantee)
  await assertFails(
    mDb.collection("users").doc(MANAGER_UID).collection("products").doc("legacy_1").delete()
  );
  // Cashier cannot read manager's legacy collection (contains wholesalePrice)
  await assertFails(cDb.collection("users").doc(MANAGER_UID).collection("products").get());
});

test("5-Step E2E: Manager and Cashier share exact shopId, add product, sell 1 unit, and persist across cold reconnect", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();

  // Prove exact shopId parity from live user_shops session docs
  const managerLink = await assertSucceeds(mDb.collection("user_shops").doc(MANAGER_UID).get());
  const cashierLink = await assertSucceeds(cDb.collection("user_shops").doc(CASHIER_UID).get());
  const managerShopId = managerLink.data().shopId;
  const cashierShopId = cashierLink.data().shopId;
  assert.equal(managerShopId, MANAGER_UID);
  assert.equal(cashierShopId, MANAGER_UID);
  assert.equal(managerShopId, cashierShopId, "Manager and Cashier MUST resolve identical shopId");

  const productName = "منتج اختبار 2026-12-17";
  const prodDocId = "20261217001";
  const ts = pastDate(2000);

  // Step 1: Manager adds new test product (stock = 10, retail = 150, cost = 100)
  const addBatch = mDb.batch();
  addBatch.set(mDb.collection("shops").doc(managerShopId).collection("products").doc(prodDocId), {
    name: productName,
    category: "STATIONERY",
    retailPrice: 150,
    stockQuantity: 10,
    barcode: "20261217",
    imagePath: "",
    packSize: 1,
    packPrice: 0,
    createdAt: ts,
    updatedAt: ts,
  });
  addBatch.set(mDb.collection("shops").doc(managerShopId).collection("product_costs").doc(prodDocId), {
    wholesalePrice: 100,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(addBatch.commit());

  // Step 2: Cashier reads unified shops/{shopId}/products -> sees product immediately with stock = 10 & NO wholesalePrice
  const cashierBeforeSnap = await assertSucceeds(
    cDb.collection("shops").doc(cashierShopId).collection("products").get()
  );
  const cashierFoundBefore = cashierBeforeSnap.docs.find((d) => d.id === prodDocId);
  assert.ok(cashierFoundBefore, "Cashier MUST see Manager's newly added product");
  assert.equal(cashierFoundBefore.data().name, productName);
  assert.equal(cashierFoundBefore.data().stockQuantity, 10);
  assert.equal(cashierFoundBefore.data().wholesalePrice, undefined);

  // Step 3: Cashier sells 1 unit
  const saleTs = pastDate(500);
  const sellBatch = cDb.batch();
  sellBatch.update(
    cDb.collection("shops").doc(cashierShopId).collection("products").doc(prodDocId),
    {
      stockQuantity: 9,
      updatedAt: saleTs,
    }
  );
  sellBatch.set(
    cDb.collection("shops").doc(cashierShopId).collection("invoices").doc("inv20261217"),
    {
      invoiceNumber: "INV-261217-010",
      customerName: "",
      paymentMethod: "CASH",
      subtotal: 150,
      discount: 0,
      totalAmount: 150,
      itemCount: 1,
      cashierName: "علي كاشير",
      cashierUid: CASHIER_UID,
      notes: "",
      items: [
        {
          productId: 20261217001,
          productName: productName,
          quantity: 1,
          unitRetailPrice: 150,
          lineTotal: 150,
        },
      ],
      createdAtMillis: Date.now(),
      createdAt: saleTs,
    }
  );
  sellBatch.set(
    cDb.collection("shops").doc(cashierShopId).collection("sales").doc("sale20261217"),
    {
      productId: 20261217001,
      productName: productName,
      quantitySold: 1,
      unitWholesalePrice: 0,
      unitRetailPrice: 150,
      totalAmount: 150,
      totalProfit: 0,
      cashierName: "علي كاشير",
      cashierUid: CASHIER_UID,
      soldAt: Date.now(),
      createdAt: saleTs,
    }
  );
  await assertSucceeds(sellBatch.commit());

  // Step 4: Return to Manager -> stock is 9 and sale appears
  const managerAfterSnap = await assertSucceeds(
    mDb.collection("shops").doc(managerShopId).collection("products").doc(prodDocId).get()
  );
  assert.equal(managerAfterSnap.data().stockQuantity, 9);
  const managerSalesSnap = await assertSucceeds(
    mDb.collection("shops").doc(managerShopId).collection("sales").get()
  );
  assert.equal(managerSalesSnap.docs.length, 1);
  assert.equal(managerSalesSnap.docs[0].data().productName, productName);
  assert.equal(managerSalesSnap.docs[0].data().quantitySold, 1);

  // Step 5: Cold reconnect (fresh authenticated Firestore contexts for BOTH Manager and Cashier)
  const freshManagerDb = managerDb();
  const freshCashierDb = cashierDb();
  const coldManagerProd = await assertSucceeds(
    freshManagerDb.collection("shops").doc(managerShopId).collection("products").doc(prodDocId).get()
  );
  const coldCashierProd = await assertSucceeds(
    freshCashierDb.collection("shops").doc(cashierShopId).collection("products").doc(prodDocId).get()
  );
  assert.equal(coldManagerProd.data().name, productName);
  assert.equal(coldManagerProd.data().stockQuantity, 9);
  assert.equal(coldCashierProd.data().name, productName);
  assert.equal(coldCashierProd.data().stockQuantity, 9);

  console.log(
    `[E2E VERIFIED] managerShopId=${managerShopId} | cashierShopId=${cashierShopId} | product="${productName}" | stockBefore=10 -> afterSale=9 | coldReload=OK`
  );
});

test("Employee trapped in empty self-shop can delete own user_shops link and claim Manager invite to match exact shopId", async () => {
  const assert = require("node:assert/strict");
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(4000);

  // Manager creates real shop
  const mBoot = mDb.batch();
  mBoot.set(mDb.collection("shops").doc(MANAGER_UID), {
    name: "متجر المصنعة",
    ownerUid: MANAGER_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  mBoot.set(mDb.collection("shops").doc(MANAGER_UID).collection("members").doc(MANAGER_UID), {
    uid: MANAGER_UID,
    email: MANAGER_EMAIL,
    displayName: "المدير",
    role: "manager",
    active: true,
    addedByUid: MANAGER_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  mBoot.set(mDb.collection("user_shops").doc(MANAGER_UID), {
    shopId: MANAGER_UID,
    role: "manager",
    email: MANAGER_EMAIL,
    displayName: "المدير",
    createdAt: ts,
  });
  await assertSucceeds(mBoot.commit());

  // Employee previously accidentally created empty self-shop (shopId = CASHIER_UID)
  const accidentalBoot = cDb.batch();
  accidentalBoot.set(cDb.collection("shops").doc(CASHIER_UID), {
    name: "متجر بالخطأ",
    ownerUid: CASHIER_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  accidentalBoot.set(cDb.collection("shops").doc(CASHIER_UID).collection("members").doc(CASHIER_UID), {
    uid: CASHIER_UID,
    email: CASHIER_EMAIL,
    displayName: "علي",
    role: "manager",
    active: true,
    addedByUid: CASHIER_UID,
    createdAt: ts,
    updatedAt: ts,
  });
  accidentalBoot.set(cDb.collection("user_shops").doc(CASHIER_UID), {
    shopId: CASHIER_UID,
    role: "manager",
    email: CASHIER_EMAIL,
    displayName: "علي",
    createdAt: ts,
  });
  await assertSucceeds(accidentalBoot.commit());

  // Manager invites employee
  const invitePayload = {
    shopId: MANAGER_UID,
    shopName: "متجر المصنعة",
    email: CASHIER_EMAIL,
    employeeName: "علي كاشير",
    role: "cashier",
    status: "pending",
    invitedByUid: MANAGER_UID,
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };
  const invBatch = mDb.batch();
  invBatch.set(mDb.collection("member_invites").doc(CASHIER_EMAIL), invitePayload);
  invBatch.set(mDb.collection("shops").doc(MANAGER_UID).collection("invites").doc(CASHIER_EMAIL), invitePayload);
  await assertSucceeds(invBatch.commit());

  // Employee auto-relink: verify own shop is empty, delete stale user_shops/{CASHIER_UID}, claim Manager's invite
  const ownProducts = await assertSucceeds(
    cDb.collection("shops").doc(CASHIER_UID).collection("products").limit(1).get()
  );
  assert.equal(ownProducts.empty, true);
  await assertSucceeds(cDb.collection("user_shops").doc(CASHIER_UID).delete());

  const claimTs = pastDate(500);
  const claimBatch = cDb.batch();
  claimBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("members").doc(CASHIER_UID), {
    uid: CASHIER_UID,
    email: CASHIER_EMAIL,
    displayName: "علي كاشير",
    role: "cashier",
    active: true,
    addedByUid: MANAGER_UID,
    createdAt: claimTs,
    updatedAt: claimTs,
  });
  claimBatch.set(cDb.collection("user_shops").doc(CASHIER_UID), {
    shopId: MANAGER_UID,
    role: "cashier",
    email: CASHIER_EMAIL,
    displayName: "علي كاشير",
    createdAt: claimTs,
  });
  claimBatch.update(cDb.collection("member_invites").doc(CASHIER_EMAIL), {
    status: "accepted",
    updatedAt: claimTs,
  });
  claimBatch.update(cDb.collection("shops").doc(MANAGER_UID).collection("invites").doc(CASHIER_EMAIL), {
    status: "accepted",
    updatedAt: claimTs,
  });
  await assertSucceeds(claimBatch.commit());

  const relinked = await assertSucceeds(cDb.collection("user_shops").doc(CASHIER_UID).get());
  assert.equal(relinked.data().shopId, MANAGER_UID);
  assert.equal(relinked.data().role, "cashier");
});

