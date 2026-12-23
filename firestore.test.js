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
const CASHIER2_UID = "cashier_saeed_004";
const CASHIER2_EMAIL = "cashier.saeed@gmail.com";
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

function cashier2Db() {
  return testEnv
    .authenticatedContext(CASHIER2_UID, { email: CASHIER2_EMAIL })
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

test("Cashier reads shop sales for unified today profit, cannot delete sales, and is denied suppliers", async () => {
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

  // Cashier CAN read product_costs (wholesalePrice visible to both Manager and Cashier)
  await assertSucceeds(cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").get());
  await assertSucceeds(cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("101").get());

  // Cashier CAN read shop sales (for unified shop-wide "ربح اليوم"), MUST FAIL deleting/updating sales
  await assertSucceeds(cDb.collection("shops").doc(MANAGER_UID).collection("sales").get());
  await assertSucceeds(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("501").get());
  await assertFails(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("501").delete());
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("501").update({ totalProfit: 999 })
  );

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
    lastSaleId: "9002",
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

  // Shadow field injection (unknown field) and negative wholesalePrice rejected on products
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("999").set({
      name: "قلم",
      category: "STATIONERY",
      purchaseCost: 50,
      retailPrice: 100,
      stockQuantity: 5,
      barcode: "",
      imagePath: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("997").set({
      name: "قلم بسعر سالب",
      category: "STATIONERY",
      wholesalePrice: -10,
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
      lastSaleId: "sale20261217",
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

async function addSecondCashier() {
  const mDb = managerDb();
  const c2Db = cashier2Db();
  const ts = pastDate(3000);
  const invPayload = {
    shopId: MANAGER_UID,
    shopName: "متجر المصنعة",
    email: CASHIER2_EMAIL,
    employeeName: "سعيد كاشير2",
    role: "cashier",
    status: "pending",
    invitedByUid: MANAGER_UID,
    createdAt: ts,
    updatedAt: ts,
  };
  const invBatch = mDb.batch();
  invBatch.set(mDb.collection("member_invites").doc(CASHIER2_EMAIL), invPayload);
  invBatch.set(mDb.collection("shops").doc(MANAGER_UID).collection("invites").doc(CASHIER2_EMAIL), invPayload);
  await assertSucceeds(invBatch.commit());

  const claimTs = pastDate(1500);
  const claimBatch = c2Db.batch();
  claimBatch.set(c2Db.collection("shops").doc(MANAGER_UID).collection("members").doc(CASHIER2_UID), {
    uid: CASHIER2_UID,
    email: CASHIER2_EMAIL,
    displayName: "سعيد كاشير2",
    role: "cashier",
    active: true,
    addedByUid: MANAGER_UID,
    createdAt: claimTs,
    updatedAt: claimTs,
  });
  claimBatch.set(c2Db.collection("user_shops").doc(CASHIER2_UID), {
    shopId: MANAGER_UID,
    role: "cashier",
    email: CASHIER2_EMAIL,
    displayName: "سعيد كاشير2",
    createdAt: claimTs,
  });
  claimBatch.update(c2Db.collection("member_invites").doc(CASHIER2_EMAIL), {
    status: "accepted",
    updatedAt: claimTs,
  });
  claimBatch.update(c2Db.collection("shops").doc(MANAGER_UID).collection("invites").doc(CASHIER2_EMAIL), {
    status: "accepted",
    updatedAt: claimTs,
  });
  await assertSucceeds(claimBatch.commit());
}

test("Cashier adds product to shared shops/{shopId}/products (no cost), adjusts own stock only, blocked from price/delete/manager-stock", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(1500);

  // Manager adds a manager-owned product
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("700").set({
      name: "منتج المدير",
      category: "STATIONERY",
      retailPrice: 300,
      stockQuantity: 10,
      barcode: "",
      imagePath: "",
      addedBy: MANAGER_UID,
      addedByName: "المدير",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier adds a product to the EXACT same shops/{shopId}/products without wholesalePrice
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").set({
      name: "شاحن سريع اختبار",
      category: "ELECTRONICS",
      retailPrice: 200,
      stockQuantity: 5,
      barcode: "629701",
      imagePath: "",
      packSize: 1,
      packPrice: 0,
      addedBy: CASHIER_UID,
      addedByName: "علي كاشير",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Manager sees Cashier's product immediately in shared path
  const managerSeen = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").get()
  );
  assert.equal(managerSeen.data().name, "شاحن سريع اختبار");
  assert.equal(managerSeen.data().addedBy, CASHIER_UID);
  assert.equal(managerSeen.data().addedByName, "علي كاشير");
  assert.equal(managerSeen.data().wholesalePrice, undefined);

  // Cashier CANNOT inject manager cost shadow field or write to product_costs
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("702").set({
      name: "تلاعب تكلفة",
      category: "ELECTRONICS",
      purchaseCost: 50,
      retailPrice: 200,
      stockQuantity: 5,
      barcode: "",
      imagePath: "",
      addedBy: CASHIER_UID,
      addedByName: "علي كاشير",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("701").set({
      wholesalePrice: 50,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier CANNOT spoof addedBy to Manager UID
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("703").set({
      name: "تزوير مضيف",
      category: "ELECTRONICS",
      retailPrice: 200,
      stockQuantity: 5,
      barcode: "",
      imagePath: "",
      addedBy: MANAGER_UID,
      addedByName: "المدير",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier CANNOT directly adjust stockQuantity on OWN product (neither up nor down) without a sale
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").update({
      stockQuantity: 8,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").update({
      stockQuantity: 4,
      updatedAt: pastDate(500),
    })
  );

  // Cashier CANNOT deduct stockQuantity with a mismatched sale quantitySold
  const badQtyTs = pastDate(400);
  const badQtyBatch = cDb.batch();
  badQtyBatch.update(cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701"), {
    stockQuantity: 2,
    lastSaleId: "sale_mismatch_1",
    updatedAt: badQtyTs,
  });
  badQtyBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_mismatch_1"), {
    productId: 701,
    productName: "شاحن سريع اختبار",
    quantitySold: 1,
    unitWholesalePrice: 0,
    unitRetailPrice: 200,
    totalAmount: 200,
    totalProfit: 0,
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    soldAt: Date.now(),
    createdAt: badQtyTs,
  });
  await assertFails(badQtyBatch.commit());

  // Cashier CANNOT edit retailPrice on own product or delete own product
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").update({
      retailPrice: 10,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").delete()
  );

  // Cashier CANNOT increase stockQuantity on Manager's product
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("700").update({
      stockQuantity: 50,
      updatedAt: pastDate(300),
    })
  );

  // Cashier CANNOT reuse an already-existing sale doc id to deduct stock again
  const firstSaleTs = pastDate(250);
  const okSaleBatch = cDb.batch();
  okSaleBatch.update(cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701"), {
    stockQuantity: 4,
    lastSaleId: "sale_once_701",
    updatedAt: firstSaleTs,
  });
  okSaleBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_once_701"), {
    productId: 701,
    productName: "شاحن سريع اختبار",
    quantitySold: 1,
    unitWholesalePrice: 0,
    unitRetailPrice: 200,
    totalAmount: 200,
    totalProfit: 0,
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    soldAt: Date.now(),
    createdAt: firstSaleTs,
  });
  await assertSucceeds(okSaleBatch.commit());

  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("701").update({
      stockQuantity: 3,
      lastSaleId: "sale_once_701",
      updatedAt: pastDate(100),
    })
  );
});

test("Per-cashier invoice statement isolation: Cashier reads ONLY own invoices; Manager reads all", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  await addSecondCashier();
  const mDb = managerDb();
  const c1Db = cashierDb();
  const c2Db = cashier2Db();
  const ts = pastDate(1000);

  // Cashier 1 creates own invoice
  await assertSucceeds(
    c1Db.collection("shops").doc(MANAGER_UID).collection("invoices").doc("inv_c1").set({
      invoiceNumber: "INV-C1-001",
      customerName: "",
      paymentMethod: "CASH",
      subtotal: 200,
      discount: 0,
      totalAmount: 200,
      itemCount: 1,
      cashierName: "علي كاشير",
      cashierUid: CASHIER_UID,
      cashierId: CASHIER_UID,
      notes: "",
      items: [{ productId: 701, productName: "شاحن سريع اختبار", quantity: 1, unitRetailPrice: 200, lineTotal: 200 }],
      createdAtMillis: Date.now(),
      createdAt: ts,
    })
  );

  // Cashier 2 creates own invoice
  await assertSucceeds(
    c2Db.collection("shops").doc(MANAGER_UID).collection("invoices").doc("inv_c2").set({
      invoiceNumber: "INV-C2-001",
      customerName: "",
      paymentMethod: "CASH",
      subtotal: 500,
      discount: 0,
      totalAmount: 500,
      itemCount: 1,
      cashierName: "سعيد كاشير2",
      cashierUid: CASHIER2_UID,
      cashierId: CASHIER2_UID,
      notes: "",
      items: [{ productId: 701, productName: "شاحن سريع اختبار", quantity: 2, unitRetailPrice: 250, lineTotal: 500 }],
      createdAtMillis: Date.now(),
      createdAt: ts,
    })
  );

  // Cashier 1 queries OWN invoices -> succeeds and sees ONLY inv_c1
  const c1OwnSnap = await assertSucceeds(
    c1Db.collection("shops").doc(MANAGER_UID).collection("invoices")
      .where("cashierUid", "==", CASHIER_UID)
      .get()
  );
  assert.equal(c1OwnSnap.docs.length, 1);
  assert.equal(c1OwnSnap.docs[0].id, "inv_c1");

  // Cashier 1 CANNOT read Cashier 2's invoice or list all invoices unfiltered
  await assertFails(c1Db.collection("shops").doc(MANAGER_UID).collection("invoices").doc("inv_c2").get());
  await assertFails(c1Db.collection("shops").doc(MANAGER_UID).collection("invoices").get());
  await assertFails(
    c1Db.collection("shops").doc(MANAGER_UID).collection("invoices")
      .where("cashierUid", "==", CASHIER2_UID)
      .get()
  );

  // Manager reads ALL invoices cleanly
  const allInvoicesSnap = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("invoices").get()
  );
  assert.equal(allInvoicesSnap.docs.length, 2);
});

test("Cash Handover E2E: Cashier creates pending -> Manager confirms or rejects with reason -> Confirmed is 100% immutable", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  await addSecondCashier();
  const mDb = managerDb();
  const c1Db = cashierDb();
  const c2Db = cashier2Db();
  const ts = pastDate(1500);

  // Cashier 1 submits a valid pending handover of 80
  await assertSucceeds(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").set({
      cashierUid: CASHIER_UID,
      cashierId: CASHIER_UID,
      cashierName: "علي كاشير",
      amount: 80,
      notes: "تسليم دفعة أولى",
      status: "pending",
      reviewedByUid: "",
      reviewedByName: "",
      rejectionReason: "",
      createdAtMillis: Date.now(),
      reviewedAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier 1 reads own handovers; Cashier 2 is DENIED
  const c1Handovers = await assertSucceeds(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers")
      .where("cashierUid", "==", CASHIER_UID)
      .get()
  );
  assert.equal(c1Handovers.docs.length, 1);
  assert.equal(c1Handovers.docs[0].data().status, "pending");
  await assertFails(c2Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").get());
  await assertFails(c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").get());

  // Cashier 1 CANNOT create already-confirmed handover or amount <= 0 or self-confirm
  await assertFails(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_bad1").set({
      cashierUid: CASHIER_UID,
      cashierId: CASHIER_UID,
      cashierName: "علي كاشير",
      amount: 50,
      notes: "",
      status: "confirmed",
      reviewedByUid: CASHIER_UID,
      reviewedByName: "علي",
      rejectionReason: "",
      createdAtMillis: Date.now(),
      reviewedAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_bad2").set({
      cashierUid: CASHIER_UID,
      cashierId: CASHIER_UID,
      cashierName: "علي كاشير",
      amount: 0,
      notes: "",
      status: "pending",
      reviewedByUid: "",
      reviewedByName: "",
      rejectionReason: "",
      createdAtMillis: Date.now(),
      reviewedAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").update({
      status: "confirmed",
      updatedAt: pastDate(500),
    })
  );

  // Manager confirms pending handover
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").update({
      status: "confirmed",
      reviewedByUid: MANAGER_UID,
      reviewedByName: "المدير",
      rejectionReason: "",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(400),
    })
  );

  // Confirmed handover is 100% IMMUTABLE & NON-DELETABLE (even by Manager!)
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").update({
      amount: 999,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").update({
      status: "rejected",
      rejectionReason: "تغيير رأي",
      updatedAt: pastDate(200),
    })
  );
  // Confirmed handovers remain 100% immutable against edits, and cashiers can NEVER delete them.
  // (Strict shop owner deletion is allowed solely for Reset All Data, verified in the owner reset test.)
  await assertFails(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_1").delete()
  );

  // Second handover -> Manager rejects with mandatory reason (empty reason DENIED)
  await assertSucceeds(
    c1Db.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_2").set({
      cashierUid: CASHIER_UID,
      cashierId: CASHIER_UID,
      cashierName: "علي كاشير",
      amount: 40,
      notes: "دفعة ثانية",
      status: "pending",
      reviewedByUid: "",
      reviewedByName: "",
      rejectionReason: "",
      createdAtMillis: Date.now(),
      reviewedAtMillis: 0,
      createdAt: pastDate(600),
      updatedAt: pastDate(600),
    })
  );
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_2").update({
      status: "rejected",
      reviewedByUid: MANAGER_UID,
      reviewedByName: "المدير",
      rejectionReason: "",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("cash_handovers").doc("ho_2").update({
      status: "rejected",
      reviewedByUid: MANAGER_UID,
      reviewedByName: "المدير",
      rejectionReason: "المبلغ المستلم أقل من المسجل",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(200),
    })
  );
});

test("Shared shop categories & Add Product extended fields (unit, description, isAvailableForSale) enforce RBAC", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const oDb = outsiderDb();
  const ts = pastDate(1500);

  // Cashier creates a new shared shop category -> readable by BOTH Cashier and Manager
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("categories").doc("cat_perfumes").set({
      name: "عطور فاخرة",
      createdBy: CASHIER_UID,
      createdAt: ts,
    })
  );
  const managerCats = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("categories").get()
  );
  assert.equal(managerCats.size, 1);
  assert.equal(managerCats.docs[0].data().name, "عطور فاخرة");

  // Cashier CANNOT forge createdBy or delete categories; outsider CANNOT read or create
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("categories").doc("cat_forged").set({
      name: "مزور",
      createdBy: MANAGER_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("categories").doc("cat_perfumes").delete()
  );
  await assertFails(
    oDb.collection("shops").doc(MANAGER_UID).collection("categories").get()
  );

  // Cashier adds product with auto-generated 13-digit barcode, custom category, unit, description, isAvailableForSale
  const autoBarcode = "6291234567890";
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("prod_cat_1").set({
      name: "عطر مسك أبيض",
      category: "عطور فاخرة",
      retailPrice: 450,
      stockQuantity: 12,
      barcode: autoBarcode,
      imagePath: "",
      packSize: 6,
      packPrice: 2500,
      unit: "حبة",
      description: "عطر ثابت لمدة طويلة",
      isAvailableForSale: true,
      addedBy: CASHIER_UID,
      addedByName: "أحمد الكاشير",
      createdAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Manager reads exact same product with same barcode & custom category, and can toggle isAvailableForSale
  const managerDoc = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("prod_cat_1").get()
  );
  assert.equal(managerDoc.data().barcode, autoBarcode);
  assert.equal(managerDoc.data().category, "عطور فاخرة");
  assert.equal(managerDoc.data().unit, "حبة");
  assert.equal(managerDoc.data().isAvailableForSale, true);

  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("prod_cat_1").update({
      isAvailableForSale: false,
      unit: "باكت",
      description: "تحديث المدير",
      updatedAt: pastDate(500),
    })
  );

  // Cashier STILL cannot touch product_costs or edit product price/availability
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("prod_cat_1").set({
      wholesalePrice: 200,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("prod_cat_1").update({
      isAvailableForSale: true,
      updatedAt: pastDate(200),
    })
  );

  // Manager CAN delete a category
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("categories").doc("cat_perfumes").delete()
  );
});

test("Product imageUrl enforces cloud HTTPS URLs, rejects local file paths & content URIs, and supports legacy migration", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(1500);

  const managerCloudUrl =
    "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager_zain_001%2Fproducts%2Fimg_m1.jpg?alt=media";
  const cashierCloudUrl =
    "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager_zain_001%2Fproducts%2Fimg_c1.jpg?alt=media";

  // 1. Manager creates product with Firebase Storage HTTPS imageUrl -> SUCCEEDS & Cashier reads exact URL
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("img_m1").set({
      name: "حقيبة مدرسية بصورة",
      category: "أدوات مكتبية",
      retailPrice: 1200,
      stockQuantity: 8,
      barcode: "6291000000011",
      imagePath: "",
      imageUrl: managerCloudUrl,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const cashierReadsM = await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("img_m1").get()
  );
  assert.equal(cashierReadsM.data().imageUrl, managerCloudUrl);
  assert.equal(cashierReadsM.data().imagePath, "");

  // 2. Cashier creates product with Firebase Storage HTTPS imageUrl -> SUCCEEDS & Manager reads exact URL
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("img_c1").set({
      name: "سماعة بلوتوث بصورة",
      category: "إلكترونيات",
      retailPrice: 950,
      stockQuantity: 5,
      barcode: "6291000000022",
      imagePath: "",
      imageUrl: cashierCloudUrl,
      addedBy: CASHIER_UID,
      addedByName: "علي كاشير",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  const managerReadsC = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("img_c1").get()
  );
  assert.equal(managerReadsC.data().imageUrl, cashierCloudUrl);
  assert.equal(managerReadsC.data().imagePath, "");

  // 3. Local device file paths and content:// URIs are STRICTLY REJECTED on create (both Manager & Cashier)
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("bad_local_1").set({
      name: "مسار محلي ممنوع",
      category: "STATIONERY",
      retailPrice: 100,
      stockQuantity: 5,
      barcode: "6291000000033",
      imagePath: "/data/user/0/com.aistudio.almasnaastore.celkzo/files/product_images/p.jpg",
      imageUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("bad_content_2").set({
      name: "رابط محتوى ممنوع",
      category: "STATIONERY",
      retailPrice: 100,
      stockQuantity: 5,
      barcode: "6291000000044",
      imagePath: "",
      imageUrl: "content://media/picker/0/photopicker/media/55",
      addedBy: CASHIER_UID,
      addedByName: "علي كاشير",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 4. Existing legacy doc with local imagePath: Cashier can still sell 1 unit, and Manager can migrate it to HTTPS imageUrl
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("products")
      .doc("legacy_local_img")
      .set({
        name: "منتج قديم بصورة محلية",
        category: "STATIONERY",
        retailPrice: 200,
        stockQuantity: 10,
        barcode: "6291000000055",
        imagePath: "/data/user/0/com.aistudio.almasnaastore.celkzo/files/product_images/legacy.jpg",
        createdAt: ts,
        updatedAt: ts,
      });
  });

  // Standalone Cashier stock decrease WITHOUT a sale doc is DENIED
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("legacy_local_img").update({
      stockQuantity: 9,
      updatedAt: pastDate(600),
    })
  );

  // Cashier can sell 1 unit atomically without being blocked by legacy local imagePath
  const legacySaleTs = pastDate(600);
  const legacySaleBatch = cDb.batch();
  legacySaleBatch.update(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("legacy_local_img"),
    {
      stockQuantity: 9,
      lastSaleId: "sale_legacy_1",
      updatedAt: legacySaleTs,
    }
  );
  legacySaleBatch.set(
    cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_legacy_1"),
    {
      productId: 55,
      productName: "منتج قديم بصورة محلية",
      quantitySold: 1,
      unitWholesalePrice: 0,
      unitRetailPrice: 200,
      totalAmount: 200,
      totalProfit: 0,
      cashierName: "علي كاشير",
      cashierUid: CASHIER_UID,
      soldAt: Date.now(),
      createdAt: legacySaleTs,
    }
  );
  await assertSucceeds(legacySaleBatch.commit());

  // Manager migrates legacy product -> sets HTTPS imageUrl & clears imagePath
  const migratedUrl =
    "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager_zain_001%2Fproducts%2Flegacy_local_img.jpg?alt=media";
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("legacy_local_img").update({
      imageUrl: migratedUrl,
      imagePath: "",
      updatedAt: pastDate(300),
    })
  );

  // Cold reconnect: fresh Manager & Cashier contexts both read migrated HTTPS imageUrl
  const freshCashierRead = await assertSucceeds(
    cashierDb().collection("shops").doc(MANAGER_UID).collection("products").doc("legacy_local_img").get()
  );
  const freshManagerRead = await assertSucceeds(
    managerDb().collection("shops").doc(MANAGER_UID).collection("products").doc("img_c1").get()
  );
  assert.equal(freshCashierRead.data().imageUrl, migratedUrl);
  assert.equal(freshCashierRead.data().imagePath, "");
  assert.equal(freshManagerRead.data().imageUrl, cashierCloudUrl);
});

test("Wholesale selling price E2E: Cashier saves product with imageUrl + retailPrice + wholesalePrice, Manager sees all, Cashier sells at wholesale (priceType='wholesale'), product_costs stays Manager-only", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(1500);
  const cloudImgUrl =
    "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager_zain_001%2Fproducts%2Fwp_101.jpg?alt=media";

  // 1. Cashier adds product with cloud imageUrl, retailPrice=200, and optional wholesalePrice=170
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("wp_101").set({
      name: "دفتر 200 ورقة جملة",
      category: "STATIONERY",
      retailPrice: 200,
      wholesalePrice: 170,
      stockQuantity: 15,
      barcode: "6298800001122",
      imagePath: "",
      imageUrl: cloudImgUrl,
      packSize: 1,
      packPrice: 0,
      addedBy: CASHIER_UID,
      addedByName: "علي كاشير",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Manager reads product -> sees cloud imageUrl, retailPrice=200, and wholesalePrice=170
  const managerDoc = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("wp_101").get()
  );
  assert.equal(managerDoc.data().imageUrl, cloudImgUrl);
  assert.equal(managerDoc.data().retailPrice, 200);
  assert.equal(managerDoc.data().wholesalePrice, 170);

  // Manager sets legacy cost (120) in product_costs -> Cashier can read it, cannot modify it
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("wp_101").set({
      wholesalePrice: 120,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("wp_101").get()
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("product_costs").doc("wp_101").update({
      wholesalePrice: 10,
      updatedAt: pastDate(200),
    })
  );

  // 3. Cashier sells 2 units at wholesale selling price (170 * 2 = 340, priceType='wholesale')
  const saleTs = pastDate(400);
  const saleBatch = cDb.batch();
  saleBatch.update(cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("wp_101"), {
    stockQuantity: 13,
    lastSaleId: "sale_wp_1",
    updatedAt: saleTs,
  });
  saleBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("invoices").doc("inv_wp_1"), {
    invoiceNumber: "INV-WP-001",
    customerName: "",
    paymentMethod: "CASH",
    subtotal: 340,
    discount: 0,
    totalAmount: 340,
    itemCount: 2,
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    cashierId: CASHIER_UID,
    notes: "",
    items: [
      {
        productId: 101,
        productName: "دفتر 200 ورقة جملة",
        quantity: 2,
        unitRetailPrice: 170,
        lineTotal: 340,
        priceType: "wholesale",
      },
    ],
    createdAtMillis: Date.now(),
    createdAt: saleTs,
  });
  saleBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_wp_1"), {
    productId: 101,
    productName: "دفتر 200 ورقة جملة",
    quantitySold: 2,
    unitWholesalePrice: 0,
    unitRetailPrice: 170,
    totalAmount: 340,
    totalProfit: 0,
    priceType: "wholesale",
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    soldAt: Date.now(),
    createdAt: saleTs,
  });
  await assertSucceeds(saleBatch.commit());

  // 4. Verify invalid priceType is rejected by Firestore rules
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_bad_pt").set({
      productId: 101,
      productName: "دفتر 200 ورقة جملة",
      quantitySold: 1,
      unitWholesalePrice: 0,
      unitRetailPrice: 170,
      totalAmount: 170,
      totalProfit: 0,
      priceType: "hacked_price",
      cashierName: "علي كاشير",
      cashierUid: CASHIER_UID,
      soldAt: Date.now(),
      createdAt: saleTs,
    })
  );

  // 5. Verify Manager sees stock=13, invoice item priceType='wholesale', and sale priceType='wholesale'
  const afterProd = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("wp_101").get()
  );
  const afterInv = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("invoices").doc("inv_wp_1").get()
  );
  const afterSale = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_wp_1").get()
  );
  assert.equal(afterProd.data().stockQuantity, 13);
  assert.equal(afterInv.data().totalAmount, 340);
  assert.equal(afterInv.data().items[0].priceType, "wholesale");
  assert.equal(afterSale.data().priceType, "wholesale");
  assert.equal(afterSale.data().totalAmount, 340);
});

test("Final Spec E2E ('نوتة'): Cashier adds product with imageUrl, wholesalePrice=800, retailPrice=1000 -> both Cashier & Manager see image, 800, 1000, and sales record profit=200", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const ts = pastDate(1500);
  const noteImgUrl =
    "https://firebasestorage.googleapis.com/v0/b/souqshamel-db.firebasestorage.app/o/shops%2Fmanager_zain_001%2Fproducts%2Fnote_800.jpg?alt=media";

  await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("note_800").set({
      name: "نوتة",
      category: "دفاتر",
      retailPrice: 1000,
      wholesalePrice: 800,
      stockQuantity: 10,
      barcode: "6298001000123",
      imagePath: "",
      imageUrl: noteImgUrl,
      packSize: 1,
      packPrice: 0,
      addedBy: CASHIER_UID,
      addedByName: "علي كاشير",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // BOTH Cashier and Manager read exact same product with imageUrl, wholesalePrice=800, retailPrice=1000
  const cashierView = await assertSucceeds(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("note_800").get()
  );
  const managerView = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("note_800").get()
  );
  assert.equal(cashierView.data().name, "نوتة");
  assert.equal(cashierView.data().wholesalePrice, 800);
  assert.equal(cashierView.data().retailPrice, 1000);
  assert.equal(cashierView.data().imageUrl, noteImgUrl);
  assert.equal(managerView.data().name, "نوتة");
  assert.equal(managerView.data().wholesalePrice, 800);
  assert.equal(managerView.data().retailPrice, 1000);
  assert.equal(managerView.data().imageUrl, noteImgUrl);

  // Cashier sells 1 unit -> sales doc records real unitWholesalePrice=800 & totalProfit=200
  const saleTs = pastDate(300);
  const sellBatch = cDb.batch();
  sellBatch.update(cDb.collection("shops").doc(MANAGER_UID).collection("products").doc("note_800"), {
    stockQuantity: 9,
    lastSaleId: "sale_note_1",
    updatedAt: saleTs,
  });
  sellBatch.set(cDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_note_1"), {
    productId: 800,
    productName: "نوتة",
    quantitySold: 1,
    unitWholesalePrice: 800,
    unitRetailPrice: 1000,
    totalAmount: 1000,
    totalProfit: 200,
    priceType: "retail",
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    soldAt: Date.now(),
    createdAt: saleTs,
  });
  await assertSucceeds(sellBatch.commit());

  const saleDoc = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("sales").doc("sale_note_1").get()
  );
  assert.equal(saleDoc.data().unitWholesalePrice, 800);
  assert.equal(saleDoc.data().totalProfit, 200);
});

test("Legacy product with missing optional fields and malformed ID can be deleted by manager only", async () => {
  await bootstrapShopAndCashier();

  const legacyId = "legacy product.old 1";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("products")
      .doc(legacyId)
      .set({
        name: "منتج قديم",
        category: "STATIONERY",
        retailPrice: 150,
        stockQuantity: 3,
      });
  });

  const mDb = managerDb();
  const cDb = cashierDb();
  const oDb = outsiderDb();

  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("products").doc(legacyId).delete()
  );
  await assertFails(
    oDb.collection("shops").doc(MANAGER_UID).collection("products").doc(legacyId).delete()
  );

  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc(legacyId).delete()
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const assert = require("node:assert/strict");
    const snap = await ctx
      .firestore()
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("products")
      .doc(legacyId)
      .get();
    assert.equal(snap.exists, false);
  });
});

test("Owner-only reset rules: owner can delete cash_handovers and mark legacyMigrationDone/lastResetAt; cashier/outsider denied", async () => {
  const ts = pastDate(5000);
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const oDb = outsiderDb();

  await assertSucceeds(
    cDb
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("cash_handovers")
      .doc("handover_reset_1")
      .set({
        cashierUid: CASHIER_UID,
        cashierId: CASHIER_UID,
        cashierName: "علي كاشير",
        amount: 500,
        notes: "وردية صباحية",
        status: "pending",
        reviewedByUid: "",
        reviewedByName: "",
        rejectionReason: "",
        createdAtMillis: Date.now(),
        reviewedAtMillis: 0,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertFails(
    cDb
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("cash_handovers")
      .doc("handover_reset_1")
      .delete()
  );
  await assertFails(
    oDb
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("cash_handovers")
      .doc("handover_reset_1")
      .delete()
  );

  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).update({
      legacyMigrationDone: true,
      lastResetAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    oDb.collection("shops").doc(MANAGER_UID).update({
      legacyMigrationDone: true,
      lastResetAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    mDb
      .collection("shops")
      .doc(MANAGER_UID)
      .collection("cash_handovers")
      .doc("handover_reset_1")
      .delete()
  );

  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).update({
      legacyMigrationDone: true,
      lastResetAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(mDb.collection("shops").doc(MANAGER_UID).delete());
});

test("Stock adjustment audit log RBAC: Manager creates/reads immutable logs; Cashier & outsider denied; Owner can delete on reset", async () => {
  const assert = require("node:assert/strict");
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const oDb = outsiderDb();
  const ts = pastDate(2000);

  // Seed product
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("audit_p1").set({
      name: "دفتر تدقيق",
      category: "STATIONERY",
      retailPrice: 100,
      stockQuantity: 10,
      barcode: "6297770001",
      imagePath: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cashier & outsider CANNOT create audit log
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_bad_c").set({
      productId: 1,
      productDocId: "audit_p1",
      productName: "دفتر تدقيق",
      previousQuantity: 10,
      newQuantity: 25,
      delta: 15,
      adjustedByUid: CASHIER_UID,
      adjustedByName: "علي كاشير",
      reason: "محاولة كاشير",
      createdAtMillis: Date.now(),
      createdAt: pastDate(1000),
    })
  );

  // Manager CANNOT forge wrong delta or another user's uid
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_bad_delta").set({
      productId: 1,
      productDocId: "audit_p1",
      productName: "دفتر تدقيق",
      previousQuantity: 10,
      newQuantity: 15,
      delta: 99,
      adjustedByUid: MANAGER_UID,
      adjustedByName: "المدير",
      reason: "فرق خاطئ",
      createdAtMillis: Date.now(),
      createdAt: pastDate(1000),
    })
  );

  // Manager atomically updates product stock 10 -> 15 and writes audit log
  const adjTs = pastDate(800);
  const batch = mDb.batch();
  batch.update(mDb.collection("shops").doc(MANAGER_UID).collection("products").doc("audit_p1"), {
    stockQuantity: 15,
    updatedAt: adjTs,
  });
  batch.set(mDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1"), {
    productId: 1,
    productDocId: "audit_p1",
    productName: "دفتر تدقيق",
    previousQuantity: 10,
    newQuantity: 15,
    delta: 5,
    adjustedByUid: MANAGER_UID,
    adjustedByName: "المدير",
    reason: "جرد يدوي",
    createdAtMillis: Date.now(),
    createdAt: adjTs,
  });
  await assertSucceeds(batch.commit());

  // Manager reads audit log; Cashier & outsider DENIED read
  const mRead = await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").get()
  );
  assert.equal(mRead.data().previousQuantity, 10);
  assert.equal(mRead.data().newQuantity, 15);
  assert.equal(mRead.data().delta, 5);
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").get()
  );
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").get()
  );
  await assertFails(
    oDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").get()
  );

  // Audit log is immutable (even Manager cannot edit)
  await assertFails(
    mDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").update({
      newQuantity: 99,
      delta: 89,
    })
  );

  // Cashier & outsider cannot delete; Owner can delete on shop reset
  await assertFails(
    cDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").delete()
  );
  await assertFails(
    oDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").delete()
  );
  await assertSucceeds(
    mDb.collection("shops").doc(MANAGER_UID).collection("stock_adjustments").doc("adj_ok_1").delete()
  );
});

test("Debt payments receivedByUid hardening: Cashier cannot spoof receivedByUid; Manager can restore historical cashier payment", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const shopRef = mDb.collection("shops").doc(MANAGER_UID);
  const cShopRef = cDb.collection("shops").doc(MANAGER_UID);
  const ts = pastDate(2000);

  const basePayment = {
    debtId: 101,
    customerName: "سالم العميل",
    amountPaid: 50,
    paymentMethod: "CASH",
    referenceNumber: "REF-1",
    notes: "دفعة",
    paidAt: Date.now() - 1000,
    createdAt: ts,
  };

  // Cashier cannot spoof Manager's receivedByUid
  await assertFails(
    cShopRef.collection("debt_payments").doc("dp_spoof").set({
      ...basePayment,
      receivedByUid: MANAGER_UID,
      receivedByName: "المدير",
    })
  );

  // Cashier can create with own receivedByUid
  await assertSucceeds(
    cShopRef.collection("debt_payments").doc("dp_cashier_ok").set({
      ...basePayment,
      receivedByUid: CASHIER_UID,
      receivedByName: "علي كاشير",
    })
  );

  // Cashier can create legacy record omitting receivedByUid
  await assertSucceeds(
    cShopRef.collection("debt_payments").doc("dp_legacy_ok").set({
      ...basePayment,
    })
  );

  // Manager can restore historical cashier payment record from backup
  await assertSucceeds(
    shopRef.collection("debt_payments").doc("dp_mgr_restore").set({
      ...basePayment,
      receivedByUid: CASHIER_UID,
      receivedByName: "علي كاشير",
    })
  );
});

test("Invoice update return link hardening: Cashier must link own active sale_return with matching invoiceNumber", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const mShop = mDb.collection("shops").doc(MANAGER_UID);
  const cShop = cDb.collection("shops").doc(MANAGER_UID);
  const ts = pastDate(3000);

  await assertSucceeds(
    cShop.collection("invoices").doc("inv_chk_1").set({
      invoiceNumber: "INV-1001",
      customerName: "زبون",
      paymentMethod: "CASH",
      subtotal: 100,
      discount: 0,
      totalAmount: 100,
      itemCount: 1,
      cashierName: "علي كاشير",
      cashierUid: CASHIER_UID,
      notes: "",
      items: [{ productName: "قلم", quantity: 1, unitPrice: 100 }],
      createdAtMillis: Date.now() - 2000,
      createdAt: ts,
    })
  );

  const baseReturn = {
    invoiceId: 1,
    customerName: "زبون",
    customerPhone: "",
    reason: "damaged",
    notes: "",
    refundMethod: "CASH",
    items: [{ productId: 1, productName: "قلم", quantity: 1, unitPrice: 100 }],
    replacementItems: [],
    totalReturnAmount: 100,
    replacementTotalAmount: 0,
    totalCostLoss: 0,
    totalProfitImpact: -20,
    cashRefundAmount: 100,
    exchangeCashPaidByCustomer: 0,
    debtId: 0,
    debtDeductedAmount: 0,
    status: "active",
    createdAtMillis: Date.now() - 1000,
    createdAt: ts,
    updatedAt: ts,
  };

  // Seed a return created by Manager for INV-1001
  await assertSucceeds(
    mShop.collection("sale_returns").doc("ret_mgr_1").set({
      ...baseReturn,
      returnNumber: "RET-MGR-1",
      invoiceNumber: "INV-1001",
      createdByUid: MANAGER_UID,
      createdByName: "المدير",
    })
  );

  // Cashier DENIED linking a return created by Manager
  await assertFails(
    cShop.collection("invoices").doc("inv_chk_1").update({
      hasReturn: true,
      returnedTotal: 100,
      lastReturnId: "ret_mgr_1",
    })
  );

  // Cashier DENIED linking own return with mismatched invoiceNumber
  const wrongBatch = cDb.batch();
  wrongBatch.set(cShop.collection("sale_returns").doc("ret_wrong_inv"), {
    ...baseReturn,
    returnNumber: "RET-WRONG-1",
    invoiceNumber: "INV-9999",
    createdByUid: CASHIER_UID,
    createdByName: "علي كاشير",
  });
  wrongBatch.update(cShop.collection("invoices").doc("inv_chk_1"), {
    hasReturn: true,
    returnedTotal: 100,
    lastReturnId: "ret_wrong_inv",
  });
  await assertFails(wrongBatch.commit());

  // Cashier ALLOWED linking own active return with matching invoiceNumber
  const okBatch = cDb.batch();
  okBatch.set(cShop.collection("sale_returns").doc("ret_ok_1"), {
    ...baseReturn,
    returnNumber: "RET-OK-1",
    invoiceNumber: "INV-1001",
    createdByUid: CASHIER_UID,
    createdByName: "علي كاشير",
  });
  okBatch.update(cShop.collection("invoices").doc("inv_chk_1"), {
    hasReturn: true,
    returnedTotal: 100,
    lastReturnId: "ret_ok_1",
  });
  await assertSucceeds(okBatch.commit());
});

test("Products Tier 2C EXCHANGE hardening: Cashier cannot drop stock below existing - quantitySold or omit replacementItems", async () => {
  await bootstrapShopAndCashier();
  const mDb = managerDb();
  const cDb = cashierDb();
  const mShop = mDb.collection("shops").doc(MANAGER_UID);
  const cShop = cDb.collection("shops").doc(MANAGER_UID);
  const ts = pastDate(3000);

  await assertSucceeds(
    mShop.collection("products").doc("exch_p1").set({
      name: "صنف استبدال",
      category: "STATIONERY",
      retailPrice: 100,
      stockQuantity: 10,
      barcode: "6298880001",
      imagePath: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  const saleBase = {
    productId: 1,
    productName: "صنف استبدال",
    quantitySold: 2,
    unitWholesalePrice: 60,
    unitRetailPrice: 100,
    totalAmount: 200,
    totalProfit: 80,
    cashierName: "علي كاشير",
    cashierUid: CASHIER_UID,
    soldAt: Date.now() - 1000,
    createdAt: ts,
  };

  const exchReturnBase = {
    returnNumber: "RET-EXCH-1",
    invoiceId: 1,
    invoiceNumber: "INV-2001",
    customerName: "زبون",
    customerPhone: "",
    reason: "wrong_variant",
    notes: "",
    refundMethod: "EXCHANGE",
    items: [{ productId: 1, productName: "صنف استبدال", quantity: 1, unitPrice: 100 }],
    replacementItems: [{ productId: 1, productName: "صنف استبدال", quantity: 2, unitPrice: 100 }],
    totalReturnAmount: 100,
    replacementTotalAmount: 200,
    totalCostLoss: 0,
    totalProfitImpact: 40,
    cashRefundAmount: 0,
    exchangeCashPaidByCustomer: 100,
    debtId: 0,
    debtDeductedAmount: 0,
    status: "active",
    createdByUid: CASHIER_UID,
    createdByName: "علي كاشير",
    createdAtMillis: Date.now() - 1000,
    createdAt: ts,
    updatedAt: ts,
  };

  // DENIED: dropping stock from 10 to 5 when sale.quantitySold is 2 (min allowed is 8)
  const overDropBatch = cDb.batch();
  overDropBatch.set(cShop.collection("sale_returns").doc("ret_exch_bad1"), exchReturnBase);
  overDropBatch.set(cShop.collection("sales").doc("sale_exch_bad1"), saleBase);
  overDropBatch.update(cShop.collection("products").doc("exch_p1"), {
    stockQuantity: 5,
    lastReturnId: "ret_exch_bad1",
    lastSaleId: "sale_exch_bad1",
    updatedAt: pastDate(500),
  });
  await assertFails(overDropBatch.commit());

  // DENIED: empty replacementItems in EXCHANGE
  const emptyReplBatch = cDb.batch();
  emptyReplBatch.set(cShop.collection("sale_returns").doc("ret_exch_bad2"), {
    ...exchReturnBase,
    replacementItems: [],
  });
  emptyReplBatch.set(cShop.collection("sales").doc("sale_exch_bad2"), saleBase);
  emptyReplBatch.update(cShop.collection("products").doc("exch_p1"), {
    stockQuantity: 9,
    lastReturnId: "ret_exch_bad2",
    lastSaleId: "sale_exch_bad2",
    updatedAt: pastDate(500),
  });
  await assertFails(emptyReplBatch.commit());

  // ALLOWED: stock 10 -> 9 (>= 10 - 2 = 8) with non-empty replacementItems
  const okBatch = cDb.batch();
  okBatch.set(cShop.collection("sale_returns").doc("ret_exch_ok"), exchReturnBase);
  okBatch.set(cShop.collection("sales").doc("sale_exch_ok"), saleBase);
  okBatch.update(cShop.collection("products").doc("exch_p1"), {
    stockQuantity: 9,
    lastReturnId: "ret_exch_ok",
    lastSaleId: "sale_exch_ok",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(okBatch.commit());
});





