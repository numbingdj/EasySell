const PHONE_REGEX = /^[0-9]{10}$/;
const GST_REGEX = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$/;
const PAN_REGEX = /^[A-Z]{5}[0-9]{4}[A-Z]{1}$/;

export function validateBuyerProfileField(name, value, { isPublicStore = false } = {}) {
  const safeValue = String(value ?? '');
  if (name === 'name') {
    const trimmed = safeValue.trim();
    if (!trimmed) return 'Full name is required';
    if (trimmed.length < 3) return 'Name must be at least 3 characters';
    return '';
  }
  if (name === 'phone') {
    if (!safeValue) return 'Phone number is required';
    if (!PHONE_REGEX.test(safeValue)) return 'Must be a valid 10-digit number';
    return '';
  }
  if (name === 'gstPan') {
    const val = safeValue.trim().toUpperCase();
    if (!val) {
      return isPublicStore ? '' : 'GST or PAN number is required';
    }
    if (val.length === 10) {
      return PAN_REGEX.test(val) ? '' : 'Invalid PAN format (e.g., ABCDE1234F)';
    }
    if (val.length === 15) {
      return GST_REGEX.test(val) ? '' : 'Invalid GSTIN format';
    }
    return 'Enter valid PAN (10 chars) or GSTIN (15 chars)';
  }
  if (name === 'businessName') {
    return !isPublicStore && !safeValue.trim() ? 'Business name is required' : '';
  }
  if (name === 'address') {
    return !isPublicStore && !safeValue.trim() ? 'Address is required' : '';
  }
  return '';
}

export function validateBuyerProfileForm(formData = {}, options = {}) {
  const errors = {
    name: validateBuyerProfileField('name', formData.name, options),
    phone: validateBuyerProfileField('phone', formData.phone, options),
    gstPan: validateBuyerProfileField('gstPan', formData.gstPan, options),
    businessName: validateBuyerProfileField('businessName', formData.businessName, options),
    address: validateBuyerProfileField('address', formData.address, options),
  };
  const valid = Object.values(errors).every((err) => !err);
  return { valid, errors };
}
