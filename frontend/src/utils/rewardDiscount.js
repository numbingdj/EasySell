export const isDiscountReward = (reward) => (
  reward?.type === 'percent_off' || reward?.type === 'flat_off'
);

export const getRewardSavings = (reward, total) => {
  const safeTotal = Number(total || 0);
  if (!reward || !isDiscountReward(reward) || !Number.isFinite(safeTotal) || safeTotal <= 0) {
    return 0;
  }
  const value = Number(reward.value || 0);
  if (!Number.isFinite(value) || value <= 0) {
    return 0;
  }
  if (reward.type === 'percent_off') {
    const cappedPct = Math.min(value, 100);
    return safeTotal * (cappedPct / 100);
  }
  if (reward.type === 'flat_off') {
    return Math.min(value, safeTotal);
  }
  return 0;
};

export const formatRewardLabel = (reward) => (
  reward?.type === 'percent_off'
    ? `${Number(reward.value || 0)}% off`
    : `₹${Number(reward?.value || 0)} off`
);
