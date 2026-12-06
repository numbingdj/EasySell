const { getDb, getAdmin } = require('../utils/firebaseAdmin');
const { ORDER_STATUS, BUCKET_STATUS } = require('../constants/paymentStatuses');
const { buildError } = require('../constants/paymentErrors');
const {
  selectEligibleBucketsForOrderTx,
  reserveBucketAmountTx,
  computeAvailable,
  computeAvailablePaise,
} = require('./bucketAllocatorService');
const { allocateSuffixTx, reserveSuffixTx, pickRandomAvailableSuffix } = require('./suffixEngineService');
const { runWithRetry } = require('./transactionRetry');
const { sendAlert } = require('./fcmAlertService');
const { toPaise, fromPaise, isPositiveFiniteRupees } = require('../utils/money');
const { runThrottledExpirySweep } = require('./orderExpiryService');
const { emitMetric } = require('../utils/telemetry');

function buildUpiDeepLink(vendorUpiId, amount, orderId) {
  return `upi://pay?pa=${encodeURIComponent(vendorUpiId)}&am=${Number(amount).toFixed(2)}&tn=${encodeURIComponent(`Order-${orderId}`)}&cu=INR`;
}

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function isSuffixCollision(error) {
  const msg = String(error?.message || '').toLowerCase();
  return msg.includes('already exists') || msg.includes('suffix');
}

function isReadinessRetryable(code) {
  return [
    'NO_BUCKET_AVAILABLE',
    'ORDER_TOO_LARGE_FOR_BUCKETS',
    'SUFFIX_POOL_EXHAUSTED',
    'TRANSACTION_RETRY_EXHAUSTED',
    'ORDER_CREATE_ATOMICITY_FAILED',
  ].includes(String(code || '').trim().toUpperCase());
}

/**
 * Non-transactional readiness check to avoid Firestore transaction lock contention.
 */
async function getPaymentReadiness({ orderAmount, storeHandle }) {
  const amount = Number(orderAmount);
  const normalizedStoreHandle = String(storeHandle || '').trim().toLowerCase();

  if (!normalizedStoreHandle) {
    return {
      ready: false,
      retryable: false,
      code: 'STORE_SCOPE_REQUIRED',
      message: 'Store context is required for payment readiness.',
      storeHandle: '',
      orderAmount: Number.isFinite(amount) ? amount : 0,
    };
  }

  if (!isPositiveFiniteRupees(amount)) {
    return {
      ready: false,
      retryable: false,
      code: 'INVALID_INPUT',
      message: 'Finite positive orderAmount is required for payment readiness.',
      storeHandle: normalizedStoreHandle,
      orderAmount: Number.isFinite(amount) ? amount : 0,
    };
  }

  try {
    const db = getDb();
    const orderPaise = toPaise(amount);
    const snap = await db.collection('buckets')
      .where('storeHandle', '==', normalizedStoreHandle)
      .where('status', '==', BUCKET_STATUS.ACTIVE)
      .get();

    if (snap.empty) {
      throw buildError('NO_BUCKET_AVAILABLE');
    }

    const eligible = snap.docs
      .map((d) => ({ bucketId: d.id, ...d.data() }))
      .map((b) => ({
        ...b,
        availablePaise: computeAvailablePaise(b),
        availableAmount: computeAvailable(b),
      }))
      .filter((b) => b.availablePaise >= orderPaise)
      .sort((a, b) => {
        const p = Number(a.priority || 9999) - Number(b.priority || 9999);
        if (p !== 0) return p;
        return b.availablePaise - a.availablePaise;
      });

    if (!eligible.length) {
      throw buildError('ORDER_TOO_LARGE_FOR_BUCKETS');
    }

    for (const candidate of eligible) {
      // eslint-disable-next-line no-await-in-loop
      const suffixSnap = await db.collection('suffixIndex')
        .where('bucketId', '==', candidate.bucketId)
        .get();
      const used = new Set();
      suffixSnap.docs.forEach((doc) => {
        const value = Number(doc.data().suffix);
        if (value >= 1 && value <= 98) used.add(value);
      });
      const estimatedSuffix = pickRandomAvailableSuffix(used);
      if (estimatedSuffix) {
        return {
          ready: true,
          retryable: false,
          code: null,
          message: 'Payment route is ready.',
          storeHandle: normalizedStoreHandle,
          orderAmount: fromPaise(orderPaise),
          bucketId: candidate.bucketId,
          availableAmount: candidate.availableAmount,
          estimatedSuffix,
        };
      }
    }

    throw buildError('SUFFIX_POOL_EXHAUSTED');
  } catch (error) {
    const code = String(error?.code || 'ORDER_CREATE_ATOMICITY_FAILED');
    const message = String(error?.message || 'Payment route is currently unavailable.');

    return {
      ready: false,
      retryable: isReadinessRetryable(code),
      code,
      message,
      storeHandle: normalizedStoreHandle,
      orderAmount: fromPaise(toPaise(amount)),
    };
  }
}

async function createOrder({ buyerId, orderAmount, storeHandle, nestedOrderId = null, catalogueId = null }) {
  const startedAt = Date.now();
  const db = getDb();
  const admin = getAdmin();
  const normalizedBuyerId = String(buyerId || '').trim();
  const normalizedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  const amount = Number(orderAmount);

  if (!normalizedBuyerId || !isPositiveFiniteRupees(amount)) {
    throw buildError('INVALID_INPUT', { message: 'buyerId and finite positive orderAmount are required.' });
  }

  // Round to whole rupees for suffix collision immunity (e.g. 100 + 0.01..0.98)
  const baseOrderAmount = Math.max(1, Math.round(amount));

  const attemptCreateOrder = async () => {
    const maxSuffixCollisionRetries = 3;
    let result = null;

    for (let attempt = 1; attempt <= maxSuffixCollisionRetries; attempt += 1) {
      try {
        // eslint-disable-next-line no-await-in-loop
        result = await runWithRetry(() => db.runTransaction(async (tx) => {
          const candidates = await selectEligibleBucketsForOrderTx(
            tx,
            baseOrderAmount,
            normalizedStoreHandle || null
          );

          let chosenBucket = null;
          let chosenSuffix = null;

          for (const candidate of candidates) {
            try {
              // eslint-disable-next-line no-await-in-loop
              const suffix = await allocateSuffixTx(tx, candidate.bucketId);
              chosenBucket = candidate;
              chosenSuffix = suffix;
              break;
            } catch (err) {
              if (err?.code === 'SUFFIX_POOL_EXHAUSTED') {
                continue;
              }
              throw err;
            }
          }

          if (!chosenBucket || !chosenSuffix) {
            throw buildError('SUFFIX_POOL_EXHAUSTED');
          }

          const uniquePayableAmount = fromPaise(toPaise(baseOrderAmount) + chosenSuffix);
          const orderRef = db.collection('orders').doc();
          const now = admin.firestore.Timestamp.now();
          const expiresAt = admin.firestore.Timestamp.fromMillis(now.toMillis() + (15 * 60 * 1000));

          const orderDoc = {
            buyerId: normalizedBuyerId,
            bucketId: chosenBucket.bucketId,
            storeHandle: normalizedStoreHandle || chosenBucket.storeHandle || '',
            vendorUpiSnapshot: chosenBucket.vendorUpiId || '',
            qrImageSnapshot: chosenBucket.qrImageUrl || '',
            orderAmount: baseOrderAmount,
            uniquePayableAmount,
            paiseSuffix: chosenSuffix,
            utrNumber: null,
            paymentProofUrl: null,
            paymentStatus: ORDER_STATUS.PENDING,
            nestedOrderId: nestedOrderId || null,
            catalogueId: catalogueId || null,
            expiresAt,
            createdAt: now,
            updatedAt: now,
            cancelledAt: null,
            utrCorrected: false,
          };

          reserveBucketAmountTx(tx, chosenBucket, baseOrderAmount);
          tx.set(orderRef, orderDoc);
          reserveSuffixTx(tx, chosenBucket.bucketId, chosenSuffix, orderRef.id);

          return {
            orderId: orderRef.id,
            uniquePayableAmount,
            qrImageUrl: orderDoc.qrImageSnapshot,
            upiDeepLink: buildUpiDeepLink(orderDoc.vendorUpiSnapshot, uniquePayableAmount, orderRef.id),
            expiresAt: expiresAt.toMillis(),
          };
        }));

        break;
      } catch (txError) {
        if (!isSuffixCollision(txError) || attempt >= maxSuffixCollisionRetries) {
          throw txError;
        }
        // eslint-disable-next-line no-await-in-loop
        await wait(30 * attempt);
      }
    }

    if (!result) {
      throw buildError('SUFFIX_COLLISION_RETRY_FAILED');
    }

    return result;
  };

  try {
    let result;
    try {
      result = await attemptCreateOrder();
    } catch (initialError) {
      const code = String(initialError?.code || '');
      const recoverableViaSweep = [
        'NO_BUCKET_AVAILABLE',
        'ORDER_TOO_LARGE_FOR_BUCKETS',
        'SUFFIX_POOL_EXHAUSTED',
      ].includes(code);
      if (!recoverableViaSweep) throw initialError;

      const sweep = await runThrottledExpirySweep(60_000).catch(() => ({ expired: 0 }));
      if (!sweep || sweep.expired <= 0) {
        throw initialError;
      }
      emitMetric('payment.expiry_sweep.expired', sweep.expired, { source: 'opportunistic' });
      result = await attemptCreateOrder();
    }

    emitMetric('orders.created', 1, { outcome: 'success' });
    emitMetric('orders.duration_ms', Date.now() - startedAt, { outcome: 'success' });
    return result;
  } catch (error) {
    emitMetric('orders.created', 1, { outcome: String(error?.code || 'error').toLowerCase() });
    emitMetric('orders.duration_ms', Date.now() - startedAt, { outcome: 'error' });
    if (error.code === 'NO_BUCKET_AVAILABLE' || error.code === 'ORDER_TOO_LARGE_FOR_BUCKETS') {
      try {
        await sendAlert({
          storeHandle: normalizedStoreHandle,
          alertType: 'NO_BUCKET_AVAILABLE',
          title: 'No bucket available',
          body: 'Unable to allocate bucket for incoming order.',
        });
      } catch (e) {
        // Non-blocking.
      }
    }

    if (error.code === 'SUFFIX_POOL_EXHAUSTED') {
      try {
        await sendAlert({
          storeHandle: normalizedStoreHandle,
          alertType: 'SUFFIX_POOL_EXHAUSTED',
          title: 'Suffix pool exhausted',
          body: 'All suffix slots are occupied for active buckets.',
        });
      } catch (e) {
        // Non-blocking.
      }
    }

    if (isSuffixCollision(error)) {
      throw buildError('SUFFIX_COLLISION_RETRY_FAILED', { details: String(error.message || error) });
    }

    if (error.code && error.httpStatus) throw error;
    throw buildError('ORDER_CREATE_ATOMICITY_FAILED', { details: String(error.message || error) });
  }
}

async function getOrderStatus(orderId, buyerId) {
  const db = getDb();
  const ref = db.collection('orders').doc(orderId);
  const snap = await ref.get();
  if (!snap.exists) throw buildError('ORDER_NOT_FOUND');

  const order = snap.data() || {};
  if (buyerId && order.buyerId !== buyerId) {
    throw buildError('FORBIDDEN');
  }

  return {
    paymentStatus: order.paymentStatus,
    utrNumber: order.utrNumber || null,
    paymentProofUrl: order.paymentProofUrl || null,
    expiresAt: order.expiresAt?.toMillis ? order.expiresAt.toMillis() : null,
    cancelledAt: order.cancelledAt?.toMillis ? order.cancelledAt.toMillis() : null,
  };
}

module.exports = {
  createOrder,
  getOrderStatus,
  getPaymentReadiness,
};
