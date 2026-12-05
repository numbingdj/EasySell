const express = require('express');
const auth = require('../middleware/auth');
const { createRateLimiter } = require('../middleware/rateLimiter');
const { buildError, success } = require('../constants/paymentErrors');
const notificationService = require('../utils/notificationService');

const router = express.Router();
const notifyLimiter = createRateLimiter({ keyPrefix: 'notify', maxRequests: 20 });

router.post('/notify-order', auth, notifyLimiter, async (req, res, next) => {
  try {
    const { orderId, catalogueId, amount, customerName, storeHandle } = req.body || {};
    if (!orderId || !storeHandle) {
      throw buildError('INVALID_INPUT', { message: 'orderId and storeHandle are required.' });
    }
    await notificationService.notifyNewOrder(orderId, catalogueId, amount, customerName, storeHandle);
    res.json(success({}, 'Order notification sent'));
  } catch (error) {
    next(error);
  }
});

router.post('/notify-signup', auth, notifyLimiter, async (req, res, next) => {
  try {
    const { userName, userEmail, storeHandle } = req.body || {};
    if (!storeHandle) {
      throw buildError('INVALID_INPUT', { message: 'storeHandle is required.' });
    }
    await notificationService.notifyNewUser(userName, userEmail, storeHandle);
    res.json(success({}, 'User notification sent'));
  } catch (error) {
    next(error);
  }
});

router.post('/notify-product-request', auth, notifyLimiter, async (req, res, next) => {
  try {
    const { productName, buyerName, storeHandle } = req.body || {};
    if (!productName || !storeHandle) {
      throw buildError('INVALID_INPUT', { message: 'productName and storeHandle are required.' });
    }
    await notificationService.notifyNewProductRequest(productName, buyerName, storeHandle);
    res.json(success({}, 'Product request notification sent'));
  } catch (error) {
    next(error);
  }
});

module.exports = router;
