const config = require('../config/env');

const ERROR_DEFS = {
  INVALID_INPUT: { httpStatus: 400, code: 'INVALID_INPUT', message: 'Invalid request input.' },
  UNAUTHORIZED: { httpStatus: 401, code: 'UNAUTHORIZED', message: 'Authentication required.' },
  FORBIDDEN: { httpStatus: 403, code: 'FORBIDDEN', message: 'You are not allowed to perform this action.' },
  RATE_LIMITED: { httpStatus: 429, code: 'RATE_LIMITED', message: 'Too many requests. Please slow down.' },
  STORE_SCOPE_REQUIRED: { httpStatus: 403, code: 'STORE_SCOPE_REQUIRED', message: 'Store context is required for this operation.' },
  STORE_SCOPE_MISMATCH: { httpStatus: 403, code: 'STORE_SCOPE_MISMATCH', message: 'Resource does not belong to your store scope.' },
  ORDER_NOT_FOUND: { httpStatus: 404, code: 'ORDER_NOT_FOUND', message: 'Order not found.' },
  BUCKET_NOT_FOUND: { httpStatus: 404, code: 'BUCKET_NOT_FOUND', message: 'Bucket not found.' },
  PRODUCT_NOT_FOUND: { httpStatus: 404, code: 'PRODUCT_NOT_FOUND', message: 'Product not found.' },
  CLAIM_NOT_FOUND: { httpStatus: 404, code: 'CLAIM_NOT_FOUND', message: 'Reward claim not found.' },

  INSUFFICIENT_STOCK: { httpStatus: 409, code: 'INSUFFICIENT_STOCK', message: 'Insufficient product stock.' },
  INSUFFICIENT_POINTS: { httpStatus: 409, code: 'INSUFFICIENT_POINTS', message: 'Insufficient loyalty points.' },
  NO_BUCKET_AVAILABLE: { httpStatus: 409, code: 'NO_BUCKET_AVAILABLE', message: 'No active bucket can absorb this order.' },
  ORDER_TOO_LARGE_FOR_BUCKETS: { httpStatus: 409, code: 'ORDER_TOO_LARGE_FOR_BUCKETS', message: 'Order amount is too large for available buckets.' },
  BUCKET_CAPACITY_CHANGED: { httpStatus: 409, code: 'BUCKET_CAPACITY_CHANGED', message: 'Bucket capacity changed during allocation. Please retry.' },
  SUFFIX_POOL_EXHAUSTED: { httpStatus: 409, code: 'SUFFIX_POOL_EXHAUSTED', message: 'All unique suffixes are currently in use for this bucket.' },
  SUFFIX_COLLISION_RETRY_FAILED: { httpStatus: 409, code: 'SUFFIX_COLLISION_RETRY_FAILED', message: 'Could not reserve unique suffix after retries.' },
  DUPLICATE_UTR: { httpStatus: 409, code: 'DUPLICATE_UTR', message: 'UTR already used by another order.' },
  STORE_HANDLE_TAKEN: { httpStatus: 409, code: 'STORE_HANDLE_TAKEN', message: 'Store handle is already in use.' },

  ORDER_EXPIRED: { httpStatus: 409, code: 'ORDER_EXPIRED', message: 'Order has already expired.' },
  ORDER_EXPIRED_LATE_PAYMENT: { httpStatus: 409, code: 'ORDER_EXPIRED_LATE_PAYMENT', message: 'Order expired before UTR submission.' },
  ORDER_STATUS_INVALID_FOR_UTR: { httpStatus: 409, code: 'ORDER_STATUS_INVALID_FOR_UTR', message: 'Order status does not allow UTR submission.' },
  ORDER_NOT_CONFIRMABLE: { httpStatus: 409, code: 'ORDER_NOT_CONFIRMABLE', message: 'Order cannot be confirmed in current state.' },
  ORDER_NOT_RECONCILED: { httpStatus: 409, code: 'ORDER_NOT_RECONCILED', message: 'Only reconciled orders can be moved back to review.' },
  REOPEN_REQUIRED: { httpStatus: 409, code: 'REOPEN_REQUIRED', message: 'Disputed order must be reopened before confirmation.' },
  UTR_CORRECTION_ALREADY_USED: { httpStatus: 409, code: 'UTR_CORRECTION_ALREADY_USED', message: 'UTR correction has already been used for this order.' },
  INSUFFICIENT_BUCKET_BALANCE: { httpStatus: 409, code: 'INSUFFICIENT_BUCKET_BALANCE', message: 'Bucket collected amount is insufficient for rollback.' },
  SUFFIX_RESERVATION_CONFLICT: { httpStatus: 409, code: 'SUFFIX_RESERVATION_CONFLICT', message: 'Unable to restore suffix reservation for this order.' },

  BUCKET_INVARIANT_VIOLATION: { httpStatus: 500, code: 'BUCKET_INVARIANT_VIOLATION', message: 'Bucket accounting invariant failed.' },
  ORDER_CREATE_ATOMICITY_FAILED: { httpStatus: 500, code: 'ORDER_CREATE_ATOMICITY_FAILED', message: 'Failed to create order atomically.' },
  TRANSACTION_RETRY_EXHAUSTED: { httpStatus: 503, code: 'TRANSACTION_RETRY_EXHAUSTED', message: 'High contention, please retry.' },
  VENDOR_ACTIVE_BUCKET_EXISTS: { httpStatus: 409, code: 'VENDOR_ACTIVE_BUCKET_EXISTS', message: 'Vendor already has an active bucket.' },
  INTERNAL_ERROR: { httpStatus: 500, code: 'INTERNAL_ERROR', message: 'Internal server error.' },
};

function buildError(key, overrides = {}) {
  const base = ERROR_DEFS[key] || ERROR_DEFS.INTERNAL_ERROR;
  return {
    ...base,
    ...overrides,
  };
}

function sendError(res, err) {
  if (err && err.type === 'entity.parse.failed') {
    return res.status(400).json({
      success: false,
      code: 'INVALID_INPUT',
      message: 'Malformed JSON request body.',
      details: null,
    });
  }

  const httpStatus = Number(err?.httpStatus) || 500;
  const code = err?.code || (httpStatus === 400 ? 'INVALID_INPUT' : 'INTERNAL_ERROR');
  const isServerError = httpStatus >= 500;
  const message = isServerError && config.isProduction && !err?.httpStatus
    ? 'Internal server error.'
    : (err?.message || 'Internal server error.');

  return res.status(httpStatus).json({
    success: false,
    code,
    message,
    details: config.isProduction && isServerError ? null : (err?.details || null),
  });
}

function success(data = {}, message = 'OK') {
  return {
    success: true,
    message,
    ...data,
  };
}

module.exports = {
  ERROR_DEFS,
  buildError,
  sendError,
  success,
};
