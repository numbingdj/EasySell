const { getDb } = require('../utils/firebaseAdmin');
const { BUCKET_STATUS } = require('../constants/paymentStatuses');
const { buildError } = require('../constants/paymentErrors');
const { toPaise, fromPaise, isPositiveFiniteRupees } = require('../utils/money');

function computeAvailablePaise(bucket) {
  const limitPaise = toPaise(Number(bucket.limitAmount || 0));
  const reservedPaise = toPaise(Number(bucket.reservedAmount || 0));
  const collectedPaise = toPaise(Number(bucket.collectedAmount || 0));
  return limitPaise - reservedPaise - collectedPaise;
}

function computeAvailable(bucket) {
  return fromPaise(computeAvailablePaise(bucket));
}

async function listBucketsWithComputedAvailable(storeHandle) {
  const db = getDb();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (!scopedStoreHandle) throw buildError('STORE_SCOPE_REQUIRED');

  const snap = await db.collection('buckets')
    .where('storeHandle', '==', scopedStoreHandle)
    .get();
  return snap.docs.map((d) => {
    const data = d.data() || {};
    return {
      bucketId: d.id,
      ...data,
      availableAmount: computeAvailable(data),
    };
  }).sort((a, b) => Number(a.priority || 9999) - Number(b.priority || 9999));
}

function parseEditableBucketPayload(payload) {
  const vendorName = String(payload.vendorName || '').trim();
  const vendorUpiId = String(payload.vendorUpiId || '').trim().toLowerCase();
  const qrImageUrl = String(payload.qrImageUrl || '').trim();
  const qrType = String(payload.qrType || '').trim().toUpperCase();
  const priority = Number(payload.priority);
  const limitAmount = Number(payload.limitAmount);

  if (
    !vendorName ||
    !vendorUpiId ||
    !qrImageUrl ||
    !Number.isFinite(priority) ||
    !isPositiveFiniteRupees(limitAmount)
  ) {
    throw buildError('INVALID_INPUT', {
      message: 'vendorName, vendorUpiId, qrImageUrl, finite priority and positive limitAmount are required.',
    });
  }

  if (!['UPI', 'BANK'].includes(qrType)) {
    throw buildError('INVALID_INPUT', { message: 'qrType must be UPI or BANK.' });
  }

  return {
    vendorName,
    vendorUpiId,
    qrImageUrl,
    qrType,
    priority,
    limitAmount: fromPaise(toPaise(limitAmount)),
  };
}

async function createBucket(payload, storeHandle) {
  const db = getDb();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (!scopedStoreHandle) {
    throw buildError('STORE_SCOPE_REQUIRED');
  }

  const parsed = parseEditableBucketPayload(payload);
  const now = new Date();
  const ref = db.collection('buckets').doc();
  const doc = {
    ...parsed,
    reservedAmount: 0,
    collectedAmount: 0,
    status: BUCKET_STATUS.PAUSED,
    storeHandle: scopedStoreHandle,
    createdAt: now,
    updatedAt: now,
  };

  await ref.set(doc);
  return { bucketId: ref.id, ...doc, availableAmount: parsed.limitAmount };
}

async function updateBucket(bucketId, payload, storeHandle) {
  const db = getDb();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (!scopedStoreHandle) throw buildError('STORE_SCOPE_REQUIRED');

  const parsed = parseEditableBucketPayload(payload);
  const bucketRef = db.collection('buckets').doc(bucketId);

  await db.runTransaction(async (tx) => {
    const bucketSnap = await tx.get(bucketRef);
    if (!bucketSnap.exists) throw buildError('BUCKET_NOT_FOUND');

    const bucket = bucketSnap.data() || {};
    if (String(bucket.storeHandle || '').trim().toLowerCase() !== scopedStoreHandle) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }

    const usedPaise = toPaise(Number(bucket.reservedAmount || 0)) + toPaise(Number(bucket.collectedAmount || 0));
    if (usedPaise > toPaise(parsed.limitAmount)) {
      throw buildError('INVALID_INPUT', {
        message: 'limitAmount cannot be lower than reserved + collected amount.',
      });
    }

    const currentStatus = String(bucket.status || '').trim().toUpperCase();
    if (currentStatus === BUCKET_STATUS.ACTIVE) {
      const activeSnap = await tx.get(
        db.collection('buckets')
          .where('storeHandle', '==', scopedStoreHandle)
          .where('vendorUpiId', '==', parsed.vendorUpiId)
          .where('status', '==', BUCKET_STATUS.ACTIVE)
      );

      const hasOtherActive = activeSnap.docs.some((doc) => doc.id !== bucketId);
      if (hasOtherActive) {
        throw buildError('VENDOR_ACTIVE_BUCKET_EXISTS');
      }
    }

    tx.update(bucketRef, {
      ...parsed,
      updatedAt: new Date(),
    });
  });

  const finalSnap = await bucketRef.get();
  const finalData = finalSnap.data() || {};
  return {
    bucketId,
    ...finalData,
    availableAmount: computeAvailable(finalData),
  };
}

async function updateBucketStatus(bucketId, status, storeHandle) {
  const db = getDb();
  const nextStatus = String(status || '').toUpperCase();
  const scopedStoreHandle = String(storeHandle || '').trim().toLowerCase();
  if (!scopedStoreHandle) throw buildError('STORE_SCOPE_REQUIRED');

  if (!Object.values(BUCKET_STATUS).includes(nextStatus) || nextStatus === BUCKET_STATUS.FULL) {
    throw buildError('INVALID_INPUT', { message: 'Invalid bucket status transition.' });
  }

  const bucketRef = db.collection('buckets').doc(bucketId);

  await db.runTransaction(async (tx) => {
    const bucketSnap = await tx.get(bucketRef);
    if (!bucketSnap.exists) throw buildError('BUCKET_NOT_FOUND');

    const bucket = bucketSnap.data() || {};
    if (String(bucket.storeHandle || '').trim().toLowerCase() !== scopedStoreHandle) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }

    const currentStatus = String(bucket.status || '').trim().toUpperCase();
    if (currentStatus === BUCKET_STATUS.CLOSED && nextStatus === BUCKET_STATUS.ACTIVE) {
      throw buildError('INVALID_INPUT', { message: 'Closed collection accounts cannot be reactivated.' });
    }

    if (nextStatus === BUCKET_STATUS.ACTIVE) {
      if (computeAvailablePaise(bucket) <= 0) {
        throw buildError('INVALID_INPUT', { message: 'Cannot activate a bucket with zero available capacity.' });
      }

      const normalizedUpi = String(bucket.vendorUpiId || '').trim().toLowerCase();
      const activeSnap = await tx.get(
        db.collection('buckets')
          .where('storeHandle', '==', scopedStoreHandle)
          .where('vendorUpiId', '==', normalizedUpi)
          .where('status', '==', BUCKET_STATUS.ACTIVE)
      );

      const hasOtherActive = activeSnap.docs.some((doc) => doc.id !== bucketId);
      if (hasOtherActive) {
        throw buildError('VENDOR_ACTIVE_BUCKET_EXISTS');
      }
    }

    tx.update(bucketRef, {
      status: nextStatus,
      updatedAt: new Date(),
    });
  });

  const finalSnap = await bucketRef.get();
  const finalData = finalSnap.data() || {};
  return { bucketId, ...finalData, availableAmount: computeAvailable(finalData) };
}

async function selectEligibleBucketsForOrderTx(tx, orderAmount, storeHandle) {
  const db = getDb();
  let q = db.collection('buckets').where('status', '==', BUCKET_STATUS.ACTIVE);
  if (storeHandle) q = q.where('storeHandle', '==', storeHandle);

  const snap = await tx.get(q);
  if (snap.empty) {
    throw buildError('NO_BUCKET_AVAILABLE');
  }

  const orderPaise = toPaise(orderAmount);
  const candidates = snap.docs
    .map((d) => ({ bucketId: d.id, ref: d.ref, ...d.data() }))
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

  if (!candidates.length) {
    throw buildError('ORDER_TOO_LARGE_FOR_BUCKETS');
  }

  return candidates;
}

async function selectBucketForOrderTx(tx, orderAmount, storeHandle) {
  const candidates = await selectEligibleBucketsForOrderTx(tx, orderAmount, storeHandle);
  return candidates[0];
}

async function selectBucketForOrderTxPreferEmpty(tx, orderAmount, storeHandle) {
  const candidates = await selectEligibleBucketsForOrderTx(tx, orderAmount, storeHandle);
  const sorted = [...candidates]
    .map((b) => ({
      ...b,
      totalUsedPaise: toPaise(Number(b.reservedAmount || 0)) + toPaise(Number(b.collectedAmount || 0)),
    }))
    .sort((a, b) => {
      const aEmpty = a.totalUsedPaise <= 0;
      const bEmpty = b.totalUsedPaise <= 0;
      if (aEmpty !== bEmpty) return aEmpty ? -1 : 1;
      const p = Number(a.priority || 9999) - Number(b.priority || 9999);
      if (p !== 0) return p;
      return b.availablePaise - a.availablePaise;
    });

  return sorted[0];
}

function reserveBucketAmountTx(tx, bucket, orderAmount) {
  const currentReservedPaise = toPaise(Number(bucket.reservedAmount || 0));
  const currentCollectedPaise = toPaise(Number(bucket.collectedAmount || 0));
  const limitPaise = toPaise(Number(bucket.limitAmount || 0));
  const orderPaise = toPaise(Number(orderAmount || 0));

  if (currentReservedPaise < 0 || currentCollectedPaise < 0 || limitPaise < 0 || orderPaise <= 0) {
    throw buildError('BUCKET_INVARIANT_VIOLATION');
  }

  const nextReservedPaise = currentReservedPaise + orderPaise;
  if ((nextReservedPaise + currentCollectedPaise) > limitPaise) {
    throw buildError('BUCKET_CAPACITY_CHANGED');
  }

  tx.update(bucket.ref, {
    reservedAmount: fromPaise(nextReservedPaise),
    updatedAt: new Date(),
  });
}

module.exports = {
  computeAvailable,
  computeAvailablePaise,
  listBucketsWithComputedAvailable,
  createBucket,
  updateBucket,
  updateBucketStatus,
  selectEligibleBucketsForOrderTx,
  selectBucketForOrderTx,
  selectBucketForOrderTxPreferEmpty,
  reserveBucketAmountTx,
};
