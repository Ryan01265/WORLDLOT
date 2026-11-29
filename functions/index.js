const { onRequest } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue, Timestamp } = require("firebase-admin/firestore");

const app = initializeApp();
const DATABASE_ID = "ai-studio-android-worldlot-0f44d010-3a21-4aea-ac2d-9e2d9a8c4743";
const db = getFirestore(app, DATABASE_ID);
const auth = getAuth(app);

const EARTH_RADIUS_M = 6371008.8;
const DEFAULT_STANDARD_AREA_SQM = 1000000;
const DEFAULT_BASE_PRICE_W = 200;

function computeGeodesicAreaSqM(northLat, southLat, eastLng, westLng) {
  const latN = (northLat * Math.PI) / 180;
  const latS = (southLat * Math.PI) / 180;
  const lngE = (eastLng * Math.PI) / 180;
  const lngW = (westLng * Math.PI) / 180;
  return EARTH_RADIUS_M * EARTH_RADIUS_M * Math.abs(Math.sin(latN) - Math.sin(latS)) * Math.abs(lngE - lngW);
}

function boxesOverlap(a, b) {
  return !(a.eastLng <= b.westLng || b.eastLng <= a.westLng || a.northLat <= b.southLat || b.northLat <= a.southLat);
}

function computeDynamicHourlyIncomeW(areaSqMeters, levelBaseIncomeW, standardAreaSqM, geoMultiplier) {
  const safeStd = Math.max(1000, standardAreaSqM || DEFAULT_STANDARD_AREA_SQM);
  const ratio = Math.min(4.0, Math.max(0.05, areaSqMeters / safeStd));
  const areaScale = Math.min(2.05, Math.max(0.65, 0.65 + ratio * 0.35));
  const zoneFactor = Math.min(4.0, Math.max(0.60, geoMultiplier || 1.0));
  const raw = Math.max(0.1, levelBaseIncomeW || 1.0) * zoneFactor * areaScale;
  return Math.min(1400.0, Math.max(0.50, Number(raw.toFixed(2))));
}

async function authenticate(req) {
  const header = req.headers.authorization || "";
  if (!header.startsWith("Bearer ")) {
    throw new Error("UNAUTHENTICATED");
  }
  const token = header.slice(7);
  return auth.verifyIdToken(token);
}

async function getGameConfig() {
  const settingsSnap = await db.collection("gameSettings").get();
  const settings = {};
  settingsSnap.forEach((doc) => {
    settings[doc.id] = doc.data().value;
  });
  const basePriceW = parseFloat(settings.base_reference_price_w) || DEFAULT_BASE_PRICE_W;
  const standardAreaSqM = parseFloat(settings.standard_parcel_area_sqm) || DEFAULT_STANDARD_AREA_SQM;
  return { basePriceW, standardAreaSqM };
}

async function getLevelConfig(level) {
  const snap = await db.collection("civilizationLevels").doc(String(level)).get();
  if (snap.exists) return snap.data();
  return {
    level,
    upgradeCostW: Math.round(150 * Math.pow(1.35, level - 1)),
    hourlyIncomeW: Number((1.0 * Math.pow(1.28, level - 1)).toFixed(2)),
    valueMultiplier: Number((1 + (level - 1) * 0.45).toFixed(2)),
  };
}

exports.purchaseParcel = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const { northLat, southLat, eastLng, westLng, locationName, geoMultiplier } = req.body || {};

    if (
      typeof northLat !== "number" || typeof southLat !== "number" ||
      typeof eastLng !== "number" || typeof westLng !== "number" ||
      northLat <= southLat || eastLng <= westLng ||
      northLat > 85 || southLat < -85 || eastLng > 180 || westLng < -180
    ) {
      return res.status(400).json({ error: "INVALID_GEOMETRY" });
    }

    const areaSqMeters = computeGeodesicAreaSqM(northLat, southLat, eastLng, westLng);
    if (areaSqMeters < 100 || areaSqMeters > 100_000_000) {
      return res.status(400).json({ error: "INVALID_AREA" });
    }

    const safeGeoMultiplier = typeof geoMultiplier === "number"
      ? Math.min(5.0, Math.max(0.5, geoMultiplier))
      : 1.0;

    const { basePriceW, standardAreaSqM } = await getGameConfig();
    const rawPriceW = (areaSqMeters / standardAreaSqM) * basePriceW * safeGeoMultiplier;
    const priceW = Math.max(1.0, Number(rawPriceW.toFixed(2)));
    const level1 = await getLevelConfig(1);
    const dynamicHourlyIncomeW = computeDynamicHourlyIncomeW(
      areaSqMeters,
      level1.hourlyIncomeW,
      standardAreaSqM,
      safeGeoMultiplier
    );

    const existingParcelsSnap = await db.collection("parcels")
      .where("southLat", "<", northLat)
      .get();

    for (const doc of existingParcelsSnap.docs) {
      const p = doc.data();
      if (boxesOverlap({ northLat, southLat, eastLng, westLng }, p)) {
        return res.status(409).json({ error: "PARCEL_OVERLAP" });
      }
    }

    const parcelRef = db.collection("parcels").doc();
    const walletRef = db.collection("wallets").doc(uid);
    const userRef = db.collection("users").doc(uid);
    const profileRef = db.collection("playerProfiles").doc(uid);
    const txRef = db.collection("transactions").doc();
    const notifRef = db.collection("notifications").doc();
    const now = FieldValue.serverTimestamp();

    await db.runTransaction(async (tx) => {
      const walletSnap = await tx.get(walletRef);
      const userSnap = await tx.get(userRef);
      if (!walletSnap.exists) throw new Error("WALLET_NOT_FOUND");
      const balance = walletSnap.data().balanceW || 0;
      if (balance < priceW) throw new Error("INSUFFICIENT_FUNDS");
      const username = userSnap.exists ? userSnap.data().username : "Player";

      tx.update(walletRef, {
        balanceW: Number((balance - priceW).toFixed(2)),
        updatedAt: now,
      });

      tx.set(parcelRef, {
        ownerId: uid,
        ownerUsername: username,
        northLat,
        southLat,
        eastLng,
        westLng,
        areaSqMeters: Number(areaSqMeters.toFixed(2)),
        locationName: String(locationName || "Terra").slice(0, 100),
        civilizationLevel: 1,
        purchasePriceW: priceW,
        currentGameValueW: priceW,
        hourlyIncomeW: dynamicHourlyIncomeW,
        marketplaceStatus: "NONE",
        lastIncomeCalculatedAt: now,
        createdAt: now,
        updatedAt: now,
      });

      tx.update(profileRef, {
        ownedParcelsCount: FieldValue.increment(1),
        totalHourlyIncomeW: FieldValue.increment(dynamicHourlyIncomeW),
        updatedAt: now,
      });

      tx.set(txRef, {
        userId: uid,
        parcelId: parcelRef.id,
        type: "PARCEL_PURCHASE",
        amountW: -priceW,
        description: `Parcel purchase: ${String(locationName || "Terra").slice(0, 80)}`,
        createdAt: now,
      });

      tx.set(notifRef, {
        userId: uid,
        type: "PURCHASE_CONFIRMED",
        title: "Parcel Acquired",
        message: `${String(locationName || "Terra").slice(0, 80)} (-${priceW} W)`,
        read: false,
        relatedId: parcelRef.id,
        createdAt: now,
        updatedAt: now,
      });
    });

    res.json({ ok: true, parcelId: parcelRef.id, priceW });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});

exports.upgradeParcel = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const { parcelId } = req.body || {};
    if (!parcelId) return res.status(400).json({ error: "MISSING_PARCEL_ID" });

    const parcelRef = db.collection("parcels").doc(parcelId);
    const walletRef = db.collection("wallets").doc(uid);
    const profileRef = db.collection("playerProfiles").doc(uid);
    const txRef = db.collection("transactions").doc();
    const notifRef = db.collection("notifications").doc();
    const now = FieldValue.serverTimestamp();

    const result = await db.runTransaction(async (tx) => {
      const parcelSnap = await tx.get(parcelRef);
      const walletSnap = await tx.get(walletRef);
      if (!parcelSnap.exists) throw new Error("PARCEL_NOT_FOUND");
      const parcel = parcelSnap.data();
      if (parcel.ownerId !== uid) throw new Error("NOT_OWNER");
      if (parcel.civilizationLevel >= 20) throw new Error("MAX_LEVEL");

      const curLevel = parcel.civilizationLevel || 1;
      const nextLevel = curLevel + 1;
      const curCfg = await getLevelConfig(curLevel);
      const nextCfg = await getLevelConfig(nextLevel);
      const costW = nextCfg.upgradeCostW;
      const balance = walletSnap.data().balanceW || 0;
      if (balance < costW) throw new Error("INSUFFICIENT_FUNDS");

      const currentHourly = parcel.hourlyIncomeW || curCfg.hourlyIncomeW || 1.0;
      const curBase = Math.max(0.1, curCfg.hourlyIncomeW || 1.0);
      const ratio = Math.min(8.2, Math.max(0.5, currentHourly / curBase));
      const newIncome = Math.min(1400.0, Math.max(currentHourly + 0.05, Number((nextCfg.hourlyIncomeW * ratio).toFixed(2))));
      const incomeDelta = Number((newIncome - (parcel.hourlyIncomeW || 0)).toFixed(2));
      const newValue = Math.max(parcel.currentGameValueW || 0, Number(((parcel.purchasePriceW || 200) * nextCfg.valueMultiplier).toFixed(2)));

      tx.update(walletRef, {
        balanceW: Number((balance - costW).toFixed(2)),
        updatedAt: now,
      });
      tx.update(parcelRef, {
        civilizationLevel: nextLevel,
        hourlyIncomeW: newIncome,
        currentGameValueW: newValue,
        updatedAt: now,
      });
      tx.update(profileRef, {
        totalHourlyIncomeW: FieldValue.increment(incomeDelta),
        updatedAt: now,
      });
      tx.set(txRef, {
        userId: uid,
        parcelId,
        type: "UPGRADE_EXPENSE",
        amountW: -costW,
        description: `Civilization Lv.${nextLevel}: ${parcel.locationName}`,
        createdAt: now,
      });
      tx.set(notifRef, {
        userId: uid,
        type: "UPGRADE_COMPLETED",
        title: `Civilization Level ${nextLevel}`,
        message: `${parcel.locationName} upgraded (-${costW} W)`,
        read: false,
        relatedId: parcelId,
        createdAt: now,
        updatedAt: now,
      });
      return { nextLevel, costW, newIncome };
    });

    res.json({ ok: true, ...result });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});

exports.claimPassiveIncome = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const serverNow = Timestamp.now();

    const parcelsSnap = await db.collection("parcels").where("ownerId", "==", uid).get();
    if (parcelsSnap.empty) return res.json({ ok: true, claimedW: 0 });

    const walletRef = db.collection("wallets").doc(uid);
    const txRef = db.collection("transactions").doc();
    const notifRef = db.collection("notifications").doc();

    const claimedW = await db.runTransaction(async (tx) => {
      const walletSnap = await tx.get(walletRef);
      if (!walletSnap.exists) throw new Error("WALLET_NOT_FOUND");
      let totalAccrued = 0;

      for (const doc of parcelsSnap.docs) {
        const snap = await tx.get(doc.ref);
        const p = snap.data();
        if (p.ownerId !== uid) continue;
        const lastTs = p.lastIncomeCalculatedAt || p.createdAt || serverNow;
        const elapsedMs = Math.max(0, serverNow.toMillis() - lastTs.toMillis());
        const elapsedHours = elapsedMs / 3600000;
        const accrued = elapsedHours * (p.hourlyIncomeW || 0);
        if (accrued >= 0.01) {
          totalAccrued += accrued;
          tx.update(doc.ref, {
            lastIncomeCalculatedAt: serverNow,
            updatedAt: serverNow,
          });
        }
      }

      totalAccrued = Number(totalAccrued.toFixed(2));
      if (totalAccrued <= 0) return 0;

      tx.update(walletRef, {
        balanceW: Number(((walletSnap.data().balanceW || 0) + totalAccrued).toFixed(2)),
        updatedAt: serverNow,
      });
      tx.set(txRef, {
        userId: uid,
        type: "PASSIVE_INCOME",
        amountW: totalAccrued,
        description: "Passive hourly income claim",
        createdAt: serverNow,
      });
      tx.set(notifRef, {
        userId: uid,
        type: "PASSIVE_INCOME",
        title: "Passive Income Credited",
        message: `+${totalAccrued} W`,
        read: false,
        createdAt: serverNow,
        updatedAt: serverNow,
      });
      return totalAccrued;
    });

    res.json({ ok: true, claimedW });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});

exports.createListing = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const { parcelId, askingPriceW } = req.body || {};
    if (!parcelId || typeof askingPriceW !== "number" || askingPriceW <= 0) {
      return res.status(400).json({ error: "INVALID_LISTING" });
    }

    const parcelRef = db.collection("parcels").doc(parcelId);
    const listingRef = db.collection("listings").doc();
    const now = FieldValue.serverTimestamp();

    await db.runTransaction(async (tx) => {
      const pSnap = await tx.get(parcelRef);
      if (!pSnap.exists) throw new Error("PARCEL_NOT_FOUND");
      const p = pSnap.data();
      if (p.ownerId !== uid) throw new Error("NOT_OWNER");
      if (p.marketplaceStatus === "LISTED") throw new Error("ALREADY_LISTED");

      tx.update(parcelRef, { marketplaceStatus: "LISTED", updatedAt: now });
      tx.set(listingRef, {
        parcelId,
        sellerId: uid,
        sellerUsername: p.ownerUsername || "Player",
        locationName: p.locationName,
        areaSqMeters: p.areaSqMeters,
        civilizationLevel: p.civilizationLevel,
        hourlyIncomeW: p.hourlyIncomeW,
        askingPriceW: Number(askingPriceW.toFixed(2)),
        status: "ACTIVE",
        createdAt: now,
        updatedAt: now,
      });
    });

    res.json({ ok: true, listingId: listingRef.id });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});

exports.cancelListing = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const { listingId } = req.body || {};
    if (!listingId) return res.status(400).json({ error: "MISSING_LISTING_ID" });

    const listingRef = db.collection("listings").doc(listingId);
    const now = FieldValue.serverTimestamp();

    await db.runTransaction(async (tx) => {
      const lSnap = await tx.get(listingRef);
      if (!lSnap.exists) throw new Error("LISTING_NOT_FOUND");
      const l = lSnap.data();
      if (l.sellerId !== uid) throw new Error("NOT_SELLER");
      if (l.status !== "ACTIVE") throw new Error("NOT_ACTIVE");

      const parcelRef = db.collection("parcels").doc(l.parcelId);
      tx.update(listingRef, { status: "CANCELLED", updatedAt: now });
      tx.update(parcelRef, { marketplaceStatus: "NONE", updatedAt: now });
    });

    res.json({ ok: true });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});

exports.submitOffer = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const { listingId, offeredPriceW } = req.body || {};
    if (!listingId || typeof offeredPriceW !== "number" || offeredPriceW <= 0) {
      return res.status(400).json({ error: "INVALID_OFFER" });
    }

    const listingRef = db.collection("listings").doc(listingId);
    const buyerWalletRef = db.collection("wallets").doc(uid);
    const buyerUserRef = db.collection("users").doc(uid);
    const offerRef = db.collection("offers").doc();
    const notifRef = db.collection("notifications").doc();
    const now = FieldValue.serverTimestamp();

    await db.runTransaction(async (tx) => {
      const lSnap = await tx.get(listingRef);
      const wSnap = await tx.get(buyerWalletRef);
      const uSnap = await tx.get(buyerUserRef);
      if (!lSnap.exists) throw new Error("LISTING_NOT_FOUND");
      const l = lSnap.data();
      if (l.status !== "ACTIVE") throw new Error("LISTING_INACTIVE");
      if (l.sellerId === uid) throw new Error("CANNOT_OFFER_OWN");
      if (!wSnap.exists || (wSnap.data().balanceW || 0) < offeredPriceW) {
        throw new Error("INSUFFICIENT_FUNDS");
      }
      const buyerName = uSnap.exists ? uSnap.data().username : "Player";

      tx.set(offerRef, {
        listingId,
        parcelId: l.parcelId,
        sellerId: l.sellerId,
        buyerId: uid,
        buyerUsername: buyerName,
        offeredPriceW: Number(offeredPriceW.toFixed(2)),
        status: "PENDING",
        createdAt: now,
        updatedAt: now,
      });

      tx.set(notifRef, {
        userId: l.sellerId,
        type: "NEW_OFFER",
        title: "New Marketplace Offer",
        message: `${buyerName}: ${offeredPriceW} W (${l.locationName})`,
        read: false,
        relatedId: offerRef.id,
        createdAt: now,
        updatedAt: now,
      });
    });

    res.json({ ok: true, offerId: offerRef.id });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});

exports.respondToOffer = onRequest({ cors: true }, async (req, res) => {
  try {
    if (req.method !== "POST") return res.status(405).json({ error: "METHOD_NOT_ALLOWED" });
    const decoded = await authenticate(req);
    const uid = decoded.uid;
    const { offerId, action, counterPriceW } = req.body || {};
    if (!offerId || !["ACCEPT", "REJECT", "COUNTER"].includes(action)) {
      return res.status(400).json({ error: "INVALID_ACTION" });
    }

    const offerRef = db.collection("offers").doc(offerId);
    const now = FieldValue.serverTimestamp();

    await db.runTransaction(async (tx) => {
      const oSnap = await tx.get(offerRef);
      if (!oSnap.exists) throw new Error("OFFER_NOT_FOUND");
      const o = oSnap.data();

      if (action === "REJECT") {
        if (o.sellerId !== uid && o.buyerId !== uid) throw new Error("FORBIDDEN");
        if (!["PENDING", "COUNTERED"].includes(o.status)) throw new Error("TERMINAL_OFFER");
        tx.update(offerRef, { status: "REJECTED", updatedAt: now });
        const targetUid = uid === o.sellerId ? o.buyerId : o.sellerId;
        tx.set(db.collection("notifications").doc(), {
          userId: targetUid,
          type: "OFFER_REJECTED",
          title: "Offer Rejected",
          message: `Offer for parcel ${o.parcelId} was rejected.`,
          read: false,
          relatedId: offerId,
          createdAt: now,
          updatedAt: now,
        });
        return;
      }

      if (action === "COUNTER") {
        if (o.sellerId !== uid) throw new Error("NOT_SELLER");
        if (o.status !== "PENDING") throw new Error("INVALID_STATE");
        if (typeof counterPriceW !== "number" || counterPriceW <= 0) throw new Error("INVALID_COUNTER");
        tx.update(offerRef, {
          status: "COUNTERED",
          counterPriceW: Number(counterPriceW.toFixed(2)),
          updatedAt: now,
        });
        tx.set(db.collection("notifications").doc(), {
          userId: o.buyerId,
          type: "COUNTEROFFER",
          title: "Counteroffer Received",
          message: `New counteroffer: ${counterPriceW} W`,
          read: false,
          relatedId: offerId,
          createdAt: now,
          updatedAt: now,
        });
        return;
      }

      // ACCEPT: Seller accepts PENDING offer, or Buyer accepts COUNTERED offer
      const canAccept =
        (o.status === "PENDING" && o.sellerId === uid) ||
        (o.status === "COUNTERED" && o.buyerId === uid);
      if (!canAccept) throw new Error("FORBIDDEN_ACCEPT");

      const agreedPrice = o.status === "COUNTERED" ? o.counterPriceW : o.offeredPriceW;
      const listingRef = db.collection("listings").doc(o.listingId);
      const parcelRef = db.collection("parcels").doc(o.parcelId);
      const buyerWalletRef = db.collection("wallets").doc(o.buyerId);
      const sellerWalletRef = db.collection("wallets").doc(o.sellerId);
      const buyerProfileRef = db.collection("playerProfiles").doc(o.buyerId);
      const sellerProfileRef = db.collection("playerProfiles").doc(o.sellerId);

      const [lSnap, pSnap, bwSnap, swSnap] = await Promise.all([
        tx.get(listingRef),
        tx.get(parcelRef),
        tx.get(buyerWalletRef),
        tx.get(sellerWalletRef),
      ]);

      if (!lSnap.exists || lSnap.data().status !== "ACTIVE") throw new Error("LISTING_INACTIVE");
      if (!pSnap.exists || pSnap.data().ownerId !== o.sellerId) throw new Error("OWNERSHIP_CHANGED");
      const parcel = pSnap.data();
      const buyerBalance = bwSnap.exists ? bwSnap.data().balanceW || 0 : 0;
      const sellerBalance = swSnap.exists ? swSnap.data().balanceW || 0 : 0;
      if (buyerBalance < agreedPrice) throw new Error("BUYER_INSUFFICIENT_FUNDS");

      tx.update(buyerWalletRef, {
        balanceW: Number((buyerBalance - agreedPrice).toFixed(2)),
        updatedAt: now,
      });
      tx.update(sellerWalletRef, {
        balanceW: Number((sellerBalance + agreedPrice).toFixed(2)),
        updatedAt: now,
      });
      // Preserve civilizationLevel on ownership transfer!
      tx.update(parcelRef, {
        ownerId: o.buyerId,
        ownerUsername: o.buyerUsername,
        marketplaceStatus: "NONE",
        purchasePriceW: agreedPrice,
        updatedAt: now,
      });
      tx.update(listingRef, { status: "SOLD", updatedAt: now });
      tx.update(offerRef, { status: "ACCEPTED", updatedAt: now });

      const incomeW = parcel.hourlyIncomeW || 0;
      tx.update(buyerProfileRef, {
        ownedParcelsCount: FieldValue.increment(1),
        totalHourlyIncomeW: FieldValue.increment(incomeW),
        updatedAt: now,
      });
      tx.update(sellerProfileRef, {
        ownedParcelsCount: FieldValue.increment(-1),
        totalHourlyIncomeW: FieldValue.increment(-incomeW),
        updatedAt: now,
      });

      tx.set(db.collection("transactions").doc(), {
        userId: o.buyerId,
        parcelId: o.parcelId,
        type: "PARCEL_PURCHASE",
        amountW: -agreedPrice,
        description: `Marketplace purchase: ${parcel.locationName}`,
        createdAt: now,
      });
      tx.set(db.collection("transactions").doc(), {
        userId: o.sellerId,
        parcelId: o.parcelId,
        type: "PARCEL_SALE",
        amountW: agreedPrice,
        description: `Marketplace sale: ${parcel.locationName}`,
        createdAt: now,
      });

      tx.set(db.collection("notifications").doc(), {
        userId: o.buyerId,
        type: "OFFER_ACCEPTED",
        title: "Parcel Purchased",
        message: `${parcel.locationName} (${agreedPrice} W)`,
        read: false,
        relatedId: o.parcelId,
        createdAt: now,
        updatedAt: now,
      });
      tx.set(db.collection("notifications").doc(), {
        userId: o.sellerId,
        type: "SALE_CONFIRMED",
        title: "Parcel Sold",
        message: `${parcel.locationName} (+${agreedPrice} W)`,
        read: false,
        relatedId: o.parcelId,
        createdAt: now,
        updatedAt: now,
      });
    });

    res.json({ ok: true });
  } catch (err) {
    res.status(err.message === "UNAUTHENTICATED" ? 401 : 400).json({ error: err.message });
  }
});
