const config = require('../config/env');
const { getDb, getAdmin } = require('../utils/firebaseAdmin');
const { ORDER_STATUS } = require('../constants/paymentStatuses');
const { buildError } = require('../constants/paymentErrors');
const { runWithRetry } = require('./transactionRetry');
const { sendAlways } = require('./fcmAlertService');
const { emitMetric } = require('../utils/telemetry');

const UTR_REGEX = /^\d{12}$/;

function validatePaymentProofUrl(paymentProofUrl) {
  const value = String(paymentProofUrl || '').trim();
  if (!value) {
    throw buildError('INVALID_INPUT', { message: 'payment screenshot is required.' });
  }

  let parsed;
  try {
    parsed = new URL(value);
  } catch (e) {
    throw buildError('INVALID_INPUT', { message: 'paymentProofUrl must be a valid HTTPS URL.' });
  }

  if (parsed.protocol !== 'https:') {
    throw buildError('INVALID_INPUT', { message: 'paymentProofUrl must use HTTPS.' });
  }

  const allowedPrefixes = [
    config.cloudinary.allowedProofHostPrefix,
    'https://firebasestorage.googleapis.com/',
  ].filter(Boolean);

  if (config.cloudinary.cloudName) {
    allowedPrefixes.push(`https://res.cloudinary.com/${config.cloudinary.cloudName}/`);
  }

  const matchesAllowed = allowedPrefixes.some((prefix) => value.startsWith(prefix));
  if (!matchesAllowed) {
    throw buildError('INVALID_INPUT', {
      message: 'paymentProofUrl must be hosted on an approved media domain.',
    });
  }

  return value;
}

function validateUtr(utrNumber) {
  if (!UTR_REGEX.test(String(utrNumber || ''))) {
    throw buildError('INVALID_INPUT', { message: 'utrNumber must be exactly 12 numeric digits.' });
  }
}

async function submitUtr(orderId, buyerId, utrNumber, paymentProofUrl = null) {
  const db = getDb();
  const admin = getAdmin();
  const normalizedUtr = String(utrNumber || '').trim();
  const normalizedProofUrl = validatePaymentProofUrl(paymentProofUrl);
  validateUtr(normalizedUtr);

  let idempotentReplay = false;
  let replayProofUrl = normalizedProofUrl;

  await runWithRetry(() => db.runTransaction(async (tx) => {
    const orderRef = db.collection('orders').doc(orderId);
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) throw buildError('ORDER_NOT_FOUND');

    const order = orderSnap.data() || {};
    if (order.buyerId !== buyerId) throw buildError('FORBIDDEN');

    if (![ORDER_STATUS.PENDING, ORDER_STATUS.UTR_SUBMITTED].includes(order.paymentStatus)) {
      throw buildError('ORDER_STATUS_INVALID_FOR_UTR');
    }

    const now = admin.firestore.Timestamp.now();
    const expiresAtMs = order.expiresAt?.toMillis ? order.expiresAt.toMillis() : 0;
    if (expiresAtMs && expiresAtMs < now.toMillis()) {
      throw buildError('ORDER_EXPIRED_LATE_PAYMENT');
    }

    const utrRef = db.collection('utrIndex').doc(normalizedUtr);
    const utrSnap = await tx.get(utrRef);
    if (utrSnap.exists) {
      const utrData = utrSnap.data() || {};
      const indexedOrderId = String(utrData.orderId || '').trim();
      const currentOrderUtr = String(order.utrNumber || '').trim();

      if (
        indexedOrderId === orderId &&
        currentOrderUtr === normalizedUtr &&
        order.paymentStatus === ORDER_STATUS.UTR_SUBMITTED
      ) {
        idempotentReplay = true;
        replayProofUrl = order.paymentProofUrl || normalizedProofUrl;
        return;
      }

      throw buildError('DUPLICATE_UTR');
    }

    tx.set(utrRef, {
      orderId,
      createdAt: now,
    });

    tx.update(orderRef, {
      utrNumber: normalizedUtr,
      paymentProofUrl: normalizedProofUrl,
      paymentStatus: ORDER_STATUS.UTR_SUBMITTED,
      utrSubmittedAt: now,
      updatedAt: now,
    });
  }));

  if (idempotentReplay) {
    emitMetric('payment.utr_submitted', 1, { outcome: 'replay' });
    return {
      orderId,
      utrNumber: normalizedUtr,
      paymentStatus: ORDER_STATUS.UTR_SUBMITTED,
      paymentProofUrl: replayProofUrl,
    };
  }

  emitMetric('payment.utr_submitted', 1, { outcome: 'created' });

  try {
    const orderDoc = await db.collection('orders').doc(orderId).get();
    const order = orderDoc.data() || {};
    await sendAlways({
      storeHandle: order.storeHandle || '',
      alertType: 'UTR_SUBMITTED',
      title: 'UTR submitted',
      body: `Order ${orderId} has submitted UTR and needs verification.`,
      data: { orderId },
    });
  } catch (e) {
    // non-blocking
  }

  return {
    orderId,
    utrNumber: normalizedUtr,
    paymentStatus: ORDER_STATUS.UTR_SUBMITTED,
    paymentProofUrl: normalizedProofUrl,
  };
}

async function correctUtrOnce(orderId, buyerId, newUtrNumber) {
  const db = getDb();
  const admin = getAdmin();
  const normalizedNewUtr = String(newUtrNumber || '').trim();
  validateUtr(normalizedNewUtr);

  await runWithRetry(() => db.runTransaction(async (tx) => {
    const orderRef = db.collection('orders').doc(orderId);
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) throw buildError('ORDER_NOT_FOUND');

    const order = orderSnap.data() || {};
    if (order.buyerId !== buyerId) throw buildError('FORBIDDEN');

    if (![ORDER_STATUS.UTR_SUBMITTED, ORDER_STATUS.PAYMENT_UNDER_REVIEW].includes(order.paymentStatus)) {
      throw buildError('ORDER_STATUS_INVALID_FOR_UTR', {
        message: 'UTR correction is not allowed in current order state.',
      });
    }

    if (Boolean(order.utrCorrected)) {
      throw buildError('UTR_CORRECTION_ALREADY_USED');
    }

    const oldUtr = String(order.utrNumber || '').trim();
    if (oldUtr && oldUtr === normalizedNewUtr) {
      throw buildError('INVALID_INPUT', { message: 'New UTR must be different from old UTR.' });
    }

    const newUtrRef = db.collection('utrIndex').doc(normalizedNewUtr);
    const newUtrSnap = await tx.get(newUtrRef);
    if (newUtrSnap.exists) throw buildError('DUPLICATE_UTR');

    if (oldUtr) {
      tx.delete(db.collection('utrIndex').doc(oldUtr));
    }

    const now = admin.firestore.Timestamp.now();
    tx.set(newUtrRef, {
      orderId,
      createdAt: now,
    });

    tx.update(orderRef, {
      utrNumber: normalizedNewUtr,
      utrCorrected: true,
      utrCorrectedAt: now,
      updatedAt: now,
    });
  }));

  return {
    orderId,
    utrNumber: normalizedNewUtr,
    utrCorrected: true,
  };
}

module.exports = {
  submitUtr,
  correctUtrOnce,
  validatePaymentProofUrl,
  validateUtr,
};
