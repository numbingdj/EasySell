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
