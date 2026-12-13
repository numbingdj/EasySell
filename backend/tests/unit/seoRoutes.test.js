const test = require('node:test');
const assert = require('node:assert/strict');
const express = require('express');
const http = require('node:http');

const {
  buildRobotsTxt,
  buildSitemapXml,
  escapeXml,
  resolveHostTarget,
} = require('../../src/utils/seoDocumentBuilder');
const { createSeoRouter } = require('../../src/routes/seoRoutes');

function makeMockDb(collections = {}) {
  return {
    collection(name) {
      const items = collections[name] || [];
      return {
        where(field, op, value) {
          const filtered = items.filter((item) => {
            const val = item.data[field];
            if (op === '!=') return val !== undefined && val !== null && val !== value;
            if (op === '==') return val === value;
            return true;
          });
          return {
            limit() {
              return {
                async get() {
                  return {
                    empty: filtered.length === 0,
                    docs: filtered.map((entry) => ({
                      id: entry.id,
                      data: () => ({ ...entry.data }),
                    })),
                  };
                },
              };
            },
          };
        },
        doc(docId) {
          return {
            async get() {
              const found = items.find((item) => item.id === docId);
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

function requestText(server, path, headers = {}) {
  return new Promise((resolve, reject) => {
    const addr = server.address();
    const req = http.request(
      { hostname: '127.0.0.1', port: addr.port, path, method: 'GET', headers },
      (res) => {
        let body = '';
        res.on('data', (chunk) => {
          body += chunk;
        });
        res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body }));
      }
    );
    req.on('error', reject);
    req.end();
  });
}

test('resolveHostTarget classifies root, subdomains, and custom domains', () => {
  assert.deepEqual(resolveHostTarget('store.mmproperty.in', 'store.mmproperty.in'), {
    type: 'main',
    host: 'store.mmproperty.in',
  });
  assert.deepEqual(resolveHostTarget('www.store.mmproperty.in', 'store.mmproperty.in'), {
    type: 'main',
    host: 'store.mmproperty.in',
  });
  assert.deepEqual(resolveHostTarget('damn.store.mmproperty.in:443', 'store.mmproperty.in'), {
    type: 'subdomain',
    handle: 'damn',
    host: 'damn.store.mmproperty.in',
  });
  assert.deepEqual(resolveHostTarget('shop.acme.in', 'store.mmproperty.in'), {
    type: 'customDomain',
    domain: 'shop.acme.in',
    host: 'shop.acme.in',
  });
});

test('escapeXml and buildSitemapXml escape entities and deduplicate URLs', () => {
  assert.equal(escapeXml('A & B <"test">'), 'A &amp; B &lt;&quot;test&quot;&gt;');
  const xml = buildSitemapXml([
    { loc: 'https://store.mmproperty.in/', priority: '1.0' },
    { loc: 'https://store.mmproperty.in/', priority: '0.5' },
    {
      loc: 'https://acme.store.mmproperty.in/product/c1/p1',
      imageUrl: 'https://res.cloudinary.com/demo/a&b.png',
      imageTitle: 'Kurta & Set',
    },
  ]);
  assert.equal((xml.match(/<loc>/g) || []).length, 2);
  assert.match(xml, /<image:loc>https:\/\/res\.cloudinary\.com\/demo\/a&amp;b\.png<\/image:loc>/);
  assert.match(xml, /<image:title>Kurta &amp; Set<\/image:title>/);
});

test('buildRobotsTxt binds Sitemap to active host and disallows private paths', () => {
  const txt = buildRobotsTxt('damn.store.mmproperty.in');
  assert.match(txt, /Disallow: \/checkout/);
  assert.match(txt, /Disallow: \/api\//);
  assert.match(txt, /Sitemap: https:\/\/damn\.store\.mmproperty\.in\/sitemap\.xml/);
});

test('seoRoutes serves host-aware sitemap.xml and robots.txt for main and tenant storefronts', async () => {
  const mockDb = makeMockDb({
    stores: [
      {
        id: 'seller_1',
        data: {
          ownerUid: 'seller_1',
          storeHandle: 'damn',
          businessName: 'Damn Goods',
          rewardsEnabled: true,
          logoUrl: 'https://res.cloudinary.com/demo/logo.png',
        },
      },
    ],
    catalogues: [
      {
        id: 'cat_1',
        data: { userId: 'seller_1', name: 'Summer Collection' },
      },
    ],
    products: [
      {
        id: 'prod_visible',
        data: { userId: 'seller_1', catalogueId: 'cat_1', title: 'Cotton Shirt', isVisibleInCatalogue: true },
      },
      {
        id: 'prod_hidden',
        data: { userId: 'seller_1', catalogueId: 'cat_1', title: 'Draft Item', isVisibleInCatalogue: false },
      },
    ],
  });

  const app = express();
  app.use('/', createSeoRouter({ dbProvider: () => mockDb }));
  const server = app.listen(0);

  try {
    const mainSitemap = await requestText(server, '/sitemap.xml', { Host: 'store.mmproperty.in' });
    assert.equal(mainSitemap.status, 200);
    assert.match(mainSitemap.headers['content-type'], /application\/xml/);
    assert.match(mainSitemap.body, /https:\/\/store\.mmproperty\.in\/privacy-policy/);
    assert.doesNotMatch(mainSitemap.body, /damn\.store\.mmproperty\.in/);

    const sitemapIndex = await requestText(server, '/sitemap-index.xml', { Host: 'store.mmproperty.in' });
    assert.equal(sitemapIndex.status, 200);
    assert.match(sitemapIndex.body, /<sitemapindex/);
    assert.match(sitemapIndex.body, /https:\/\/store\.mmproperty\.in\/sitemap\.xml/);
    assert.match(sitemapIndex.body, /https:\/\/damn\.store\.mmproperty\.in\/sitemap\.xml/);

    const tenantSitemap = await requestText(server, '/sitemap.xml', { Host: 'damn.store.mmproperty.in' });
    assert.equal(tenantSitemap.status, 200);
    assert.match(tenantSitemap.body, /https:\/\/damn\.store\.mmproperty\.in\/catalogue\/cat_1/);
    assert.match(tenantSitemap.body, /https:\/\/damn\.store\.mmproperty\.in\/product\/cat_1\/prod_visible/);
    assert.match(tenantSitemap.body, /https:\/\/damn\.store\.mmproperty\.in\/rewards/);
    assert.doesNotMatch(tenantSitemap.body, /prod_hidden/);

    const tenantRobots = await requestText(server, '/robots.txt', { Host: 'damn.store.mmproperty.in' });
    assert.equal(tenantRobots.status, 200);
    assert.match(tenantRobots.body, /Sitemap: https:\/\/damn\.store\.mmproperty\.in\/sitemap\.xml/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test('seoRoutes injects store and product metadata for crawlers while leaving non-bot root untouched', async () => {
  const mockDb = makeMockDb({
    stores: [
      {
        id: 'seller_1',
        data: {
          ownerUid: 'seller_1',
          storeHandle: 'damn',
          businessName: 'Damn Wholesale',
          storeMode: 'private',
          logoUrl: 'https://res.cloudinary.com/demo/logo.png',
        },
      },
    ],
    products: [
      {
        id: 'prod_visible',
        data: {
          userId: 'seller_1',
          catalogueId: 'cat_1',
          title: 'Cotton Shirt',
          price: 950,
          imageUrl: 'https://res.cloudinary.com/demo/shirt.png',
          isVisibleInCatalogue: true,
        },
      },
    ],
  });

  const app = express();
  app.use(
    '/',
    createSeoRouter({
      dbProvider: () => mockDb,
      templateLoader: async () =>
        '<!DOCTYPE html><html><head><title>Default</title><script type="application/ld+json" id="easysell-jsonld">{}</script></head><body><div id="root"></div></body></html>',
    })
  );
  app.get('/', (_req, res) => res.send('Vyparsetu Backend is running!'));
  const server = app.listen(0);

  try {
    const humanRoot = await requestText(server, '/', {
      Host: 'damn.store.mmproperty.in',
      'User-Agent': 'Mozilla/5.0 Chrome/120.0.0.0',
    });
    assert.equal(humanRoot.status, 200);
    assert.equal(humanRoot.body, 'Vyparsetu Backend is running!');

    const botStore = await requestText(server, '/', {
      Host: 'damn.store.mmproperty.in',
      'User-Agent': 'WhatsApp/2.23.20.0 A',
    });
    assert.equal(botStore.status, 200);
    assert.match(botStore.headers['content-type'], /text\/html/);
    assert.equal(botStore.headers.vary, 'User-Agent');
    assert.match(botStore.body, /<title>Damn Wholesale<\/title>/);
    assert.match(botStore.body, /og:image" content="https:\/\/res\.cloudinary\.com\/demo\/logo\.png"/);

    const botProduct = await requestText(server, '/product/cat_1/prod_visible', {
      Host: 'damn.store.mmproperty.in',
      'User-Agent': 'Googlebot/2.1 (+http://www.google.com/bot.html)',
    });
    assert.equal(botProduct.status, 200);
    assert.match(botProduct.body, /<title>Cotton Shirt \| Damn Wholesale<\/title>/);
    assert.doesNotMatch(botProduct.body, /"price":950/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
