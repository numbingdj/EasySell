import {
  formatCurrency,
  getOrderPaymentFlags,
  isRetryablePaymentSetupError,
  isValidUtrNumber,
} from './orderPaymentHelpers';

describe('orderPaymentHelpers', () => {
  test('isValidUtrNumber accepts strictly 12 numeric digits', () => {
    expect(isValidUtrNumber('123456789012')).toBe(true);
    expect(isValidUtrNumber(' 123456789012 ')).toBe(true);
    expect(isValidUtrNumber('12345678901')).toBe(false);
    expect(isValidUtrNumber('12345678901a')).toBe(false);
    expect(isValidUtrNumber('')).toBe(false);
  });

  test('isRetryablePaymentSetupError classifies transient capacity/retry errors', () => {
    expect(isRetryablePaymentSetupError('NO_BUCKET_AVAILABLE')).toBe(true);
    expect(isRetryablePaymentSetupError('suffix_pool_exhausted')).toBe(true);
    expect(isRetryablePaymentSetupError('INVALID_INPUT')).toBe(false);
  });

  test('getOrderPaymentFlags derives action states across lifecycle transitions', () => {
    const pending = getOrderPaymentFlags({ paymentOrderId: 'pay_1', paymentStatus: 'PENDING' }, null);
    expect(pending.canSubmitUtr).toBe(true);
    expect(pending.canCorrectUtr).toBe(false);
    expect(pending.paymentInProgress).toBe(false);
    expect(pending.paymentSetupStatus).toBe('READY');

    const submitted = getOrderPaymentFlags(
      { paymentOrderId: 'pay_1', paymentStatus: 'PENDING' },
      { paymentStatus: 'UTR_SUBMITTED' }
    );
    expect(submitted.canSubmitUtr).toBe(true);
    expect(submitted.canCorrectUtr).toBe(true);
    expect(submitted.paymentInProgress).toBe(true);

    const reconciled = getOrderPaymentFlags(
      { paymentOrderId: 'pay_1', paymentStatus: 'RECONCILED' },
      { paymentStatus: 'RECONCILED' }
    );
    expect(reconciled.canSubmitUtr).toBe(false);
    expect(reconciled.canCorrectUtr).toBe(false);
    expect(reconciled.paymentInProgress).toBe(true);
  });

  test('formatCurrency formats INR amounts cleanly', () => {
    expect(formatCurrency(250)).toBe('₹250.00');
    expect(formatCurrency(0)).toBe('₹0.00');
  });
});
