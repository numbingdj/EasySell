/**
 * Exact integer paise arithmetic helpers to prevent IEEE-754 float drift.
 */

function isFiniteNumber(value) {
  const n = Number(value);
  return Number.isFinite(n);
}

function toPaise(rupees) {
  const n = Number(rupees);
  if (!Number.isFinite(n)) {
    throw new RangeError('Amount must be a finite number.');
  }
  return Math.round(n * 100);
}

function fromPaise(paise) {
  const n = Number(paise);
  if (!Number.isFinite(n)) {
    throw new RangeError('Paise value must be a finite number.');
  }
  return Math.round(n) / 100;
}

function isPositiveFiniteRupees(value) {
  const n = Number(value);
  return Number.isFinite(n) && n > 0;
}

function isWholeRupees(value) {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 && Math.abs(n - Math.round(n)) < 1e-9;
}

module.exports = {
  isFiniteNumber,
  toPaise,
  fromPaise,
  isPositiveFiniteRupees,
  isWholeRupees,
};
