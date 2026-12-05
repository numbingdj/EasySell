const express = require('express');
const auth = require('../middleware/auth');
const requireRole = require('../middleware/requireRole');
const requireStoreScope = require('../middleware/requireStoreScope');
const { buildError, success } = require('../constants/paymentErrors');
const {
  listPendingUtrOrders,
  listReviewOrders,
  listHistoryOrders,
  confirmOrder,
  unresolveReconciledOrder,
} = require('../services/adminConfirmationService');
const { reopenDisputedOrder } = require('../services/reopenService');
const {
  listBucketsWithComputedAvailable,
  createBucket,
  updateBucket,
  updateBucketStatus,
} = require('../services/bucketAllocatorService');
const { setStoreHandleClaim } = require('../services/userClaimsService');
const { transitionRewardClaim } = require('../services/storefrontOrderService');

const router = express.Router();

function withHandler(fn) {
  return async (req, res, next) => {
    try {
      await fn(req, res);
    } catch (error) {
      next(error);
    }
  };
}

router.post('/orders/:orderId/confirm', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const action = String(req.body?.action || '').trim();
  const data = await confirmOrder(req.params.orderId, action, req.auth.uid, req.storeHandleScope);
  res.json(success({ data }, 'Order confirmation updated'));
}));

router.post('/orders/:orderId/reopen', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await reopenDisputedOrder(req.params.orderId, req.auth.uid, req.storeHandleScope);
  res.json(success({ data }, 'Order moved to review'));
}));

router.post('/orders/:orderId/unresolve', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await unresolveReconciledOrder(req.params.orderId, req.auth.uid, req.storeHandleScope);
  res.json(success({ data }, 'Order moved back to review'));
}));

router.get('/orders/pending', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await listPendingUtrOrders(req.query, req.storeHandleScope);
  res.json(success({ data }, 'Pending orders fetched'));
}));

router.get('/orders/review', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await listReviewOrders(req.query, req.storeHandleScope);
  res.json(success({ data }, 'Review orders fetched'));
}));

router.get('/orders/history', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await listHistoryOrders(req.query, req.storeHandleScope);
  res.json(success({ data }, 'History orders fetched'));
}));

router.get('/buckets', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await listBucketsWithComputedAvailable(req.storeHandleScope);
  res.json(success({ data }, 'Collection accounts fetched'));
}));

router.post('/buckets', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await createBucket(req.body || {}, req.storeHandleScope);
  res.json(success({ data }, 'Collection account created'));
}));

router.patch('/buckets/:bucketId', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await updateBucket(req.params.bucketId, req.body || {}, req.storeHandleScope);
  res.json(success({ data }, 'Collection account updated'));
}));

router.patch('/buckets/:bucketId/status', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await updateBucketStatus(req.params.bucketId, req.body?.status, req.storeHandleScope);
  res.json(success({ data }, 'Collection account status updated'));
}));

router.post('/rewards/claims/:claimId/transition', auth, requireRole('admin'), requireStoreScope, withHandler(async (req, res) => {
  const data = await transitionRewardClaim({
    claimId: req.params.claimId,
    action: req.body?.action,
    sellerUid: req.auth.uid,
    storeHandle: req.storeHandleScope,
  });
  res.json(success({ data }, 'Reward claim updated'));
}));

/**
 * Seller self-service storeHandle onboarding / claims sync.
 * Validates uniqueness against `/stores/{storeHandle}` so a seller cannot hijack another store's handle.
 */
router.post('/claims/sync', auth, requireRole('admin'), withHandler(async (req, res) => {
  const targetHandle = String(
    req.body?.storeHandle || req.auth.tokenStoreHandle || req.auth.profile?.storeHandle || ''
  ).trim().toLowerCase();

  if (!targetHandle) {
    throw buildError('STORE_SCOPE_REQUIRED');
  }

  // If seller already has a verified storeHandle claim, only allow updating metadata for that same handle
  // unless they are superAdmin or explicitly migrating own unowned handle.
  if (req.auth.tokenStoreHandle && req.auth.tokenStoreHandle !== targetHandle && !req.auth.superAdmin) {
    throw buildError('STORE_SCOPE_MISMATCH', {
      message: 'Store handle cannot be reassigned after initial claim binding.',
    });
  }

  const data = await setStoreHandleClaim(
    req.auth.uid,
    targetHandle,
    'seller',
    req.body?.storeMeta || null
  );
  res.json(success({ data }, 'Seller claim synced'));
}));

/**
 * Super-admin only: assign storeHandle/role claims to arbitrary users.
 */
router.post('/users/:uid/claims', auth, withHandler(async (req, res) => {
  if (!req.auth?.superAdmin) {
    throw buildError('FORBIDDEN', { message: 'Super-admin claim required.' });
  }

  const uid = String(req.params.uid || '').trim();
  const storeHandle = String(req.body?.storeHandle || '').trim();
  const role = String(req.body?.role || 'seller').trim();

  if (!uid || !storeHandle) {
    throw buildError('INVALID_INPUT', { message: 'uid and storeHandle are required' });
  }

  const data = await setStoreHandleClaim(uid, storeHandle, role);
  res.json(success({ data }, 'User claims updated'));
}));

module.exports = router;
