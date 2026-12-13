const express = require('express');
const fs = require('node:fs/promises');
const path = require('node:path');
const config = require('../config/env');
const { getDb } = require('../utils/firebaseAdmin');
const {
  buildRobotsTxt,
  buildSitemapIndexXml,
  buildSitemapXml,
  resolveHostTarget,
  toIsoDate,
} = require('../utils/seoDocumentBuilder');
const {
  injectSeoIntoHtml,
  isCrawlerUserAgent,
  resolveSeoMetadata,
} = require('../utils/seoMetaBuilder');

let cachedTemplateHtml = null;

async function defaultTemplateLoader() {
  if (cachedTemplateHtml) return cachedTemplateHtml;

  const localBuildPath = path.resolve(__dirname, '../../../frontend/build/index.html');
  try {
    const fileHtml = await fs.readFile(localBuildPath, 'utf8');
    if (fileHtml && fileHtml.includes('</head>')) {
      cachedTemplateHtml = fileHtml;
      return fileHtml;
    }
  } catch {
    // Expected in Vercel backend service container where frontend build sits in another service.
  }

  const internalFrontendUrl = String(process.env.FRONTEND_INTERNAL_URL || '').trim();
  if (internalFrontendUrl) {
    try {
      const targetUrl = new URL('/index.html', internalFrontendUrl).toString();
      const response = await fetch(targetUrl, {
        headers: { 'User-Agent': 'EasySell-SeoMetaFetcher/1.0' },
        signal: AbortSignal.timeout(2500),
      });
      if (response.ok) {
        const remoteHtml = await response.text();
        if (remoteHtml && remoteHtml.includes('</head>')) {
          cachedTemplateHtml = remoteHtml;
          return remoteHtml;
        }
      }
    } catch (err) {
      console.warn('Frontend index.html fetch via service binding failed:', err?.message || err);
    }
  }

  return null;
}

function getRequestHost(req) {
  return req.headers['x-forwarded-host'] || req.headers.host || config.rootStorefrontDomain;
}

function pickProductImage(product = {}) {
  const mediaImg = Array.isArray(product.media)
    ? product.media.find((item) => item && item.type === 'image' && item.url)?.url || product.media[0]?.url
    : null;
  return mediaImg || product.imageUrl || (Array.isArray(product.images) ? product.images[0] : null) || null;
}

function collectMainEntries(rootDomain) {
  const base = `https://${rootDomain}`;
  return [
    { loc: `${base}/`, changefreq: 'daily', priority: '1.0' },
    { loc: `${base}/about-us`, changefreq: 'monthly', priority: '0.7' },
    { loc: `${base}/contact`, changefreq: 'monthly', priority: '0.6' },
    { loc: `${base}/privacy-policy`, changefreq: 'yearly', priority: '0.4' },
    { loc: `${base}/terms`, changefreq: 'yearly', priority: '0.4' },
    { loc: `${base}/shipping-refund-policy`, changefreq: 'yearly', priority: '0.4' },
  ];
}

async function collectSitemapIndexEntries(db, rootDomain) {
  const entries = [{ loc: `https://${rootDomain}/sitemap.xml` }];
  if (!db) return entries;

  const snap = await db
    .collection('stores')
    .where('storeHandle', '!=', '')
    .limit(500)
    .get();

  snap.docs.forEach((doc) => {
    const data = doc.data() || {};
    const handle = String(data.storeHandle || '').trim().toLowerCase();
    if (!handle) return;
    const customDomain = String(data.customDomain || '').trim().toLowerCase();
    const loc = customDomain
      ? `https://${customDomain}/sitemap.xml`
      : `https://${handle}.${rootDomain}/sitemap.xml`;
    entries.push({
      loc,
      lastmod: toIsoDate(data.updatedAt),
    });
  });

  return entries;
}

async function collectTenantEntries(db, target) {
  const base = `https://${target.host}`;
  const entries = [
    { loc: `${base}/`, changefreq: 'daily', priority: '1.0' },
    { loc: `${base}/about-us`, changefreq: 'monthly', priority: '0.7' },
    { loc: `${base}/contact`, changefreq: 'monthly', priority: '0.6' },
    { loc: `${base}/privacy-policy`, changefreq: 'yearly', priority: '0.4' },
    { loc: `${base}/terms`, changefreq: 'yearly', priority: '0.4' },
    { loc: `${base}/shipping-refund-policy`, changefreq: 'yearly', priority: '0.4' },
  ];

  if (!db) return entries;

  const storesRef = db.collection('stores');
  let storeSnap = null;
  if (target.type === 'customDomain' && target.domain) {
    storeSnap = await storesRef.where('customDomain', '==', target.domain).limit(1).get();
  } else if (target.type === 'subdomain' && target.handle) {
    storeSnap = await storesRef.where('storeHandle', '==', target.handle).limit(1).get();
  }

  if (!storeSnap || storeSnap.empty) return entries;

  const storeDoc = storeSnap.docs[0];
  const storeData = storeDoc.data() || {};
  const ownerUid = storeData.ownerUid || storeDoc.id;

  if (storeData.rewardsEnabled) {
    entries.push({ loc: `${base}/rewards`, changefreq: 'weekly', priority: '0.5' });
  }

  if (!ownerUid) return entries;

  const catSnap = await db.collection('catalogues').where('userId', '==', ownerUid).limit(200).get();
  catSnap.docs.forEach((doc) => {
    const cat = doc.data() || {};
    entries.push({
      loc: `${base}/catalogue/${doc.id}`,
      lastmod: toIsoDate(cat.updatedAt),
      changefreq: 'daily',
      priority: '0.9',
      imageUrl: cat.imageUrl || null,
      imageTitle: cat.name || 'Collection',
    });
  });

  const prodSnap = await db.collection('products').where('userId', '==', ownerUid).limit(1000).get();
  prodSnap.docs.forEach((doc) => {
    const product = doc.data() || {};
    if (product.isVisibleInCatalogue === false) return;
    const catId = product.catalogueId;
    const loc = catId ? `${base}/product/${catId}/${doc.id}` : `${base}/product/${doc.id}`;
    entries.push({
      loc,
      lastmod: toIsoDate(product.updatedAt),
      changefreq: 'weekly',
      priority: '0.8',
      imageUrl: pickProductImage(product),
      imageTitle: product.title || 'Product',
    });
  });

  return entries;
}

function createSeoRouter({ dbProvider = getDb, templateLoader = defaultTemplateLoader } = {}) {
  const router = express.Router();

  const handleRobots = (req, res) => {
    const target = resolveHostTarget(getRequestHost(req), config.rootStorefrontDomain);
    res.set('Content-Type', 'text/plain; charset=utf-8');
    res.set('Cache-Control', 'public, max-age=3600, s-maxage=3600');
    res.send(buildRobotsTxt(target.host));
  };

  const handleSitemap = async (req, res) => {
    const target = resolveHostTarget(getRequestHost(req), config.rootStorefrontDomain);
    let db = null;
    try {
      db = dbProvider();
    } catch {
      db = null;
    }

    let entries = [];
    try {
      entries = target.type === 'main'
        ? collectMainEntries(config.rootStorefrontDomain)
        : await collectTenantEntries(db, target);
    } catch (err) {
      console.error('Dynamic sitemap query failed, serving fallback entries:', err?.message || err);
      entries = target.type === 'main'
        ? collectMainEntries(config.rootStorefrontDomain)
        : await collectTenantEntries(null, target);
    }

    res.set('Content-Type', 'application/xml; charset=utf-8');
    res.set('Cache-Control', 'public, max-age=1800, s-maxage=3600');
    res.send(buildSitemapXml(entries));
  };

  const handleSitemapIndex = async (_req, res) => {
    let db = null;
    try {
      db = dbProvider();
    } catch {
      db = null;
    }

    let sitemaps = [];
    try {
      sitemaps = await collectSitemapIndexEntries(db, config.rootStorefrontDomain);
    } catch (err) {
      console.error('Sitemap index query failed, serving fallback entries:', err?.message || err);
      sitemaps = await collectSitemapIndexEntries(null, config.rootStorefrontDomain);
    }

    res.set('Content-Type', 'application/xml; charset=utf-8');
    res.set('Cache-Control', 'public, max-age=1800, s-maxage=3600');
    res.send(buildSitemapIndexXml(sitemaps));
  };

  const handleSeoHtml = async (req, res, next) => {
    const isCrawler = isCrawlerUserAgent(req.headers['user-agent']);
    const explicitRender = req.query?.__seo === '1';
    if (req.path === '/' && !isCrawler && !explicitRender) {
      return next();
    }

    let db = null;
    try {
      db = dbProvider();
    } catch {
      db = null;
    }

    const host = getRequestHost(req);
    const rawPath = String(req.query?.path || req.originalUrl || req.path || '/');
    const [metadata, templateHtml] = await Promise.all([
      resolveSeoMetadata({
        db,
        host,
        rootDomain: config.rootStorefrontDomain,
        rawPath,
      }),
      templateLoader().catch(() => null),
    ]);

    const html = injectSeoIntoHtml(templateHtml, metadata);
    res.set('Content-Type', 'text/html; charset=utf-8');
    res.set('Vary', 'User-Agent');
    res.set('Cache-Control', 'public, max-age=300, s-maxage=900');
    return res.send(html);
  };

  router.get('/robots.txt', handleRobots);
  router.get('/sitemap.xml', handleSitemap);
  router.get('/sitemap-index.xml', handleSitemapIndex);
  router.get('/render', handleSeoHtml);
  router.get('/', handleSeoHtml);
  router.get('/catalogue/:catalogueId', handleSeoHtml);
  router.get('/product/:catalogueId/:productId', handleSeoHtml);
  router.get('/product/:productId', handleSeoHtml);
  router.get('/about-us', handleSeoHtml);
  router.get('/contact', handleSeoHtml);
  router.get('/rewards', handleSeoHtml);
  router.get('/privacy-policy', handleSeoHtml);
  router.get('/terms', handleSeoHtml);
  router.get('/shipping-refund-policy', handleSeoHtml);

  return router;
}

module.exports = createSeoRouter();
module.exports.createSeoRouter = createSeoRouter;
