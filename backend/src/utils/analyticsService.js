const { getAdmin, getDb } = require('./firebaseAdmin');

const STORE_HANDLE_REGEX = /^[a-z0-9][a-z0-9-_]{1,38}[a-z0-9]$/;

function sanitizeStoreHandle(storeHandle) {
  const normalized = String(storeHandle || '').trim().toLowerCase();
  if (!STORE_HANDLE_REGEX.test(normalized)) {
    throw new Error('Invalid storeHandle');
  }
  return normalized;
}

function getTodayStr() {
  return new Date().toISOString().split('T')[0];
}

exports.trackVisit = async (rawHandle) => {
  const storeHandle = sanitizeStoreHandle(rawHandle);
  const admin = getAdmin();
  const db = getDb();
  const today = getTodayStr();
  const ref = db.collection('analytics').doc(storeHandle).collection('daily').doc(today);

  await db.runTransaction(async (transaction) => {
    const doc = await transaction.get(ref);
    if (!doc.exists) {
      transaction.set(ref, { visits: 1, date: today });
    } else {
      transaction.update(ref, { visits: admin.firestore.FieldValue.increment(1) });
    }
  });
};

exports.trackOrder = async (rawHandle, orderData) => {
  const storeHandle = sanitizeStoreHandle(rawHandle);
  const admin = getAdmin();
  const db = getDb();
  const today = getTodayStr();
  const gmv = Number(orderData?.gmv);
  if (!Number.isFinite(gmv) || gmv < 0) {
    throw new Error('Invalid gmv');
  }

  const dailyRef = db.collection('analytics').doc(storeHandle).collection('daily').doc(today);
  await db.runTransaction(async (transaction) => {
    const doc = await transaction.get(dailyRef);
    if (!doc.exists) {
      transaction.set(dailyRef, { orders: 1, gmv, date: today, visits: 0 });
    } else {
      transaction.update(dailyRef, {
        orders: admin.firestore.FieldValue.increment(1),
        gmv: admin.firestore.FieldValue.increment(gmv),
      });
    }
  });

  const storeAnalyticsRef = db.collection('analytics').doc(storeHandle);
  await storeAnalyticsRef.set(
    {
      totalOrders: admin.firestore.FieldValue.increment(1),
      totalGMV: admin.firestore.FieldValue.increment(gmv),
    },
    { merge: true }
  );

  if (orderData?.buyerEmail) {
    const sanitizedEmail = String(orderData.buyerEmail).trim().toLowerCase().replace(/[\.#$\[\]/]/g, '_');
    const buyerRef = db.collection('analytics').doc(storeHandle).collection('topBuyers').doc(sanitizedEmail);

    await db.runTransaction(async (tx) => {
      const buyerDoc = await tx.get(buyerRef);
      if (!buyerDoc.exists) {
        tx.set(buyerRef, {
          name: orderData.buyerName || 'Unknown',
          email: orderData.buyerEmail,
          ltv: gmv,
          orderCount: 1,
          lastOrderDate: admin.firestore.FieldValue.serverTimestamp(),
        });
      } else {
        tx.update(buyerRef, {
          ltv: admin.firestore.FieldValue.increment(gmv),
          orderCount: admin.firestore.FieldValue.increment(1),
          lastOrderDate: admin.firestore.FieldValue.serverTimestamp(),
        });
      }
    });
  }

  if (Array.isArray(orderData?.items) && orderData.items.length > 0) {
    const validItems = orderData.items.filter((i) => i && i.id);
    const chunkSize = 400;
    for (let i = 0; i < validItems.length; i += chunkSize) {
      const batch = db.batch();
      validItems.slice(i, i + chunkSize).forEach((item) => {
        const qty = Number(item.qty || 1);
        const price = Number(item.price || 0);
        const productRef = db.collection('analytics').doc(storeHandle).collection('topProducts').doc(String(item.id));
        batch.set(
          productRef,
          {
            name: item.name || 'Unknown Product',
            soldCount: admin.firestore.FieldValue.increment(Number.isFinite(qty) ? qty : 1),
            revenueGenerated: admin.firestore.FieldValue.increment(
              (Number.isFinite(qty) ? qty : 1) * (Number.isFinite(price) ? price : 0)
            ),
          },
          { merge: true }
        );
      });
      // eslint-disable-next-line no-await-in-loop
      await batch.commit();
    }
  }
};

exports.trackAbandonedCart = async (rawHandle, cartValue) => {
  const storeHandle = sanitizeStoreHandle(rawHandle);
  const value = Number(cartValue);
  if (!Number.isFinite(value) || value < 0) {
    throw new Error('Invalid cartValue');
  }

  const admin = getAdmin();
  const db = getDb();
  const today = getTodayStr();
  const dailyRef = db.collection('analytics').doc(storeHandle).collection('daily').doc(today);
  await dailyRef.set(
    {
      abandonedCarts: admin.firestore.FieldValue.increment(1),
      abandonedValue: admin.firestore.FieldValue.increment(value),
    },
    { merge: true }
  );
};
