import { validateBuyerProfileField, validateBuyerProfileForm } from './buyerProfileValidation';

describe('buyerProfileValidation', () => {
  test('enforces full name and 10-digit phone rules uniformly', () => {
    expect(validateBuyerProfileField('name', '')).toBe('Full name is required');
    expect(validateBuyerProfileField('name', 'Ab')).toBe('Name must be at least 3 characters');
    expect(validateBuyerProfileField('name', 'Asha Traders')).toBe('');

    expect(validateBuyerProfileField('phone', '98765')).toBe('Must be a valid 10-digit number');
    expect(validateBuyerProfileField('phone', '9876543210')).toBe('');
  });

  test('validates PAN/GSTIN and skips private-store business fields on public stores', () => {
    expect(validateBuyerProfileField('gstPan', 'ABCDE1234F', { isPublicStore: false })).toBe('');
    expect(validateBuyerProfileField('gstPan', '27ABCDE1234F1Z5', { isPublicStore: false })).toBe('');
    expect(validateBuyerProfileField('gstPan', 'INVALID', { isPublicStore: false })).toBe(
      'Enter valid PAN (10 chars) or GSTIN (15 chars)'
    );
    expect(validateBuyerProfileField('gstPan', '', { isPublicStore: true })).toBe('');

    const publicResult = validateBuyerProfileForm(
      { name: 'Riya Shah', phone: '9876543210', gstPan: '', businessName: '', address: '' },
      { isPublicStore: true }
    );
    expect(publicResult.valid).toBe(true);

    const privateResult = validateBuyerProfileForm(
      { name: 'Riya Shah', phone: '9876543210', gstPan: '', businessName: '', address: '' },
      { isPublicStore: false }
    );
    expect(privateResult.valid).toBe(false);
    expect(privateResult.errors.businessName).toBe('Business name is required');
  });
});
