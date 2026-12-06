import {
  findMatchingVariant,
  getVariantOptionPriceDiff,
  resolveProductDisplayState,
} from './productPricing';

const baseProduct = {
  id: 'prod_1',
  price: 1000,
  discountedPrice: 800,
  taxRate: 18,
  inStock: true,
  availableQuantity: 10,
  minOrderQty: 2,
  hasVariants: true,
  variantOptions: { Size: ['M', 'L'], Color: ['Red', 'Blue'] },
  variants: [
    { options: { Size: 'M', Color: 'Red' }, priceModifier: 0, quantity: 5, inStock: true },
    { options: { Size: 'L', Color: 'Blue' }, priceModifier: 100, quantity: 1, inStock: true },
  ],
};

describe('productPricing', () => {
  test('findMatchingVariant matches complete option map or returns unavailable/null', () => {
    expect(findMatchingVariant(baseProduct, { Size: 'M' })).toBeNull();
    expect(findMatchingVariant(baseProduct, { Size: 'L', Color: 'Blue' })?.priceModifier).toBe(100);
    expect(findMatchingVariant(baseProduct, { Size: 'L', Color: 'Red' })).toBe('unavailable');
  });

  test('getVariantOptionPriceDiff returns non-zero delta when all other options selected', () => {
    expect(getVariantOptionPriceDiff(baseProduct, { Size: 'L' }, 'Color', 'Blue')).toBe(100);
    expect(getVariantOptionPriceDiff(baseProduct, { Size: 'M' }, 'Color', 'Red')).toBeNull();
  });

  test('resolveProductDisplayState computes discounted tax-inclusive total and enforces MOQ vs variant qty', () => {
    // Base price 1000 -> discounted 800 + variant 100 = 900 pre-tax; +18% tax = 1062
    // Selected L/Blue has qty=1 < minOrderQty=2 -> treated as out of stock for MOQ
    const moqBlocked = resolveProductDisplayState({
      product: baseProduct,
      selectedVariant: baseProduct.variants[1],
      inventoryTracking: true,
    });
    expect(moqBlocked.effectivePricePreTax).toBe(900);
    expect(moqBlocked.taxAmount).toBe(162);
    expect(moqBlocked.finalPriceWithTax).toBe(1062);
    expect(moqBlocked.showStrikeThrough).toBe(true);
    expect(moqBlocked.isAddToCartDisabled).toBe(true);
    expect(moqBlocked.stockStatus).toBe('Min order 2 (1 available)');

    // When inventoryTracking is false, MOQ does not block adding variant
    const trackingOff = resolveProductDisplayState({
      product: baseProduct,
      selectedVariant: baseProduct.variants[1],
      inventoryTracking: false,
    });
    expect(trackingOff.isAddToCartDisabled).toBe(false);
    expect(trackingOff.stockStatus).toBe('In stock');
  });

  test('resolveProductDisplayState handles backorder pre-order and unlimited (-1) stock', () => {
    const backorder = resolveProductDisplayState({
      product: { price: 500, inStock: false, availableQuantity: 0, allowBackorders: true },
      selectedVariant: null,
      inventoryTracking: true,
    });
    expect(backorder.buttonText).toBe('Pre-order');
    expect(backorder.isBackorder).toBe(true);
    expect(backorder.isAddToCartDisabled).toBe(false);

    const unlimited = resolveProductDisplayState({
      product: { price: 500, inStock: false, availableQuantity: -1 },
      selectedVariant: null,
      inventoryTracking: true,
    });
    expect(unlimited.isUnlimitedStock).toBe(true);
    expect(unlimited.stockStatus).toBe('In stock');
    expect(unlimited.maxQty).toBeUndefined();
  });
});
