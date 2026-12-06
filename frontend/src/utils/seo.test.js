import {
  buildBreadcrumbList,
  buildCanonicalUrl,
  buildCatalogueJsonLd,
  buildPageTitle,
  buildPlatformJsonLd,
  buildProductJsonLd,
  buildStorefrontJsonLd,
  truncateDescription,
} from './seo';

describe('SEO utilities', () => {
  test('builds clean canonical URLs without query or trailing slash noise', () => {
    expect(buildCanonicalUrl('/catalogue/cat_1?ref=share#top', 'https://acme.store.mmproperty.in')).toBe(
      'https://acme.store.mmproperty.in/catalogue/cat_1'
    );
    expect(buildCanonicalUrl('/', 'https://store.mmproperty.in')).toBe(
      'https://store.mmproperty.in/'
    );
    expect(buildCanonicalUrl('/about-us/', 'https://store.mmproperty.in')).toBe(
      'https://store.mmproperty.in/about-us'
    );
  });

  test('formats page titles without duplicating brand name', () => {
    expect(buildPageTitle('Cotton Kurta', 'Acme Wholesale')).toBe('Cotton Kurta | Acme Wholesale');
    expect(buildPageTitle('EasySell', 'EasySell')).toBe('EasySell');
    expect(buildPageTitle('About EasySell', 'EasySell')).toBe('About EasySell');
    expect(buildPageTitle('', 'Acme Wholesale')).toBe('Acme Wholesale');
  });

  test('truncates long descriptions cleanly at word boundaries', () => {
    const longText = 'Wholesale cotton shirts crafted in small batches with bulk volume discounts and nationwide dispatch across India for verified retail partners.';
    const truncated = truncateDescription(longText, 90);
    expect(truncated.length).toBeLessThanOrEqual(90);
    expect(truncated.endsWith('…')).toBe(true);
  });

  test('emits platform, storefront, and catalogue JSON-LD graphs', () => {
    const platform = buildPlatformJsonLd({
      origin: 'https://store.mmproperty.in',
      stores: [{ storeHandle: 'acme', businessName: 'Acme Goods' }],
    });
    expect(platform['@context']).toBe('https://schema.org');
    expect(platform['@graph'].some((n) => n['@type'] === 'SoftwareApplication')).toBe(true);
    expect(platform['@graph'].some((n) => n['@type'] === 'ItemList')).toBe(true);

    const storefront = buildStorefrontJsonLd({
      origin: 'https://acme.store.mmproperty.in',
      storeName: 'Acme Goods',
      catalogues: [{ id: 'cat_1', name: 'Summer Wear' }],
    });
    expect(storefront['@graph'].some((n) => n['@type'] === 'Store')).toBe(true);

    const catalogue = buildCatalogueJsonLd({
      origin: 'https://acme.store.mmproperty.in',
      storeName: 'Acme Goods',
      catalogue: { id: 'cat_1', name: 'Summer Wear' },
      products: [{ id: 'prod_1', title: 'Linen Shirt' }],
    });
    expect(catalogue['@graph'].some((n) => n['@type'] === 'CollectionPage')).toBe(true);
    expect(buildBreadcrumbList([{ name: 'Home', path: '/' }], 'https://acme.store.mmproperty.in')['@type']).toBe(
      'BreadcrumbList'
    );
  });

  test('omits product offer price on private storefronts and includes it on public storefronts', () => {
    const product = { id: 'p1', title: 'Bulk Cotton Yarn', sku: 'YRN-01', category: 'Textiles' };

    const privateLd = buildProductJsonLd({
      origin: 'https://b2b.store.mmproperty.in',
      storeName: 'B2B Yarn Co',
      product,
      catalogueId: 'cat_1',
      isPublicStore: false,
      finalPriceWithTax: 1450,
      inStock: true,
    });
    const privateProductNode = privateLd['@graph'].find((n) => n['@type'] === 'Product');
    expect(privateProductNode.offers).toBeUndefined();

    const publicLd = buildProductJsonLd({
      origin: 'https://retail.store.mmproperty.in',
      storeName: 'Retail Yarn Co',
      product,
      catalogueId: 'cat_1',
      isPublicStore: true,
      finalPriceWithTax: 1450,
      inStock: true,
    });
    const publicProductNode = publicLd['@graph'].find((n) => n['@type'] === 'Product');
    expect(publicProductNode.offers).toEqual(
      expect.objectContaining({
        '@type': 'Offer',
        priceCurrency: 'INR',
        price: '1450.00',
        availability: 'https://schema.org/InStock',
      })
    );
  });
});
