const config = require('../config/env');
const { buildError } = require('../constants/paymentErrors');

function createRateLimiter(options = {}) {
  const windowMs = Number(options.windowMs || config.rateLimit.windowMs);
  const maxRequests = Number(options.maxRequests || config.rateLimit.maxRequests);
  const keyPrefix = String(options.keyPrefix || 'global');
  const buckets = new Map();

  // Periodically prune expired entries so memory stays bounded.
  const pruneTimer = setInterval(() => {
    const now = Date.now();
    for (const [k, entry] of buckets.entries()) {
      if (entry.resetAt <= now) {
        buckets.delete(k);
      }
    }
  }, Math.max(windowMs, 30_000));
  if (typeof pruneTimer.unref === 'function') pruneTimer.unref();

  return (req, res, next) => {
    const identity = req.auth?.uid || req.ip || req.headers['x-forwarded-for'] || 'anonymous';
    const key = `${keyPrefix}:${identity}`;
    const now = Date.now();
    let entry = buckets.get(key);

    if (!entry || entry.resetAt <= now) {
      entry = { count: 0, resetAt: now + windowMs };
      buckets.set(key, entry);
    }

    entry.count += 1;
    res.setHeader('X-RateLimit-Limit', String(maxRequests));
    res.setHeader('X-RateLimit-Remaining', String(Math.max(0, maxRequests - entry.count)));

    if (entry.count > maxRequests) {
      return next(buildError('RATE_LIMITED'));
    }

    return next();
  };
}

module.exports = {
  createRateLimiter,
};
