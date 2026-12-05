/**
 * Key-order-independent variant equality check.
 */
export function areVariantsEqual(a, b) {
  if (!a && !b) return true;
  if (!a || !b || typeof a !== 'object' || typeof b !== 'object') {
    return String(a || '') === String(b || '');
  }
  const keysA = Object.keys(a)
    .filter((k) => a[k] !== undefined && a[k] !== null && a[k] !== '')
    .sort();
  const keysB = Object.keys(b)
    .filter((k) => b[k] !== undefined && b[k] !== null && b[k] !== '')
    .sort();
  if (keysA.length !== keysB.length) return false;
  return keysA.every((key, idx) => key === keysB[idx] && String(a[key]) === String(b[key]));
}
