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
const ADMIN_UID = "admin_789";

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

test("Unauthenticated user: denied across all WORLDLOT collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("wallets").doc(ALICE_UID).get());
  await assertFails(unauth.collection("parcels").get());
  await assertFails(unauth.collection("listings").get());
  await assertFails(unauth.collection("transactions").get());
  await assertFails(unauth.collection("notifications").get());
});

test("User registration & privilege escalation prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "Alice",
      preferredLanguage: "it",
      role: "admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "Alice",
      preferredLanguage: "it",
      role: "player",
      onboardingCompleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "en",
      onboardingCompleted: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      ghostField: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Wallet security: 1000 W initial grant only, client cannot arbitrarily inflate balance", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balanceW: 999999,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balanceW: 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Player with 0 parcels cannot inflate balance via fake claim
  await assertFails(
    aliceDb.collection("wallets").doc(ALICE_UID).update({
      balanceW: 5000,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertFails(bobDb.collection("wallets").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("wallets").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("wallets").get());
});

test("Atomic parcel purchase, upgrade, and forgery prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  await aliceDb.collection("playerProfiles").doc(ALICE_UID).set({
    uid: ALICE_UID,
    username: "Alice",
    ownedParcelsCount: 0,
    totalHourlyIncomeW: 0,
    createdAt: t0,
    updatedAt: t0,
  });
  await aliceDb.collection("wallets").doc(ALICE_UID).set({
    userId: ALICE_UID,
    balanceW: 1000,
    createdAt: t0,
    updatedAt: t0,
  });

  // Buying a parcel WITHOUT debiting wallet fails
  await assertFails(
    aliceDb.collection("parcels").doc("p_cheat").set({
      ownerId: ALICE_UID,
      ownerUsername: "Alice",
      northLat: 41.91,
      southLat: 41.90,
      eastLng: 12.50,
      westLng: 12.49,
      areaSqMeters: 10000,
      locationName: "Roma",
      civilizationLevel: 1,
      purchasePriceW: 200,
      currentGameValueW: 200,
      hourlyIncomeW: 1,
      marketplaceStatus: "NONE",
      lastIncomeCalculatedAt: t0,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Atomic batch purchase succeeds
  const t1 = new Date(Date.now() - 5000);
  const purchaseBatch = aliceDb.batch();
  purchaseBatch.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 800,
    updatedAt: t1,
  });
  purchaseBatch.set(aliceDb.collection("parcels").doc("p_roma"), {
    ownerId: ALICE_UID,
    ownerUsername: "Alice",
    northLat: 41.91,
    southLat: 41.90,
    eastLng: 12.50,
    westLng: 12.49,
    areaSqMeters: 10000,
    locationName: "Roma",
    civilizationLevel: 1,
    purchasePriceW: 200,
    currentGameValueW: 200,
    hourlyIncomeW: 1.0,
    marketplaceStatus: "NONE",
    lastIncomeCalculatedAt: t1,
    createdAt: t1,
    updatedAt: t1,
  });
  purchaseBatch.update(aliceDb.collection("playerProfiles").doc(ALICE_UID), {
    ownedParcelsCount: 1,
    totalHourlyIncomeW: 1.0,
    updatedAt: t1,
  });
  purchaseBatch.set(aliceDb.collection("transactions").doc("tx_buy_1"), {
    userId: ALICE_UID,
    parcelId: "p_roma",
    type: "PARCEL_PURCHASE",
    amountW: -200,
    description: "Roma",
    createdAt: t1,
  });
  await assertSucceeds(purchaseBatch.commit());

  // Cannot skip straight from level 1 to level 20
  const t2 = new Date(Date.now() - 2000);
  const badUpgrade = aliceDb.batch();
  badUpgrade.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 650,
    updatedAt: t2,
  });
  badUpgrade.update(aliceDb.collection("parcels").doc("p_roma"), {
    civilizationLevel: 20,
    hourlyIncomeW: 160,
    currentGameValueW: 7600,
    updatedAt: t2,
  });
  await assertFails(badUpgrade.commit());

  // Valid Lv.1 -> Lv.2 atomic upgrade succeeds
  const upgradeBatch = aliceDb.batch();
  upgradeBatch.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 650,
    updatedAt: t2,
  });
  upgradeBatch.update(aliceDb.collection("parcels").doc("p_roma"), {
    civilizationLevel: 2,
    hourlyIncomeW: 1.3,
    currentGameValueW: 270,
    updatedAt: t2,
  });
  upgradeBatch.update(aliceDb.collection("playerProfiles").doc(ALICE_UID), {
    totalHourlyIncomeW: 1.3,
    updatedAt: t2,
  });
  upgradeBatch.set(aliceDb.collection("transactions").doc("tx_upg_1"), {
    userId: ALICE_UID,
    parcelId: "p_roma",
    type: "UPGRADE_EXPENSE",
    amountW: -150,
    description: "Upgrade Lv.2",
    createdAt: t2,
  });
  await assertSucceeds(upgradeBatch.commit());

  // Valid passive income claim succeeds; absurd over-claim rejected
  const t3 = new Date(Date.now() - 500);
  const badClaim = aliceDb.batch();
  badClaim.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 99999,
    updatedAt: t3,
  });
  await assertFails(badClaim.commit());

  const claimBatch = aliceDb.batch();
  claimBatch.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 652.6,
    updatedAt: t3,
  });
  claimBatch.update(aliceDb.collection("parcels").doc("p_roma"), {
    lastIncomeCalculatedAt: t3,
    updatedAt: t3,
  });
  claimBatch.set(aliceDb.collection("transactions").doc("tx_claim_1"), {
    userId: ALICE_UID,
    type: "PASSIVE_INCOME",
    amountW: 2.6,
    description: "Passive income",
    createdAt: t3,
  });
  await assertSucceeds(claimBatch.commit());
});

test("Atomic marketplace listing, offer, and trade transfer", async () => {
  const t0 = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("playerProfiles").doc(BOB_UID).set({
      uid: BOB_UID, username: "Bob", ownedParcelsCount: 1, totalHourlyIncomeW: 5.0, createdAt: t0, updatedAt: t0,
    });
    await db.collection("playerProfiles").doc(ALICE_UID).set({
      uid: ALICE_UID, username: "Alice", ownedParcelsCount: 0, totalHourlyIncomeW: 0.0, createdAt: t0, updatedAt: t0,
    });
    await db.collection("wallets").doc(BOB_UID).set({
      userId: BOB_UID, balanceW: 1000, createdAt: t0, updatedAt: t0,
    });
    await db.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID, balanceW: 1000, createdAt: t0, updatedAt: t0,
    });
    await db.collection("parcels").doc("parcel_bob").set({
      ownerId: BOB_UID, ownerUsername: "Bob", northLat: 41.91, southLat: 41.90, eastLng: 12.50, westLng: 12.49,
      areaSqMeters: 10000, locationName: "Roma", civilizationLevel: 3, purchasePriceW: 200,
      currentGameValueW: 350, hourlyIncomeW: 5.0, marketplaceStatus: "NONE",
      lastIncomeCalculatedAt: t0, createdAt: t0, updatedAt: t0,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t1 = new Date(Date.now() - 5000);

  // Bob lists parcel_bob atomically
  const listBatch = bobDb.batch();
  listBatch.update(bobDb.collection("parcels").doc("parcel_bob"), { marketplaceStatus: "LISTED", updatedAt: t1 });
  listBatch.set(bobDb.collection("listings").doc("listing_1"), {
    parcelId: "parcel_bob", sellerId: BOB_UID, sellerUsername: "Bob", locationName: "Roma",
    areaSqMeters: 10000, civilizationLevel: 3, hourlyIncomeW: 5.0, askingPriceW: 350,
    status: "ACTIVE", createdAt: t1, updatedAt: t1,
  });
  await assertSucceeds(listBatch.commit());

  // Alice submits offer for 300 W
  const t2 = new Date(Date.now() - 4000);
  await assertSucceeds(
    aliceDb.collection("offers").doc("offer_1").set({
      listingId: "listing_1", parcelId: "parcel_bob", sellerId: BOB_UID, buyerId: ALICE_UID,
      buyerUsername: "Alice", offeredPriceW: 300, status: "PENDING", createdAt: t2, updatedAt: t2,
    })
  );

  // Bob accepts offer_1 atomically
  const t3 = new Date(Date.now() - 2000);
  const acceptBatch = bobDb.batch();
  acceptBatch.update(bobDb.collection("offers").doc("offer_1"), { status: "ACCEPTED", updatedAt: t3 });
  acceptBatch.update(bobDb.collection("listings").doc("listing_1"), { status: "SOLD", updatedAt: t3 });
  acceptBatch.update(bobDb.collection("parcels").doc("parcel_bob"), {
    ownerId: ALICE_UID, ownerUsername: "Alice", marketplaceStatus: "NONE", purchasePriceW: 300, updatedAt: t3,
  });
  acceptBatch.update(bobDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 700, lastOpOfferId: "offer_1", updatedAt: t3,
  });
  acceptBatch.update(bobDb.collection("wallets").doc(BOB_UID), {
    balanceW: 1300, lastOpOfferId: "offer_1", updatedAt: t3,
  });
  acceptBatch.update(bobDb.collection("playerProfiles").doc(ALICE_UID), {
    ownedParcelsCount: 1, totalHourlyIncomeW: 5.0, lastOpOfferId: "offer_1", updatedAt: t3,
  });
  acceptBatch.update(bobDb.collection("playerProfiles").doc(BOB_UID), {
    ownedParcelsCount: 0, totalHourlyIncomeW: 0.0, lastOpOfferId: "offer_1", updatedAt: t3,
  });
  acceptBatch.set(bobDb.collection("transactions").doc("tx_buyer"), {
    userId: ALICE_UID, parcelId: "parcel_bob", relatedOfferId: "offer_1",
    type: "PARCEL_PURCHASE", amountW: -300, description: "Roma", createdAt: t3,
  });
  acceptBatch.set(bobDb.collection("transactions").doc("tx_seller"), {
    userId: BOB_UID, parcelId: "parcel_bob", relatedOfferId: "offer_1",
    type: "PARCEL_SALE", amountW: 300, description: "Roma", createdAt: t3,
  });
  acceptBatch.set(bobDb.collection("notifications").doc("notif_buyer"), {
    userId: ALICE_UID, type: "OFFER_ACCEPTED", title: "Parcel Purchased", message: "Roma (300 W)",
    read: false, relatedId: "offer_1", createdAt: t3, updatedAt: t3,
  });
  acceptBatch.set(bobDb.collection("notifications").doc("notif_seller"), {
    userId: BOB_UID, type: "SALE_CONFIRMED", title: "Parcel Sold", message: "Roma (+300 W)",
    read: false, relatedId: "offer_1", createdAt: t3, updatedAt: t3,
  });
  await assertSucceeds(acceptBatch.commit());
});

test("Atomic instant Buy Now marketplace purchase & price tampering denial", async () => {
  const t0 = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("playerProfiles").doc(BOB_UID).set({
      uid: BOB_UID, username: "Bob", ownedParcelsCount: 1, totalHourlyIncomeW: 5.0, createdAt: t0, updatedAt: t0,
    });
    await db.collection("playerProfiles").doc(ALICE_UID).set({
      uid: ALICE_UID, username: "Alice", ownedParcelsCount: 0, totalHourlyIncomeW: 0.0, createdAt: t0, updatedAt: t0,
    });
    await db.collection("wallets").doc(BOB_UID).set({
      userId: BOB_UID, balanceW: 1000, createdAt: t0, updatedAt: t0,
    });
    await db.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID, balanceW: 1000, createdAt: t0, updatedAt: t0,
    });
    await db.collection("parcels").doc("parcel_instant").set({
      ownerId: BOB_UID, ownerUsername: "Bob", northLat: 41.91, southLat: 41.90, eastLng: 12.50, westLng: 12.49,
      areaSqMeters: 10000, locationName: "Milano", civilizationLevel: 3, purchasePriceW: 200,
      currentGameValueW: 350, hourlyIncomeW: 5.0, marketplaceStatus: "LISTED",
      lastIncomeCalculatedAt: t0, createdAt: t0, updatedAt: t0,
    });
    await db.collection("listings").doc("listing_instant").set({
      parcelId: "parcel_instant", sellerId: BOB_UID, sellerUsername: "Bob", locationName: "Milano",
      areaSqMeters: 10000, civilizationLevel: 3, hourlyIncomeW: 5.0, askingPriceW: 400,
      status: "ACTIVE", createdAt: t0, updatedAt: t0,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t1 = new Date(Date.now() - 2000);

  // Underpaying (e.g. 50 W instead of 400 W) MUST fail
  const cheatBatch = aliceDb.batch();
  cheatBatch.update(aliceDb.collection("listings").doc("listing_instant"), { status: "SOLD", updatedAt: t1 });
  cheatBatch.update(aliceDb.collection("parcels").doc("parcel_instant"), {
    ownerId: ALICE_UID, ownerUsername: "Alice", marketplaceStatus: "NONE", purchasePriceW: 50, updatedAt: t1,
  });
  cheatBatch.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 950, lastOpListingId: "listing_instant", updatedAt: t1,
  });
  cheatBatch.update(aliceDb.collection("wallets").doc(BOB_UID), {
    balanceW: 1050, lastOpListingId: "listing_instant", updatedAt: t1,
  });
  await assertFails(cheatBatch.commit());

  // Valid instant purchase at askingPriceW (400 W) succeeds atomically
  const buyBatch = aliceDb.batch();
  buyBatch.update(aliceDb.collection("listings").doc("listing_instant"), { status: "SOLD", updatedAt: t1 });
  buyBatch.update(aliceDb.collection("parcels").doc("parcel_instant"), {
    ownerId: ALICE_UID, ownerUsername: "Alice", marketplaceStatus: "NONE", purchasePriceW: 400, updatedAt: t1,
  });
  buyBatch.update(aliceDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 600, lastOpListingId: "listing_instant", updatedAt: t1,
  });
  buyBatch.update(aliceDb.collection("wallets").doc(BOB_UID), {
    balanceW: 1400, lastOpListingId: "listing_instant", updatedAt: t1,
  });
  buyBatch.update(aliceDb.collection("playerProfiles").doc(ALICE_UID), {
    ownedParcelsCount: 1, totalHourlyIncomeW: 5.0, lastOpListingId: "listing_instant", updatedAt: t1,
  });
  buyBatch.update(aliceDb.collection("playerProfiles").doc(BOB_UID), {
    ownedParcelsCount: 0, totalHourlyIncomeW: 0.0, lastOpListingId: "listing_instant", updatedAt: t1,
  });
  buyBatch.set(aliceDb.collection("transactions").doc("tx_inst_buy"), {
    userId: ALICE_UID, parcelId: "parcel_instant", relatedListingId: "listing_instant",
    type: "PARCEL_PURCHASE", amountW: -400, description: "Milano", createdAt: t1,
  });
  buyBatch.set(aliceDb.collection("transactions").doc("tx_inst_sell"), {
    userId: BOB_UID, parcelId: "parcel_instant", relatedListingId: "listing_instant",
    type: "PARCEL_SALE", amountW: 400, description: "Milano", createdAt: t1,
  });
  buyBatch.set(aliceDb.collection("notifications").doc("notif_inst_buy"), {
    userId: ALICE_UID, type: "PURCHASE_CONFIRMED", title: "Parcel Purchased", message: "Milano (400 W)",
    read: false, relatedId: "listing_instant", createdAt: t1, updatedAt: t1,
  });
  buyBatch.set(aliceDb.collection("notifications").doc("notif_inst_sell"), {
    userId: BOB_UID, type: "SALE_CONFIRMED", title: "Parcel Sold", message: "Milano (+400 W)",
    read: false, relatedId: "listing_instant", createdAt: t1, updatedAt: t1,
  });
  await assertSucceeds(buyBatch.commit());
});

test("Notifications: owner can read and mark read only; cannot tamper existing message", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const now = new Date(Date.now() - 5000);
    await ctx.firestore().collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      type: "WELCOME",
      title: "Benvenuto",
      message: "Hai ricevuto 1.000 W.",
      read: false,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("notifications").where("userId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_1").update({
      read: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("notifications").doc("notif_1").update({
      message: "Tampered",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("notifications").doc("notif_1").get());
});

test("Admin verification: spoofed unverified email rejected; verified admin allowed", async () => {
  const spoofedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "ryanlabidi5@gmail.com",
    email_verified: false,
  }).firestore();
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "ryanlabidi5@gmail.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    spoofedAdminDb.collection("gameSettings").doc("base_price_w").set({
      key: "base_price_w",
      value: "200",
      description: "Base price",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("gameSettings").doc("base_price_w").set({
      key: "base_price_w",
      value: "200",
      description: "Base price",
      updatedAt: now,
    })
  );
});

test("Admin can seed bot players, wallets, parcels, listings, and leaderboard profiles; non-admin rejected", async () => {
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "ryanlabidi5@gmail.com",
    email_verified: true,
  }).firestore();
  const regularDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);
  const botUid = "bot_marco_94";

  // Regular player cannot seed arbitrary non-bot users or forge high starter bot stats
  await assertFails(
    regularDb.collection("users").doc("fake_player_1").set({
      uid: "fake_player_1",
      username: "FakeUser",
      avatarUrl: "",
      preferredLanguage: "it",
      role: "player",
      onboardingCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    regularDb.collection("playerProfiles").doc(botUid).set({
      uid: botUid,
      username: "MarcoV_94",
      avatarUrl: "",
      ownedParcelsCount: 50,
      totalHourlyIncomeW: 9999.0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified admin atomic bot seed batch succeeds (mirrors WorldlotRepository.adminSeedBotsIfMissing)
  const seedBatch = realAdminDb.batch();
  seedBatch.set(realAdminDb.collection("users").doc(botUid), {
    uid: botUid,
    username: "MarcoV_94",
    avatarUrl: "",
    preferredLanguage: "it",
    role: "player",
    onboardingCompleted: true,
    createdAt: now,
    updatedAt: now,
  });
  seedBatch.set(realAdminDb.collection("wallets").doc(botUid), {
    userId: botUid,
    balanceW: 1480.0,
    createdAt: now,
    updatedAt: now,
  });
  seedBatch.set(realAdminDb.collection("parcels").doc("bot_p_roma_1"), {
    ownerId: botUid,
    ownerUsername: "MarcoV_94",
    northLat: 41.905,
    southLat: 41.900,
    eastLng: 12.500,
    westLng: 12.492,
    areaSqMeters: 357500.0,
    locationName: "Roma Centro",
    civilizationLevel: 5,
    purchasePriceW: 410.0,
    currentGameValueW: 1025.0,
    hourlyIncomeW: 4.5,
    marketplaceStatus: "LISTED",
    lastIncomeCalculatedAt: now,
    createdAt: now,
    updatedAt: now,
  });
  seedBatch.set(realAdminDb.collection("listings").doc("bot_l_roma_1"), {
    parcelId: "bot_p_roma_1",
    sellerId: botUid,
    sellerUsername: "MarcoV_94",
    locationName: "Roma Centro",
    areaSqMeters: 357500.0,
    civilizationLevel: 5,
    hourlyIncomeW: 4.5,
    askingPriceW: 1127.5,
    status: "ACTIVE",
    createdAt: now,
    updatedAt: now,
  });
  seedBatch.set(realAdminDb.collection("playerProfiles").doc(botUid), {
    uid: botUid,
    username: "MarcoV_94",
    avatarUrl: "",
    ownedParcelsCount: 1,
    totalHourlyIncomeW: 4.5,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(seedBatch.commit());

  // Regular player can now see bot in public leaderboard and active listing in marketplace
  await assertSucceeds(regularDb.collection("playerProfiles").get());
  await assertSucceeds(regularDb.collection("listings").get());
  await assertSucceeds(regularDb.collection("parcels").get());

  // Admin can update bot stats during subsequent bot turns without touching createdAt
  const t2 = new Date(Date.now() - 200);
  await assertSucceeds(
    realAdminDb.collection("playerProfiles").doc(botUid).update({
      ownedParcelsCount: 2,
      totalHourlyIncomeW: 5.5,
      updatedAt: t2,
    })
  );
});

test("Any verified player can safely seed canonical starter bots once and buy their listings", async () => {
  const mixedCaseAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "Ryanlabidi5@gmail.com",
    email_verified: true,
  }).firestore();
  const regularDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);
  const botUid = "bot_elena_sky";
  const parcelId = "bot_p_venezia_1";
  const listingId = "bot_l_venezia_1";

  // Mixed-case verified admin passes isAdmin()
  await assertSucceeds(
    mixedCaseAdminDb.collection("gameSettings").doc("standard_parcel_area_sqm").set({
      key: "standard_parcel_area_sqm",
      value: "1000000.0",
      description: "Standard area",
      updatedAt: now,
    })
  );

  // Regular player initializes their own account & wallet (1000 W)
  await assertSucceeds(
    regularDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "Alice",
      preferredLanguage: "it",
      role: "player",
      onboardingCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    regularDb.collection("playerProfiles").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "Alice",
      ownedParcelsCount: 0,
      totalHourlyIncomeW: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    regularDb.collection("wallets").doc(ALICE_UID).set({
      userId: ALICE_UID,
      balanceW: 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular player CANNOT inflate a bot wallet beyond cap or impersonate non-bot user
  await assertFails(
    regularDb.collection("wallets").doc(botUid).set({
      userId: botUid,
      balanceW: 50000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    regularDb.collection("users").doc("fake_user_99").set({
      uid: "fake_user_99",
      username: "Hacker",
      avatarUrl: "",
      preferredLanguage: "it",
      role: "player",
      onboardingCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular player CAN seed canonical starter bot atomically
  const starterBatch = regularDb.batch();
  starterBatch.set(regularDb.collection("users").doc(botUid), {
    uid: botUid,
    username: "ElenaSky",
    avatarUrl: "",
    preferredLanguage: "it",
    role: "player",
    onboardingCompleted: true,
    createdAt: now,
    updatedAt: now,
  });
  starterBatch.set(regularDb.collection("wallets").doc(botUid), {
    userId: botUid,
    balanceW: 1920.0,
    createdAt: now,
    updatedAt: now,
  });
  starterBatch.set(regularDb.collection("parcels").doc(parcelId), {
    ownerId: botUid,
    ownerUsername: "ElenaSky",
    northLat: 45.4362,
    southLat: 45.4322,
    eastLng: 12.3418,
    westLng: 12.3358,
    areaSqMeters: 225000.0,
    locationName: "Venezia San Marco",
    civilizationLevel: 4,
    purchasePriceW: 96.75,
    currentGameValueW: 212.85,
    hourlyIncomeW: 3.45,
    marketplaceStatus: "LISTED",
    lastIncomeCalculatedAt: now,
    createdAt: now,
    updatedAt: now,
  });
  starterBatch.set(regularDb.collection("listings").doc(listingId), {
    parcelId: parcelId,
    sellerId: botUid,
    sellerUsername: "ElenaSky",
    locationName: "Venezia San Marco",
    areaSqMeters: 225000.0,
    civilizationLevel: 4,
    hourlyIncomeW: 3.45,
    askingPriceW: 223.49,
    status: "ACTIVE",
    createdAt: now,
    updatedAt: now,
  });
  starterBatch.set(regularDb.collection("playerProfiles").doc(botUid), {
    uid: botUid,
    username: "ElenaSky",
    avatarUrl: "",
    ownedParcelsCount: 1,
    totalHourlyIncomeW: 3.45,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(starterBatch.commit());

  // Regular player CANNOT overwrite existing bot profile
  await assertFails(
    regularDb.collection("playerProfiles").doc(botUid).update({
      ownedParcelsCount: 99,
      totalHourlyIncomeW: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Regular player CAN atomically buy the bot's active listing (Buy Now)
  const tBuy = new Date(Date.now() - 300);
  const buyBatch = regularDb.batch();
  buyBatch.update(regularDb.collection("listings").doc(listingId), { status: "SOLD", updatedAt: tBuy });
  buyBatch.update(regularDb.collection("parcels").doc(parcelId), {
    ownerId: ALICE_UID,
    ownerUsername: "Alice",
    marketplaceStatus: "NONE",
    purchasePriceW: 223.49,
    updatedAt: tBuy,
  });
  buyBatch.update(regularDb.collection("wallets").doc(ALICE_UID), {
    balanceW: 776.51,
    lastOpListingId: listingId,
    updatedAt: tBuy,
  });
  buyBatch.update(regularDb.collection("wallets").doc(botUid), {
    balanceW: 2143.49,
    lastOpListingId: listingId,
    updatedAt: tBuy,
  });
  buyBatch.update(regularDb.collection("playerProfiles").doc(ALICE_UID), {
    ownedParcelsCount: 1,
    totalHourlyIncomeW: 3.45,
    lastOpListingId: listingId,
    updatedAt: tBuy,
  });
  buyBatch.update(regularDb.collection("playerProfiles").doc(botUid), {
    ownedParcelsCount: 0,
    totalHourlyIncomeW: 0.0,
    lastOpListingId: listingId,
    updatedAt: tBuy,
  });
  buyBatch.set(regularDb.collection("transactions").doc("tx_alice_bot_buy"), {
    userId: ALICE_UID,
    parcelId: parcelId,
    relatedListingId: listingId,
    type: "PARCEL_PURCHASE",
    amountW: -223.49,
    description: "Venezia San Marco",
    createdAt: tBuy,
  });
  buyBatch.set(regularDb.collection("transactions").doc("tx_bot_sale"), {
    userId: botUid,
    parcelId: parcelId,
    relatedListingId: listingId,
    type: "PARCEL_SALE",
    amountW: 223.49,
    description: "Venezia San Marco",
    createdAt: tBuy,
  });
  buyBatch.set(regularDb.collection("notifications").doc("notif_alice_buy"), {
    userId: ALICE_UID,
    type: "PURCHASE_CONFIRMED",
    title: "Territorio acquistato",
    message: "Venezia San Marco (-223.49 W)",
    read: false,
    relatedId: listingId,
    createdAt: tBuy,
    updatedAt: tBuy,
  });
  buyBatch.set(regularDb.collection("notifications").doc("notif_bot_sale"), {
    userId: botUid,
    type: "SALE_CONFIRMED",
    title: "Territorio venduto",
    message: "Venezia San Marco (+223.49 W)",
    read: false,
    relatedId: listingId,
    createdAt: tBuy,
    updatedAt: tBuy,
  });
  await assertSucceeds(buyBatch.commit());
});

