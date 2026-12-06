export const RETRYABLE_PAYMENT_SETUP_CODES = new Set([
  'NO_BUCKET_AVAILABLE',
  'ORDER_TOO_LARGE_FOR_BUCKETS',
  'TRANSACTION_RETRY_EXHAUSTED',
  'SUFFIX_POOL_EXHAUSTED',
  'ORDER_CREATE_ATOMICITY_FAILED',
]);

export function formatCurrency(amount) {
  return `₹${(Number(amount) || 0).toFixed(2)}`;
}

export function isValidUtrNumber(utr) {
  return /^\d{12}$/.test(String(utr || '').trim());
}

export function isRetryablePaymentSetupError(code) {
  return RETRYABLE_PAYMENT_SETUP_CODES.has(String(code || '').trim().toUpperCase());
}

export function getOrderPaymentFlags(order, paymentInfo) {
  const paymentOrderId = order?.paymentOrderId || null;
  const paymentSetupStatus = order?.paymentSetupStatus || (paymentOrderId ? 'READY' : 'PENDING');
  const paymentSetupError = String(order?.paymentIntegrationError || '').trim();
  const paymentSetupErrorCode = String(order?.paymentIntegrationErrorCode || '').trim();
  const paymentSetupRetryable = Boolean(order?.paymentIntegrationRetryable);
  const effectivePaymentStatus = String(
    paymentInfo?.paymentStatus || order?.paymentStatus || 'PENDING'
  ).trim().toUpperCase();
  const canSubmitUtr = ['PENDING', 'UTR_SUBMITTED'].includes(effectivePaymentStatus);
  const canCorrectUtr = ['UTR_SUBMITTED', 'PAYMENT_UNDER_REVIEW'].includes(effectivePaymentStatus);
  const paymentInProgress = ['UTR_SUBMITTED', 'PAYMENT_UNDER_REVIEW', 'RECONCILED', 'DISPUTED'].includes(
    effectivePaymentStatus
  );

  return {
    paymentOrderId,
    paymentSetupStatus,
    paymentSetupError,
    paymentSetupErrorCode,
    paymentSetupRetryable,
    effectivePaymentStatus,
    canSubmitUtr,
    canCorrectUtr,
    paymentInProgress,
  };
}
