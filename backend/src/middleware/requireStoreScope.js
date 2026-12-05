const { buildError } = require('../constants/paymentErrors');

function normalizeStoreHandle(value) {
  return String(value || '').trim().toLowerCase();
}

/**
 * Enforces tenant scoping strictly from verified Firebase JWT custom claims.
 * Never trusts self-editable Firestore profile fields for authorization.
 */
function requireStoreScope(req, _res, next) {
  const tokenStoreHandle = normalizeStoreHandle(
    req.auth?.tokenStoreHandle || req.auth?.claims?.storeHandle || req.auth?.claims?.store_handle
  );

  if (!tokenStoreHandle) {
    return next(buildError('STORE_SCOPE_REQUIRED'));
  }

  req.storeHandleScope = tokenStoreHandle;
  return next();
}

module.exports = requireStoreScope;
