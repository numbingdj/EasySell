const { sendError } = require('../constants/paymentErrors');

function errorHandler(err, req, res, next) {
  if (res.headersSent) return next(err);
  if (!err?.httpStatus && err?.type !== 'entity.parse.failed') {
    const reqTag = req.requestId ? `[${req.requestId}]` : '[no-req-id]';
    console.error('[API Error]', reqTag, req.method, req.originalUrl, err?.message || err);
  }
  return sendError(res, err);
}

module.exports = errorHandler;
