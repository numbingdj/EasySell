const test = require('node:test');
const assert = require('node:assert/strict');

const {
  injectSeoIntoHtml,
  isCrawlerUserAgent,
  parseSeoRoute,
  resolveSeoMetadata,
  serializeJsonLdSafe,
} = require('../../src/utils/seoMetaBuilder');

function makeDb(collections = {}) {
  return {
    collection(name) {
      const entries = collections[name] || [];
      return {
        where(field, op, value) {
          const matched = entries.filter((item) => {
            const fieldValue = item.data[field];
            if (op === '==') return fieldValue === value;
            return false;
          });
          return {
            limit() {
              return {
                async get() {
                  return {
                    empty: matched.length === 0,
                    docs: matched.map((item) => ({
                      id: item.id,
                      data: () => ({ ...item.data }),
                    })),
                  };
                },
              };
            },
          };
        },
        doc(id) {
          return {
            async get() {
              const found = entries.find((item) => item.id === id);
              return found
                ? { exists: true, id: found.id, data: () => ({ ...found.data }) }
                : { exists: false };
            },
          };
        },
      };
    },
  };
}

test('isCrawlerUserAgent recognizes social preview bots and search crawlers only', () => {
  assert.equal(isCrawlerUserAgent('WhatsApp/2.23.20.0 A'), true);
  assert.equal(isCrawlerUserAgent('Twitterbot/1.0'), true);
  assert.equal(isCrawlerUserAgent('Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)'), true);
  assert.equal(isCrawlerUserAgent('Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0.0.0 Safari/537.36'), false);
});

test('parseSeoRoute extracts catalogue and product parameters', () => {
  assert.deepEqual(parseSeoRoute('/catalogue/cat_1/'), {
    type: 'catalogue',
    pathname: '/catalogue/cat_1',
    catalogueId: 'cat_1',
  });
  assert.deepEqual(parseSeoRoute('/product/cat_1/prod_9?utm_source=wa'), {
    type: 'product',
    pathname: '/product/cat_1/prod_9',
    catalogueId: 'cat_1',
    productId: 'prod_9',
  });
});

test('resolveSeoMetadata protects private B2B pricing in product JSON-LD and meta', async () => {
  const db = makeDb({
    stores: [
      {
        id: 'seller_1',
        data: {
          ownerUid: 'seller_1',
          storeHandle: 'damn',
          businessName: 'Damn Wholesale',
          storeMode: 'private',
          logoUrl: 'https://res.cloudinary.com/demo/damn-logo.png',
        },
      },
    ],
    products: [
      {
        id: 'prod_1',
        data: {
          userId: 'seller_1',
          catalogueId: 'cat_1',
          title: 'Heavy Brass Valve',
          price: 1499,
          imageUrl: 'https://res.cloudinary.com/demo/valve.png',
          isVisibleInCatalogue: true,
        },
      },
    ],
  });

  const privateMeta = await resolveSeoMetadata({
    db,
    host: 'damn.store.mmproperty.in',
    rawPath: '/product/cat_1/prod_1',
  });

  assert.equal(privateMeta.title, 'Heavy Brass Valve | Damn Wholesale');
  assert.equal(privateMeta.ogImage, 'https://res.cloudinary.com/demo/valve.png');
  assert.equal(privateMeta.noindex, false);
  const productNode = privateMeta.jsonLd['@graph'].find((node) => node['@type'] === 'Product');
  assert.equal(productNode.offers, undefined);
  assert.doesNotMatch(privateMeta.description, /1499/);
});

test('resolveSeoMetadata includes Offer pricing for public storefront products', async () => {
  const db = makeDb({
    stores: [
      {
        id: 'seller_pub',
        data: {
          ownerUid: 'seller_pub',
          storeHandle: 'retailhub',
          businessName: 'Retail Hub',
          storeMode: 'public',
        },
      },
    ],
    products: [
      {
        id: 'prod_pub',
        data: {
          userId: 'seller_pub',
          catalogueId: 'cat_2',
          title: 'Cotton Kurta',
          price: 899,
          discountedPrice: 699,
          isVisibleInCatalogue: true,
        },
      },
    ],
  });

  const publicMeta = await resolveSeoMetadata({
    db,
    host: 'retailhub.store.mmproperty.in',
    rawPath: '/product/cat_2/prod_pub',
  });

  const productNode = publicMeta.jsonLd['@graph'].find((node) => node['@type'] === 'Product');
  assert.equal(productNode.offers.price, 699);
  assert.equal(productNode.offers.priceCurrency, 'INR');
});

test('injectSeoIntoHtml and serializeJsonLdSafe escape dangerous script sequences cleanly', () => {
  const safeJson = serializeJsonLdSafe({ name: '</script><script>alert(1)</script>' });
  assert.doesNotMatch(safeJson, /<\/script>/);

  const template = [
    '<!DOCTYPE html><html><head>',
    '<title>Default Title</title>',
    '<meta name="description" content="Default desc" />',
    '<meta name="robots" content="index, follow" />',
    '<meta property="og:title" content="Old" />',
    '<script type="application/ld+json" id="easysell-jsonld">{}</script>',
    '</head><body><div id="root"></div><script src="/static/js/main.js"></script></body></html>',
  ].join('');

  const html = injectSeoIntoHtml(template, {
    title: 'Summer Drop | Damn',
    siteName: 'Damn',
    description: 'Shop "new" arrivals & sets',
    canonicalUrl: 'https://damn.store.mmproperty.in/catalogue/c1',
    ogType: 'website',
    ogImage: 'https://res.cloudinary.com/demo/c1.png',
    noindex: false,
    jsonLd: { '@type': 'CollectionPage', name: 'Summer Drop' },
  });

  assert.match(html, /<title>Summer Drop \| Damn<\/title>/);
  assert.match(html, /<link rel="canonical" href="https:\/\/damn\.store\.mmproperty\.in\/catalogue\/c1" \/>/);
  assert.match(html, /<meta property="og:image" content="https:\/\/res\.cloudinary\.com\/demo\/c1\.png" \/>/);
  assert.match(html, /<script src="\/static\/js\/main\.js"><\/script>/);
});
