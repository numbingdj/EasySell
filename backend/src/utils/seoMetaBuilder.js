const { resolveHostTarget } = require('./seoDocumentBuilder');

const DEFAULT_SITE_NAME = 'EasySell';
const DEFAULT_DESCRIPTION =
  'Launch retail storefronts or buyer-verified B2B wholesale catalogs with bulk pricing tiers, MOQ rules, and direct UPI orders.';

const CRAWLER_UA_PATTERN =
  /(googlebot|bingbot|slurp|duckduckbot|baiduspider|yandexbot|applebot|pinterestbot|whatsapp|facebookexternalhit|facebot|twitterbot|linkedinbot|slackbot|discordbot|telegrambot|embedly|quora link preview)/i;

function isCrawlerUserAgent(userAgent = '') {
  return CRAWLER_UA_PATTERN.test(String(userAgent || ''));
}

function normalizeWhitespace(value = '') {
  return String(value || '').replace(/\s+/g, ' ').trim();
}

function truncateDescription(value, maxLength = 158) {
  const clean = normalizeWhitespace(value);
  if (!clean) return DEFAULT_DESCRIPTION;
  if (clean.length <= maxLength) return clean;
  const sliced = clean.slice(0, maxLength - 1);
  const lastSpace = sliced.lastIndexOf(' ');
  const cutoff = lastSpace > Math.floor(maxLength * 0.6) ? lastSpace : sliced.length;
  return `${sliced.slice(0, cutoff).trim()}…`;
}

function escapeHtml(value = '') {
  return String(value || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function serializeJsonLdSafe(data) {
  if (!data) return '{}';
  return JSON.stringify(data)
    .replace(/</g, '\\u003c')
    .replace(/>/g, '\\u003e')
    .replace(/&/g, '\\u0026');
}

function isStorePublic(storeConfig) {
  return String(storeConfig?.storeMode || '').trim().toLowerCase() === 'public';
}

function formatHandleLabel(value = 'Store') {
  return (
    String(value || 'Store')
      .replace(/\..*$/, '')
      .split(/[-_\s]+/)
      .filter(Boolean)
      .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
      .join(' ') || 'Store'
  );
}

function resolveAbsoluteUrl(urlOrPath = '', origin = '') {
  const value = String(urlOrPath || '').trim();
  if (!value) return '';
  if (/^https?:\/\//i.test(value)) return value;
  const cleanOrigin = String(origin || '').replace(/\/+$/, '');
  if (!cleanOrigin) return value;
  const normalizedPath = value.startsWith('/') ? value : `/${value}`;
  return `${cleanOrigin}${normalizedPath}`;
}

function pickProductImage(product = {}) {
  const mediaImg = Array.isArray(product.media)
    ? product.media.find((item) => item && item.type === 'image' && item.url)?.url || product.media[0]?.url
    : null;
  return mediaImg || product.imageUrl || (Array.isArray(product.images) ? product.images[0] : null) || null;
}

function pickPublicProductPrice(product = {}) {
  const basePrice = Number(product.price) > 0 ? Number(product.price) : 0;
  const discountedPrice =
    Number(product.discountedPrice) > 0 && (basePrice === 0 || Number(product.discountedPrice) < basePrice)
      ? Number(product.discountedPrice)
      : null;
  const variantPrice =
    Number(product.variants?.[0]?.price) > 0 ? Number(product.variants[0].price) : null;
  return variantPrice || discountedPrice || basePrice || 0;
}

function buildPageTitle(pageTitle, siteName = DEFAULT_SITE_NAME) {
  const cleanTitle = normalizeWhitespace(pageTitle);
  const cleanSite = normalizeWhitespace(siteName) || DEFAULT_SITE_NAME;
  if (!cleanTitle || cleanTitle.toLowerCase() === cleanSite.toLowerCase()) {
    return cleanSite;
  }
  if (cleanTitle.toLowerCase().includes(cleanSite.toLowerCase())) {
    return cleanTitle;
  }
  return `${cleanTitle} | ${cleanSite}`;
}

function normalizePathname(rawPath = '/') {
  const clean = String(rawPath || '/').split('?')[0].split('#')[0] || '/';
  if (clean === '/') return '/';
  return clean.replace(/\/+$/, '') || '/';
}

function parseSeoRoute(rawPath = '/') {
  const pathname = normalizePathname(rawPath);
  if (pathname === '/') return { type: 'home', pathname };

  const catalogueMatch = pathname.match(/^\/catalogue\/([^/]+)$/);
  if (catalogueMatch) {
    return { type: 'catalogue', pathname, catalogueId: decodeURIComponent(catalogueMatch[1]) };
  }

  const nestedProductMatch = pathname.match(/^\/product\/([^/]+)\/([^/]+)$/);
  if (nestedProductMatch) {
    return {
      type: 'product',
      pathname,
      catalogueId: decodeURIComponent(nestedProductMatch[1]),
      productId: decodeURIComponent(nestedProductMatch[2]),
    };
  }

  const directProductMatch = pathname.match(/^\/product\/([^/]+)$/);
  if (directProductMatch) {
    return {
      type: 'product',
      pathname,
      catalogueId: null,
      productId: decodeURIComponent(directProductMatch[1]),
    };
  }

  const staticRoutes = {
    '/about-us': 'about',
    '/contact': 'contact',
    '/rewards': 'rewards',
    '/privacy-policy': 'privacy',
    '/terms': 'terms',
    '/shipping-refund-policy': 'shipping',
  };

  if (staticRoutes[pathname]) {
    return { type: staticRoutes[pathname], pathname };
  }

  return { type: 'unknown', pathname };
}

async function findStoreForTarget(db, target) {
  if (!db || !target || target.type === 'main') return null;
  const storesRef = db.collection('stores');
  let snap = null;

  if (target.type === 'customDomain' && target.domain) {
    snap = await storesRef.where('customDomain', '==', target.domain).limit(1).get();
  } else if (target.type === 'subdomain' && target.handle) {
    snap = await storesRef.where('storeHandle', '==', target.handle).limit(1).get();
  }

  if (!snap || snap.empty) return null;
  const docSnap = snap.docs[0];
  const data = docSnap.data() || {};
  return {
    id: docSnap.id,
    ownerUid: data.ownerUid || docSnap.id,
    ...data,
  };
}

async function getDocById(db, collectionName, docId) {
  if (!db || !docId) return null;
  const ref = db.collection(collectionName).doc(docId);
  if (typeof ref.get !== 'function') return null;
  const snap = await ref.get();
  if (!snap || !snap.exists) return null;
  return { id: snap.id, ...(snap.data() || {}) };
}

async function resolveSeoMetadata({
  db = null,
  host = 'store.mmproperty.in',
  rootDomain = 'store.mmproperty.in',
  rawPath = '/',
} = {}) {
  const target = resolveHostTarget(host, rootDomain);
  const origin = `https://${target.host}`;
  const parsed = parseSeoRoute(rawPath);
  const canonicalUrl = `${origin}${parsed.pathname}`;

  if (target.type === 'main') {
    const mainMetaMap = {
      home: {
        title: 'EasySell — B2B Wholesale Catalogs & Storefronts',
        description: DEFAULT_DESCRIPTION,
        jsonLd: {
          '@context': 'https://schema.org',
          '@graph': [
            {
              '@type': 'Organization',
              name: DEFAULT_SITE_NAME,
              url: `${origin}/`,
              logo: `${origin}/logo512.png`,
              description: DEFAULT_DESCRIPTION,
            },
            {
              '@type': 'WebSite',
              name: DEFAULT_SITE_NAME,
              url: `${origin}/`,
              inLanguage: 'en-IN',
            },
          ],
        },
      },
      about: {
        title: buildPageTitle('About Us', DEFAULT_SITE_NAME),
        description:
          'Learn how EasySell helps Indian wholesalers, manufacturers, and retailers launch digital product catalogs.',
      },
      contact: {
        title: buildPageTitle('Contact Us', DEFAULT_SITE_NAME),
        description: 'Contact EasySell support, merchant onboarding, and grievance redressal.',
      },
      privacy: {
        title: buildPageTitle('Privacy Policy', DEFAULT_SITE_NAME),
        description: 'How EasySell collects, stores, and protects business and buyer information.',
      },
      terms: {
        title: buildPageTitle('Terms of Service', DEFAULT_SITE_NAME),
        description: 'Platform terms governing storefronts, B2B catalogs, orders, and payments.',
      },
      shipping: {
        title: buildPageTitle('Shipping & Refund Policy', DEFAULT_SITE_NAME),
        description: 'Order dispatch, fulfillment, cancellations, and refund guidelines on EasySell.',
      },
    };

    const chosen = mainMetaMap[parsed.type] || {
      title: buildPageTitle('Page Not Found', DEFAULT_SITE_NAME),
      description: DEFAULT_DESCRIPTION,
      noindex: parsed.type === 'unknown',
    };

    return {
      title: chosen.title,
      siteName: DEFAULT_SITE_NAME,
      description: truncateDescription(chosen.description),
      canonicalUrl,
      ogType: 'website',
      ogImage: `${origin}/og-image.png`,
      noindex: Boolean(chosen.noindex),
      jsonLd: chosen.jsonLd || {
        '@context': 'https://schema.org',
        '@type': 'WebPage',
        name: chosen.title,
        url: canonicalUrl,
        description: truncateDescription(chosen.description),
      },
    };
  }

  let store = null;
  try {
    store = await findStoreForTarget(db, target);
  } catch {
    store = null;
  }

  const fallbackHandle = target.handle || target.domain || 'Store';
  const storeName =
    normalizeWhitespace(store?.businessName || store?.storeName) || formatHandleLabel(fallbackHandle);
  const storeDesc = normalizeWhitespace(
    store?.storeDescription || store?.businessDescription || store?.description
  );
  const storeLogo = store?.logoUrl || store?.profileImageUrl || null;
  const publicStore = isStorePublic(store);

  if (parsed.type === 'catalogue') {
    const catalogue = await getDocById(db, 'catalogues', parsed.catalogueId);
    const belongsToStore = catalogue && (!store?.ownerUid || catalogue.userId === store.ownerUid);
    if (!belongsToStore) {
      return {
        title: buildPageTitle('Collection Not Found', storeName),
        siteName: storeName,
        description: truncateDescription(`Collection not found on ${storeName}.`),
        canonicalUrl,
        ogType: 'website',
        ogImage: resolveAbsoluteUrl(storeLogo || '/og-image.png', origin),
        noindex: true,
        jsonLd: {
          '@context': 'https://schema.org',
          '@type': 'WebPage',
          name: 'Collection Not Found',
          url: canonicalUrl,
        },
      };
    }

    const colDesc = truncateDescription(
      catalogue.description || `Browse products in ${catalogue.name} from ${storeName}.`
    );
    return {
      title: buildPageTitle(catalogue.name, storeName),
      siteName: storeName,
      description: colDesc,
      canonicalUrl,
      ogType: 'website',
      ogImage: resolveAbsoluteUrl(catalogue.imageUrl || storeLogo || '/og-image.png', origin),
      noindex: false,
      jsonLd: {
        '@context': 'https://schema.org',
        '@graph': [
          {
            '@type': 'CollectionPage',
            name: catalogue.name,
            description: colDesc,
            url: canonicalUrl,
          },
          {
            '@type': 'BreadcrumbList',
            itemListElement: [
              { '@type': 'ListItem', position: 1, name: storeName, item: `${origin}/` },
              { '@type': 'ListItem', position: 2, name: catalogue.name, item: canonicalUrl },
            ],
          },
        ],
      },
    };
  }

  if (parsed.type === 'product') {
    const product = await getDocById(db, 'products', parsed.productId);
    const belongsToStore =
      product &&
      product.isVisibleInCatalogue !== false &&
      (!store?.ownerUid || product.userId === store.ownerUid);

    if (!belongsToStore) {
      return {
        title: buildPageTitle('Product Not Found', storeName),
        siteName: storeName,
        description: truncateDescription(`This product is unavailable on ${storeName}.`),
        canonicalUrl,
        ogType: 'website',
        ogImage: resolveAbsoluteUrl(storeLogo || '/og-image.png', origin),
        noindex: true,
        jsonLd: {
          '@context': 'https://schema.org',
          '@type': 'WebPage',
          name: 'Product Not Found',
          url: canonicalUrl,
        },
      };
    }

    const productTitle = normalizeWhitespace(product.title) || 'Product';
    const productImage = resolveAbsoluteUrl(pickProductImage(product) || storeLogo || '/og-image.png', origin);
    const productDesc = truncateDescription(
      product.description ||
        (publicStore
          ? `Order ${productTitle} from ${storeName}.`
          : `View specifications for ${productTitle} from ${storeName}. Sign in for wholesale buyer pricing.`)
    );

    const productNode = {
      '@type': 'Product',
      name: productTitle,
      description: productDesc,
      image: [productImage],
      url: canonicalUrl,
      brand: { '@type': 'Brand', name: storeName },
    };

    if (product.sku) productNode.sku = product.sku;
    if (publicStore) {
      const price = pickPublicProductPrice(product);
      if (price > 0) {
        productNode.offers = {
          '@type': 'Offer',
          url: canonicalUrl,
          priceCurrency: 'INR',
          price: Number(price),
          availability:
            product.availableQuantity === 0 && product.allowBackorders !== true
              ? 'https://schema.org/OutOfStock'
              : 'https://schema.org/InStock',
        };
      }
    }

    return {
      title: buildPageTitle(productTitle, storeName),
      siteName: storeName,
      description: productDesc,
      canonicalUrl,
      ogType: 'product',
      ogImage: productImage,
      noindex: false,
      jsonLd: {
        '@context': 'https://schema.org',
        '@graph': [
          productNode,
          {
            '@type': 'BreadcrumbList',
            itemListElement: [
              { '@type': 'ListItem', position: 1, name: storeName, item: `${origin}/` },
              { '@type': 'ListItem', position: 2, name: productTitle, item: canonicalUrl },
            ],
          },
        ],
      },
    };
  }

  const tenantRouteLabels = {
    about: {
      title: buildPageTitle('About Us', storeName),
      description: storeDesc || `Learn about ${storeName}, product sourcing, and buyer service.`,
    },
    contact: {
      title: buildPageTitle('Contact Us', storeName),
      description: `Reach ${storeName} directly by phone, WhatsApp, or email for product and order support.`,
    },
    rewards: {
      title: buildPageTitle('Buyer Rewards', storeName),
      description: `Earn and redeem loyalty rewards on purchases from ${storeName}.`,
      noindex: !store?.rewardsEnabled,
    },
    privacy: {
      title: buildPageTitle('Privacy Policy', storeName),
      description: `How ${storeName} collects, uses, and safeguards buyer account and order data.`,
    },
    terms: {
      title: buildPageTitle('Terms of Service', storeName),
      description: `Order, payment, and buyer account terms for purchasing from ${storeName}.`,
    },
    shipping: {
      title: buildPageTitle('Shipping & Refund Policy', storeName),
      description: `Shipping dispatch timelines, cancellations, and refund rules for ${storeName}.`,
    },
  };

  if (parsed.type !== 'home' && tenantRouteLabels[parsed.type]) {
    const info = tenantRouteLabels[parsed.type];
    return {
      title: info.title,
      siteName: storeName,
      description: truncateDescription(info.description),
      canonicalUrl,
      ogType: 'website',
      ogImage: resolveAbsoluteUrl(storeLogo || '/og-image.png', origin),
      noindex: Boolean(info.noindex),
      jsonLd: {
        '@context': 'https://schema.org',
        '@type': 'WebPage',
        name: info.title,
        url: canonicalUrl,
        description: truncateDescription(info.description),
      },
    };
  }

  const defaultStoreDesc =
    storeDesc ||
    (publicStore
      ? `Shop product collections online from ${storeName}.`
      : `Browse ${storeName} catalog collections. Sign in with an approved buyer account for wholesale pricing and ordering.`);

  return {
    title: storeName,
    siteName: storeName,
    description: truncateDescription(defaultStoreDesc),
    canonicalUrl,
    ogType: 'website',
    ogImage: resolveAbsoluteUrl(storeLogo || '/og-image.png', origin),
    noindex: parsed.type === 'unknown',
    jsonLd: {
      '@context': 'https://schema.org',
      '@graph': [
        {
          '@type': 'Store',
          name: storeName,
          url: `${origin}/`,
          description: truncateDescription(defaultStoreDesc),
          image: resolveAbsoluteUrl(storeLogo || '/og-image.png', origin),
        },
        {
          '@type': 'WebSite',
          name: storeName,
          url: `${origin}/`,
          inLanguage: 'en-IN',
        },
      ],
    },
  };
}

function replaceOrInsertHeadTag(html, pattern, replacementTag) {
  if (pattern.test(html)) {
    return html.replace(pattern, replacementTag);
  }
  return html.replace('</head>', `  ${replacementTag}\n</head>`);
}

function injectSeoIntoHtml(htmlTemplate, metadata) {
  const {
    title,
    siteName,
    description,
    canonicalUrl,
    ogType = 'website',
    ogImage,
    noindex = false,
    jsonLd = null,
  } = metadata;

  const robotsValue = noindex
    ? 'noindex, nofollow'
    : 'index, follow, max-image-preview:large, max-snippet:-1, max-video-preview:-1';

  const baseHtml =
    typeof htmlTemplate === 'string' && htmlTemplate.includes('</head>')
      ? htmlTemplate
      : [
          '<!DOCTYPE html>',
          '<html lang="en">',
          '<head>',
          '  <meta charset="utf-8" />',
          '  <meta name="viewport" content="width=device-width, initial-scale=1" />',
          '  <title></title>',
          '</head>',
          '<body>',
          '  <main id="root">',
          `    <h1>${escapeHtml(title)}</h1>`,
          `    <p>${escapeHtml(description)}</p>`,
          '  </main>',
          '</body>',
          '</html>',
        ].join('\n');

  let out = baseHtml;
  out = replaceOrInsertHeadTag(out, /<title>[\s\S]*?<\/title>/i, `<title>${escapeHtml(title)}</title>`);
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bname=["']description["'][^>]*>/i,
    `<meta name="description" content="${escapeHtml(description)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bname=["']robots["'][^>]*>/i,
    `<meta name="robots" content="${escapeHtml(robotsValue)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<link\b[^>]*\brel=["']canonical["'][^>]*>/i,
    `<link rel="canonical" href="${escapeHtml(canonicalUrl)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bproperty=["']og:type["'][^>]*>/i,
    `<meta property="og:type" content="${escapeHtml(ogType)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bproperty=["']og:site_name["'][^>]*>/i,
    `<meta property="og:site_name" content="${escapeHtml(siteName)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bproperty=["']og:title["'][^>]*>/i,
    `<meta property="og:title" content="${escapeHtml(title)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bproperty=["']og:description["'][^>]*>/i,
    `<meta property="og:description" content="${escapeHtml(description)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bproperty=["']og:url["'][^>]*>/i,
    `<meta property="og:url" content="${escapeHtml(canonicalUrl)}" />`
  );
  if (ogImage) {
    out = replaceOrInsertHeadTag(
      out,
      /<meta\b[^>]*\bproperty=["']og:image["'][^>]*>/i,
      `<meta property="og:image" content="${escapeHtml(ogImage)}" />`
    );
    out = replaceOrInsertHeadTag(
      out,
      /<meta\b[^>]*\bname=["']twitter:image["'][^>]*>/i,
      `<meta name="twitter:image" content="${escapeHtml(ogImage)}" />`
    );
  }
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bname=["']twitter:title["'][^>]*>/i,
    `<meta name="twitter:title" content="${escapeHtml(title)}" />`
  );
  out = replaceOrInsertHeadTag(
    out,
    /<meta\b[^>]*\bname=["']twitter:description["'][^>]*>/i,
    `<meta name="twitter:description" content="${escapeHtml(description)}" />`
  );

  if (jsonLd) {
    out = replaceOrInsertHeadTag(
      out,
      /<script\b[^>]*id=["']easysell-jsonld["'][^>]*>[\s\S]*?<\/script>/i,
      `<script type="application/ld+json" id="easysell-jsonld">${serializeJsonLdSafe(jsonLd)}</script>`
    );
  }

  return out;
}

module.exports = {
  injectSeoIntoHtml,
  isCrawlerUserAgent,
  parseSeoRoute,
  resolveSeoMetadata,
  serializeJsonLdSafe,
};
