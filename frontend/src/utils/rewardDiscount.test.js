import { formatRewardLabel, isDiscountReward, getRewardSavings } from './rewardDiscount';

describe('rewardDiscount helpers', () => {
  test('identifies discount rewards vs shipping/custom rewards', () => {
    expect(isDiscountReward({ type: 'percent_off' })).toBe(true);
    expect(isDiscountReward({ type: 'flat_off' })).toBe(true);
    expect(isDiscountReward({ type: 'free_shipping' })).toBe(false);
    expect(isDiscountReward({ type: 'custom' })).toBe(false);
    expect(isDiscountReward(null)).toBe(false);
  });

  test('computes percent_off and flat_off savings without exceeding order total', () => {
    expect(getRewardSavings({ type: 'percent_off', value: 15 }, 1000)).toBe(150);
    expect(getRewardSavings({ type: 'percent_off', value: 150 }, 1000)).toBe(1000);
    expect(getRewardSavings({ type: 'flat_off', value: 250 }, 1000)).toBe(250);
    expect(getRewardSavings({ type: 'flat_off', value: 1500 }, 1000)).toBe(1000);
    expect(getRewardSavings({ type: 'flat_off', value: 100 }, 0)).toBe(0);
    expect(getRewardSavings({ type: 'custom', value: 100 }, 500)).toBe(0);
  });

  test('formats percent_off and flat_off labels clearly', () => {
    expect(formatRewardLabel({ type: 'percent_off', value: 10 })).toBe('10% off');
    expect(formatRewardLabel({ type: 'flat_off', value: 250 })).toBe('₹250 off');
    expect(formatRewardLabel(null)).toBe('₹0 off');
  });
});
