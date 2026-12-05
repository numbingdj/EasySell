const { getDb, getAdmin } = require('../utils/firebaseAdmin');
const { ORDER_STATUS, CONFIRM_ACTION, BUCKET_STATUS } = require('../constants/paymentStatuses');
const { buildError } = require('../constants/paymentErrors');
const { runWithRetry } = require('./transactionRetry');
const { suffixToDocId } = require('./suffixEngineService');
const { sendAlways } = require('./fcmAlertService');
const { toPaise, fromPaise } = require('../utils/money');

function parseLimit(limitParam) {
  const n = Number(limitParam || 20);
  if (!Number.isFinite(n) || n <= 0) return 20;
  return Math.min(Math.floor(n), 100);
}

function parseCursor(cursorParam) {
  if (!cursorParam) return null;
  const millis = Number(cursorParam);
  if (!Number.isFinite(millis) || millis <= 0) return null;
  return getAdmin().firestore.Timestamp.fromMillis(millis);
}

function toMillis(ts) {
  if (!ts) return null;
  if (typeof ts.toMillis === 'function') return ts.toMillis();
  if (typeof ts === 'number' && Number.isFinite(ts)) return ts;
  return null;
}

async function listByStatusesScan(statuses, reqQuery, storeHandle, includeStatus = false, fallbackStatus = null) {
  const db = getDb();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (!scopedStoreHandle) throw buildError('STORE_SCOPE_REQUIRED');

  const limit = parseLimit(reqQuery.limit);
  const cursor = parseCursor(reqQuery.cursor);

  let q = db.collection('orders').where('storeHandle', '==', scopedStoreHandle);

  if (!Array.isArray(statuses) || statuses.length === 0) {
    throw buildError('INVALID_INPUT', { message: 'statuses required' });
  }

  if (statuses.length === 1) {
    q = q.where('paymentStatus', '==', statuses[0]);
  } else {
    q = q.where('paymentStatus', 'in', statuses);
  }

  q = q.orderBy('createdAt', 'desc').limit(limit + 1);
  if (cursor) q = q.startAfter(cursor);

  const snap = await q.get();
  const docs = snap.empty ? [] : snap.docs;
  const pageDocs = docs.slice(0, limit);
  const hasMore = docs.length > limit;

  const items = pageDocs.map((d) => {
    const o = d.data() || {};
    return {
      orderId: d.id,
      bucketId: o.bucketId || null,
      orderAmount: Number(o.orderAmount || 0),
      uniquePayableAmount: Number(o.uniquePayableAmount || 0),
      utrNumber: o.utrNumber || null,
      paymentProofUrl: o.paymentProofUrl || null,
      paymentStatus: includeStatus ? o.paymentStatus : fallbackStatus,
      createdAt: toMillis(o.createdAt),
      cancelledAt: toMillis(o.cancelledAt),
    };
  });

  const lastDoc = pageDocs.length ? pageDocs[pageDocs.length - 1] : null;
  const lastCreatedAt = lastDoc ? lastDoc.get('createdAt') : null;
  const nextCursor = hasMore && lastCreatedAt ? toMillis(lastCreatedAt) : null;

  return { items, nextCursor };
}

async function listByStatus(status, reqQuery, storeHandle, includeStatus = false) {
  return listByStatusesScan([status], reqQuery, storeHandle, includeStatus, status);
}

async function listPendingUtrOrders(query, storeHandle) {
  return listByStatus(ORDER_STATUS.UTR_SUBMITTED, query, storeHandle);
}

async function listReviewOrders(query, storeHandle) {
  return listByStatus(ORDER_STATUS.PAYMENT_UNDER_REVIEW, query, storeHandle);
}

async function listHistoryOrders(query, storeHandle) {
  const historyStatuses = [
    ORDER_STATUS.RECONCILED,
    ORDER_STATUS.DISPUTED,
    ORDER_STATUS.CANCELLED_BY_BUYER,
    ORDER_STATUS.EXPIRED,
  ];
  return listByStatusesScan(historyStatuses, query, storeHandle, true);
}

async function propagateToNestedOrders(paymentOrderId, updates) {
  try {
    const db = getDb();
    const snap = await db.collectionGroup('orders').where('paymentOrderId', '==', paymentOrderId).get();
    if (snap.empty) return;

    const chunkSize = 400;
    for (let i = 0; i < snap.docs.length; i += chunkSize) {
      const batch = db.batch();
      snap.docs.slice(i, i + chunkSize).forEach((d) => {
        batch.update(d.ref, updates);
      });
      // eslint-disable-next-line no-await-in-loop
      await batch.commit();
    }
  } catch (e) {
    console.warn('Failed to propagate payment status to nested orders for', paymentOrderId, e.message || e);
  }
}

async function confirmOrder(orderId, action, adminUid, storeHandle) {
  const db = getDb();
  const admin = getAdmin();
  const normalized = String(action || '').toUpperCase();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (![CONFIRM_ACTION.RECONCILE, CONFIRM_ACTION.DISPUTE].includes(normalized)) {
    throw buildError('INVALID_INPUT', { message: 'action must be RECONCILE or DISPUTE.' });
  }
  if (!scopedStoreHandle) {
    throw buildError('STORE_SCOPE_REQUIRED');
  }

  const result = await runWithRetry(() => db.runTransaction(async (tx) => {
    const orderRef = db.collection('orders').doc(orderId);
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) throw buildError('ORDER_NOT_FOUND');

    const order = orderSnap.data() || {};
    if (String(order.storeHandle || '').trim().toLowerCase() !== scopedStoreHandle) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }
    if (order.paymentStatus === ORDER_STATUS.EXPIRED) {
      throw buildError('ORDER_EXPIRED');
    }

    if (![ORDER_STATUS.UTR_SUBMITTED, ORDER_STATUS.PAYMENT_UNDER_REVIEW].includes(order.paymentStatus)) {
      if (order.paymentStatus === ORDER_STATUS.DISPUTED) {
        throw buildError('REOPEN_REQUIRED');
      }
      throw buildError('ORDER_NOT_CONFIRMABLE');
    }

    const now = admin.firestore.Timestamp.now();
    const bucketRef = db.collection('buckets').doc(order.bucketId);
    const bucketSnap = await tx.get(bucketRef);
    if (!bucketSnap.exists) throw buildError('BUCKET_NOT_FOUND');

    const bucket = bucketSnap.data() || {};
    if (String(bucket.storeHandle || '').trim().toLowerCase() !== scopedStoreHandle) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }

    const orderPaise = toPaise(Number(order.orderAmount || 0));
    const currentReservedPaise = toPaise(Number(bucket.reservedAmount || 0));
    const currentCollectedPaise = toPaise(Number(bucket.collectedAmount || 0));
    const limitPaise = toPaise(Number(bucket.limitAmount || 0));

    const updates = {
      paymentStatus: normalized === CONFIRM_ACTION.RECONCILE ? ORDER_STATUS.RECONCILED : ORDER_STATUS.DISPUTED,
      updatedAt: now,
      confirmedBy: adminUid || '',
      confirmedAt: now,
    };

    const nextReservedPaise = Math.max(0, currentReservedPaise - orderPaise);
    let nextBucketStatus = bucket.status;

    if (normalized === CONFIRM_ACTION.RECONCILE) {
      const nextCollectedPaise = currentCollectedPaise + orderPaise;
      nextBucketStatus = nextCollectedPaise >= limitPaise ? BUCKET_STATUS.FULL : bucket.status;

      tx.update(bucketRef, {
        reservedAmount: fromPaise(nextReservedPaise),
        collectedAmount: fromPaise(nextCollectedPaise),
        status: nextBucketStatus,
        updatedAt: now,
      });
    } else {
      tx.update(bucketRef, {
        reservedAmount: fromPaise(nextReservedPaise),
        updatedAt: now,
      });
    }

    if (order.bucketId && Number(order.paiseSuffix || 0) >= 1) {
      tx.delete(db.collection('suffixIndex').doc(suffixToDocId(order.bucketId, Number(order.paiseSuffix))));
    }

    tx.update(orderRef, updates);

    return {
      orderId,
      paymentStatus: updates.paymentStatus,
      bucketStatus: nextBucketStatus,
      storeHandle: order.storeHandle || '',
    };
  }));

  if (result.bucketStatus === BUCKET_STATUS.FULL) {
    try {
      await sendAlways({
        storeHandle: result.storeHandle,
        alertType: 'BUCKET_FULL',
        title: 'Collection account is full',
        body: 'A collection account has reached its limit. Activate the next account manually.',
        data: { orderId: result.orderId },
      });
    } catch (e) {
      // Non-blocking.
    }
  }

  const now = admin.firestore.Timestamp.now();
  await propagateToNestedOrders(orderId, {
    paymentStatus: result.paymentStatus,
    confirmedAt: now,
    confirmedBy: adminUid || '',
    updatedAt: now,
  });

  return result;
}

async function unresolveReconciledOrder(orderId, adminUid, storeHandle) {
  const db = getDb();
  const admin = getAdmin();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (!scopedStoreHandle) {
    throw buildError('STORE_SCOPE_REQUIRED');
  }

  return runWithRetry(() => db.runTransaction(async (tx) => {
    const orderRef = db.collection('orders').doc(orderId);
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) throw buildError('ORDER_NOT_FOUND');

    const order = orderSnap.data() || {};
    if (String(order.storeHandle || '').trim().toLowerCase() !== scopedStoreHandle) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }
    if (order.paymentStatus !== ORDER_STATUS.RECONCILED) {
      throw buildError('ORDER_NOT_RECONCILED');
    }

    const bucketRef = db.collection('buckets').doc(order.bucketId);
    const bucketSnap = await tx.get(bucketRef);
    if (!bucketSnap.exists) throw buildError('BUCKET_NOT_FOUND');

    const bucket = bucketSnap.data() || {};
    if (String(bucket.storeHandle || '').trim().toLowerCase() !== scopedStoreHandle) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }

    const orderPaise = toPaise(Number(order.orderAmount || 0));
    const currentReservedPaise = toPaise(Number(bucket.reservedAmount || 0));
    const currentCollectedPaise = toPaise(Number(bucket.collectedAmount || 0));
    if (currentCollectedPaise < orderPaise) {
      throw buildError('INSUFFICIENT_BUCKET_BALANCE');
    }

    const suffix = Number(order.paiseSuffix || 0);
    let suffixRef = null;
    if (order.bucketId && suffix >= 1) {
      suffixRef = db.collection('suffixIndex').doc(suffixToDocId(order.bucketId, suffix));
      const suffixSnap = await tx.get(suffixRef);
      if (suffixSnap.exists) {
        const existing = suffixSnap.data() || {};
        if (String(existing.orderId || '') !== String(orderId)) {
          throw buildError('SUFFIX_RESERVATION_CONFLICT');
        }
      }
    }

    const now = admin.firestore.Timestamp.now();
    const nextCollectedPaise = currentCollectedPaise - orderPaise;
    const nextReservedPaise = currentReservedPaise + orderPaise;
    const limitPaise = toPaise(Number(bucket.limitAmount || 0));

    let nextBucketStatus = bucket.status;
    if (bucket.status === BUCKET_STATUS.FULL && nextCollectedPaise < limitPaise) {
      const normalizedUpi = String(bucket.vendorUpiId || '').trim().toLowerCase();
      const activeSnap = await tx.get(
        db.collection('buckets')
          .where('storeHandle', '==', scopedStoreHandle)
          .where('vendorUpiId', '==', normalizedUpi)
          .where('status', '==', BUCKET_STATUS.ACTIVE)
      );
      const hasOtherActive = activeSnap.docs.some((doc) => doc.id !== bucketRef.id);
      nextBucketStatus = hasOtherActive ? BUCKET_STATUS.PAUSED : BUCKET_STATUS.ACTIVE;
    }

    tx.update(bucketRef, {
      collectedAmount: fromPaise(nextCollectedPaise),
      reservedAmount: fromPaise(nextReservedPaise),
      status: nextBucketStatus,
      updatedAt: now,
    });

    if (suffixRef) {
      tx.set(suffixRef, {
        bucketId: order.bucketId,
        suffix,
        orderId,
        createdAt: now,
      }, { merge: true });
    }

    tx.update(orderRef, {
      paymentStatus: ORDER_STATUS.PAYMENT_UNDER_REVIEW,
      unresolvedAt: now,
      unresolvedBy: adminUid || '',
      unresolveAction: 'RECONCILED_TO_REVIEW',
      confirmedAt: null,
      confirmedBy: null,
      updatedAt: now,
    });

    return {
      orderId,
      paymentStatus: ORDER_STATUS.PAYMENT_UNDER_REVIEW,
      bucketStatus: nextBucketStatus,
    };
  }));
}

async function unresolveAndPropagate(orderId, adminUid, storeHandle) {
  const result = await unresolveReconciledOrder(orderId, adminUid, storeHandle);
  const now = getAdmin().firestore.Timestamp.now();
  await propagateToNestedOrders(orderId, {
    paymentStatus: result.paymentStatus,
    unresolvedAt: now,
    unresolvedBy: adminUid || '',
    updatedAt: now,
  });
  return result;
}

module.exports = {
  listPendingUtrOrders,
  listReviewOrders,
  listHistoryOrders,
  confirmOrder,
  unresolveReconciledOrder: unresolveAndPropagate,
  propagateToNestedOrders,
};
