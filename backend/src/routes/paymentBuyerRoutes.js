const express = require('express');
const auth = require('../middleware/auth');
const requireRole = require('../middleware/requireRole');
const { createRateLimiter } = require('../middleware/rateLimiter');
const { buildError, success } = require('../constants/paymentErrors');
const { isPositiveFiniteRupees } = require('../utils/money');
const { createOrder, getOrderStatus, getPaymentReadiness } = require('../services/orderPaymentService');
const { submitUtr, correctUtrOnce } = require('../services/utrService');
const { cancelPendingOrder } = require('../services/buyerCancelService');
const { checkBucketHealth } = require('../services/bucketHealthService');

const router = express.Router();
const orderWriteLimiter = createRateLimiter({ keyPrefix: 'buyer-order-write', maxRequests: 20 });

function withHandler(fn) {
  return async (req, res, next) => {
    try {
      await fn(req, res);
    } catch (error) {
      next(error);
    }
  };
}

function getStoreHandle(req) {
  const fromBody = req.body?.storeHandle;
  const fromQuery = req.query?.storeHandle;
  const fromHeader = req.headers['x-store-handle'];
  return String(fromBody || fromQuery || fromHeader || '').trim().toLowerCase();
}

router.post('/orders', auth, requireRole('buyer'), orderWriteLimiter, withHandler(async (req, res) => {
  const buyerId = String(req.body?.buyerId || req.auth.uid || '').trim();
  const orderAmount = Number(req.body?.orderAmount);
  const storeHandle = getStoreHandle(req);

  if (!buyerId || !isPositiveFiniteRupees(orderAmount)) {
    throw buildError('INVALID_INPUT', { message: 'buyerId and finite positive orderAmount are required.' });
  }
  if (buyerId !== req.auth.uid) {
    throw buildError('FORBIDDEN');
  }
  if (!storeHandle) {
    throw buildError('STORE_SCOPE_REQUIRED');
  }

  const data = await createOrder({ buyerId, orderAmount, storeHandle });
  res.json(success({ data }, 'Order created'));
}));

router.post('/readiness', auth, requireRole('buyer'), withHandler(async (req, res) => {
  const orderAmount = Number(req.body?.orderAmount);
  const storeHandle = getStoreHandle(req);

  const data = await getPaymentReadiness({ orderAmount, storeHandle });
  res.json(success({ data }, 'Payment readiness checked'));
}));

router.get('/orders/:orderId/status', auth, requireRole('buyer'), withHandler(async (req, res) => {
  const data = await getOrderStatus(req.params.orderId, req.auth.uid);
  res.json(success({ data }, 'Order status fetched'));
}));

router.post('/orders/:orderId/submit-utr', auth, requireRole('buyer'), orderWriteLimiter, withHandler(async (req, res) => {
  const utrNumber = String(req.body?.utrNumber || '').trim();
  const paymentProofUrl = req.body?.paymentProofUrl || null;
  const data = await submitUtr(req.params.orderId, req.auth.uid, utrNumber, paymentProofUrl);
  res.json(success({ data }, 'UTR submitted'));
}));

router.post('/orders/:orderId/correct-utr', auth, requireRole('buyer'), orderWriteLimiter, withHandler(async (req, res) => {
  const newUtrNumber = String(req.body?.utrNumber || '').trim();
  const data = await correctUtrOnce(req.params.orderId, req.auth.uid, newUtrNumber);
  res.json(success({ data }, 'UTR corrected'));
}));

router.post('/orders/:orderId/cancel', auth, requireRole('buyer'), withHandler(async (req, res) => {
  const data = await cancelPendingOrder(req.params.orderId, req.auth.uid);
  res.json(success({ data }, 'Order cancelled'));
}));

router.get('/orders/:orderId/bucket-health', auth, requireRole('buyer'), withHandler(async (req, res) => {
  const data = await checkBucketHealth(req.params.orderId, req.auth.uid);
  res.json(success({ data }, 'Bucket health checked'));
}));

module.exports = router;
