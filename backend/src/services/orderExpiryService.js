const config = require('../config/env');
const { getDb, getAdmin } = require('../utils/firebaseAdmin');
const { ORDER_STATUS } = require('../constants/paymentStatuses');
const { suffixToDocId } = require('./suffixEngineService');
const { runWithRetry } = require('./transactionRetry');
const { toPaise, fromPaise } = require('../utils/money');

let activeSweepPromise = null;
let intervalHandle = null;
let lastSweepFinishedAtMs = 0;

async function expireOrder(orderId) {
  const db = getDb();
  const admin = getAdmin();

  await runWithRetry(() => db.runTransaction(async (tx) => {
    const orderRef = db.collection('orders').doc(orderId);
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) return;

    const order = orderSnap.data() || {};
    if (order.paymentStatus !== ORDER_STATUS.PENDING) return;

    const bucketId = order.bucketId;
    const orderPaise = toPaise(Number(order.orderAmount || 0));
    const suffix = Number(order.paiseSuffix || 0);

    if (bucketId) {
      const bucketRef = db.collection('buckets').doc(bucketId);
      const bucketSnap = await tx.get(bucketRef);
      if (bucketSnap.exists) {
        const bucket = bucketSnap.data() || {};
        const nextReservedPaise = Math.max(0, toPaise(Number(bucket.reservedAmount || 0)) - orderPaise);
        tx.update(bucketRef, {
          reservedAmount: fromPaise(nextReservedPaise),
          updatedAt: admin.firestore.Timestamp.now(),
        });
      }
    }

    if (bucketId && suffix >= 1) {
      const suffixRef = db.collection('suffixIndex').doc(suffixToDocId(bucketId, suffix));
      tx.delete(suffixRef);
    }

    tx.update(orderRef, {
      paymentStatus: ORDER_STATUS.EXPIRED,
      expiredAt: admin.firestore.Timestamp.now(),
      updatedAt: admin.firestore.Timestamp.now(),
    });
  }));
}

async function runExpirySweep() {
  if (activeSweepPromise) {
    return activeSweepPromise;
  }

  activeSweepPromise = (async () => {
    const db = getDb();
    const admin = getAdmin();
    const nowTs = admin.firestore.Timestamp.now();
    const batchSize = 500;

    const snap = await db.collection('orders')
      .where('paymentStatus', '==', ORDER_STATUS.PENDING)
      .where('expiresAt', '<=', nowTs)
      .limit(batchSize)
      .get();

    if (snap.empty) {
      lastSweepFinishedAtMs = Date.now();
      return { skipped: false, scanned: 0, expired: 0, failed: 0 };
    }

    let expired = 0;
    let failed = 0;
    for (const doc of snap.docs) {
      try {
        // eslint-disable-next-line no-await-in-loop
        await expireOrder(doc.id);
        expired += 1;
      } catch (error) {
        failed += 1;
        console.error('Expiry sweep failed for order', doc.id, error.message || error);
      }
    }

    lastSweepFinishedAtMs = Date.now();
    return { skipped: false, scanned: snap.docs.length, expired, failed };
  })().finally(() => {
    activeSweepPromise = null;
  });

  return activeSweepPromise;
}

async function runThrottledExpirySweep(minIntervalMs = 60_000) {
  if (activeSweepPromise) {
    return activeSweepPromise;
  }
  if (Date.now() - lastSweepFinishedAtMs < minIntervalMs) {
    return { skipped: true, scanned: 0, expired: 0, failed: 0 };
  }
  return runExpirySweep();
}

function resetSweepThrottle() {
  lastSweepFinishedAtMs = 0;
}

function startOrderExpiryJob() {
  if (intervalHandle) return;
  const intervalMs = config.expiryWorker.intervalMs;

  runExpirySweep().catch((error) => {
    console.error('Initial order expiry sweep failed:', error.message || error);
  });

  intervalHandle = setInterval(() => {
    runExpirySweep().catch((error) => {
      console.error('Order expiry sweep failed:', error.message || error);
    });
  }, intervalMs);

  if (typeof intervalHandle.unref === 'function') {
    intervalHandle.unref();
  }
}

async function stopOrderExpiryJob() {
  if (intervalHandle) {
    clearInterval(intervalHandle);
    intervalHandle = null;
  }
  if (activeSweepPromise) {
    await activeSweepPromise;
  }
}

module.exports = {
  startOrderExpiryJob,
  stopOrderExpiryJob,
  runExpirySweep,
  runThrottledExpirySweep,
  resetSweepThrottle,
  expireOrder,
};
