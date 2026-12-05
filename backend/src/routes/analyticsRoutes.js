const express = require('express');
const auth = require('../middleware/auth');
const { createRateLimiter } = require('../middleware/rateLimiter');
const { buildError, success } = require('../constants/paymentErrors');
const analyticsService = require('../utils/analyticsService');

const router = express.Router();
const analyticsLimiter = createRateLimiter({ keyPrefix: 'analytics', maxRequests: 60 });

router.post('/visit', analyticsLimiter, async (req, res, next) => {
  try {
    const { storeHandle } = req.body || {};
    if (!storeHandle) throw buildError('INVALID_INPUT', { message: 'storeHandle required' });
    await analyticsService.trackVisit(storeHandle);
    res.json(success());
  } catch (error) {
    next(error?.httpStatus ? error : buildError('INVALID_INPUT', { message: error.message }));
  }
});

router.post('/order', auth, analyticsLimiter, async (req, res, next) => {
  try {
    const { storeHandle, orderData } = req.body || {};
    if (!storeHandle || !orderData) {
      throw buildError('INVALID_INPUT', { message: 'storeHandle and orderData required' });
    }
    await analyticsService.trackOrder(storeHandle, orderData);
    res.json(success());
  } catch (error) {
    next(error?.httpStatus ? error : buildError('INVALID_INPUT', { message: error.message }));
  }
});

router.post('/abandoned', analyticsLimiter, async (req, res, next) => {
  try {
    const { storeHandle, cartValue } = req.body || {};
    if (!storeHandle || cartValue === undefined || cartValue === null) {
      throw buildError('INVALID_INPUT', { message: 'storeHandle and cartValue required' });
    }
    await analyticsService.trackAbandonedCart(storeHandle, cartValue);
    res.json(success());
  } catch (error) {
    next(error?.httpStatus ? error : buildError('INVALID_INPUT', { message: error.message }));
  }
});

module.exports = router;
