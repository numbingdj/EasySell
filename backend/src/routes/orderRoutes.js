const express = require('express');
const auth = require('../middleware/auth');
const requireRole = require('../middleware/requireRole');
const { createRateLimiter } = require('../middleware/rateLimiter');
const { success } = require('../constants/paymentErrors');
const { createStorefrontOrder, cancelStorefrontOrder } = require('../services/storefrontOrderService');

const router = express.Router();
const checkoutLimiter = createRateLimiter({ keyPrefix: 'storefront-checkout', maxRequests: 15 });

router.post('/', auth, requireRole('buyer'), checkoutLimiter, async (req, res, next) => {
  try {
    const data = await createStorefrontOrder({
      buyerId: req.auth.uid,
      catalogueId: req.body?.catalogueId,
      storeHandle: req.body?.storeHandle,
      items: req.body?.items,
      paymentMethod: req.body?.paymentMethod,
      shippingAddress: req.body?.shippingAddress,
      customerName: req.body?.customerName,
      customerPhone: req.body?.customerPhone,
      customerEmail: req.body?.customerEmail || req.auth.email,
      redeemRewardId: req.body?.redeemRewardId || null,
    });
    res.status(201).json(success({ data }, 'Storefront order placed'));
  } catch (error) {
    next(error);
  }
});

router.post('/:orderId/cancel', auth, requireRole('buyer'), async (req, res, next) => {
  try {
    const data = await cancelStorefrontOrder({
      orderId: req.params.orderId,
      catalogueId: req.body?.catalogueId,
      buyerId: req.auth.uid,
    });
    res.json(success({ data }, 'Storefront order cancelled'));
  } catch (error) {
    next(error);
  }
});

module.exports = router;
