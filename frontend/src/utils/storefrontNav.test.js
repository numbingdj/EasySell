import { formatStoreLabel, getStorefrontNavLinks } from './storefrontNav';

describe('storefrontNav', () => {
  test('formats domain/handle slugs into readable store names', () => {
    expect(formatStoreLabel('mm-property.in')).toBe('Mm Property');
    expect(formatStoreLabel('acme_wholesale')).toBe('Acme Wholesale');
    expect(formatStoreLabel()).toBe('Store');
  });

  test('returns storefront links only when storefront context is active', () => {
    expect(getStorefrontNavLinks(true)).toHaveLength(3);
    expect(getStorefrontNavLinks(false)).toEqual([]);
  });
});
