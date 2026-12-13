import {
  getAvailableSortOptions,
  getEffectiveSortPrice,
  sortCatalogueProducts,
} from './catalogueSort';

describe('catalogueSort', () => {
  const sampleProducts = [
    { id: '1', title: 'Zinc Bolt', price: 250 },
    { id: '2', title: 'Anchor Nut', price: 120, discountedPrice: 90 },
    { id: '3', title: 'Steel Washer', price: 400, variants: [{ price: 150 }] },
    { id: '4', title: 'Custom Bracket', price: 0 },
  ];

  test('hides price sort options unless viewer has pricing access', () => {
    const gated = getAvailableSortOptions(false).map((opt) => opt.value);
    const unlocked = getAvailableSortOptions(true).map((opt) => opt.value);

    expect(gated).toEqual(['featured', 'title-asc', 'title-desc']);
    expect(unlocked).toEqual(['featured', 'title-asc', 'title-desc', 'price-asc', 'price-desc']);
  });

  test('ignores price sort requests when viewer lacks access', () => {
    const result = sortCatalogueProducts(sampleProducts, 'price-asc', false);
    expect(result.map((p) => p.id)).toEqual(['1', '2', '3', '4']);
  });

  test('sorts alphabetically ascending and descending without mutating input', () => {
    const asc = sortCatalogueProducts(sampleProducts, 'title-asc', false);
    const desc = sortCatalogueProducts(sampleProducts, 'title-desc', false);

    expect(asc.map((p) => p.title)).toEqual(['Anchor Nut', 'Custom Bracket', 'Steel Washer', 'Zinc Bolt']);
    expect(desc.map((p) => p.title)).toEqual(['Zinc Bolt', 'Steel Washer', 'Custom Bracket', 'Anchor Nut']);
    expect(sampleProducts.map((p) => p.id)).toEqual(['1', '2', '3', '4']);
  });

  test('sorts by effective price (variant -> discounted -> base) with missing prices last', () => {
    expect(getEffectiveSortPrice(sampleProducts[1])).toBe(90);
    expect(getEffectiveSortPrice(sampleProducts[2])).toBe(150);
    expect(getEffectiveSortPrice(sampleProducts[3])).toBeNull();

    const asc = sortCatalogueProducts(sampleProducts, 'price-asc', true);
    const desc = sortCatalogueProducts(sampleProducts, 'price-desc', true);

    expect(asc.map((p) => p.id)).toEqual(['2', '3', '1', '4']);
    expect(desc.map((p) => p.id)).toEqual(['1', '3', '2', '4']);
  });
});
