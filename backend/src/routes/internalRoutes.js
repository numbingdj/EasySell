const crypto = require('crypto');
const express = require('express');
const { buildError, success } = require('../constants/paymentErrors');
const { runExpirySweep } = require('../services/orderExpiryService');
const { emitMetric } = require('../utils/telemetry');

const router = express.Router();

function isAuthorizedCronRequest(authHeader, secret) {
  const normalizedSecret = String(secret || '').trim();
  const normalizedHeader = String(authHeader || '').trim();
  if (!normalizedSecret || !normalizedHeader.startsWith('Bearer ')) {
    return false;
  }

  const provided = normalizedHeader.slice(7).trim();
  const expectedBuf = Buffer.from(normalizedSecret, 'utf8');
  const providedBuf = Buffer.from(provided, 'utf8');
  if (expectedBuf.length !== providedBuf.length) {
    return false;
  }

  return crypto.timingSafeEqual(expectedBuf, providedBuf);
}

router.post('/expiry-sweep', async (req, res, next) => {
  const startedAt = Date.now();
  try {
    if (!isAuthorizedCronRequest(req.headers.authorization, process.env.CRON_SECRET)) {
      throw buildError('UNAUTHORIZED', { message: 'Valid CRON_SECRET bearer token required.' });
    }

    const summary = await runExpirySweep();
    emitMetric('payment.expiry_sweep.expired', summary?.expired || 0, { source: 'schedule' });
    emitMetric('payment.expiry_sweep.failed', summary?.failed || 0, { source: 'schedule' });
    emitMetric('payment.expiry_sweep.duration_ms', Date.now() - startedAt, { outcome: 'success' });

    res.json(success({ data: summary }, 'Order expiry sweep finished'));
  } catch (error) {
    emitMetric('payment.expiry_sweep.duration_ms', Date.now() - startedAt, { outcome: 'error' });
    next(error);
  }
});

module.exports = router;
