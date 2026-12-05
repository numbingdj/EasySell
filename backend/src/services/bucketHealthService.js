const { getDb } = require('../utils/firebaseAdmin');
const { ORDER_STATUS, BUCKET_STATUS } = require('../constants/paymentStatuses');
const { buildError } = require('../constants/paymentErrors');
const { computeAvailablePaise } = require('./bucketAllocatorService');

async function checkBucketHealth(orderId, buyerId) {
  if (!orderId || !buyerId) throw buildError('INVALID_INPUT');

  const db = getDb();
  const orderRef = db.collection('orders').doc(orderId);
  const orderSnap = await orderRef.get();
  if (!orderSnap.exists) throw buildError('ORDER_NOT_FOUND');

  const order = orderSnap.data() || {};
  if (order.buyerId !== buyerId) throw buildError('FORBIDDEN');

  if (order.paymentStatus !== ORDER_STATUS.PENDING) {
    return { healthy: true, reason: null, bucketId: order.bucketId || null };
  }

  const bucketId = order.bucketId;
  if (!bucketId) {
    return { healthy: false, reason: 'NO_BUCKET_ASSIGNED', bucketId: null };
  }

  const bucketSnap = await db.collection('buckets').doc(bucketId).get();
  if (!bucketSnap.exists) {
    return { healthy: false, reason: 'BUCKET_DELETED', bucketId };
  }

  const bucket = bucketSnap.data() || {};
  if (bucket.status !== BUCKET_STATUS.ACTIVE) {
    return { healthy: false, reason: 'BUCKET_NOT_ACTIVE', bucketId };
  }

  if (computeAvailablePaise(bucket) < 0) {
    return { healthy: false, reason: 'BUCKET_OVER_CAPACITY', bucketId };
  }

  return { healthy: true, reason: null, bucketId };
}

module.exports = {
  checkBucketHealth,
};
