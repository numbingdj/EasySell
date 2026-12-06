export const DEFAULT_SITE_NAME = 'EasySell';
export const DEFAULT_DESCRIPTION =
  'Publish a public retail storefront or buyer-verified private wholesale catalog with bulk pricing tiers, MOQ rules, and direct UPI ordering.';
export const DEFAULT_OG_IMAGE_PATH = '/og-image.png';

export const normalizeWhitespace = (value = '') =>
  String(value || '').replace(/\s+/g, ' ').trim();

export const truncateDescription = (value, maxLength = 158) => {
  const clean = normalizeWhitespace(value);
  if (!clean) return DEFAULT_DESCRIPTION;
  if (clean.length <= maxLength) return clean;
  const sliced = clean.slice(0, maxLength - 1);
  const lastSpace = sliced.lastIndexOf(' ');
  const cutoff = lastSpace > Math.floor(maxLength * 0.6) ? lastSpace : sliced.length;
  return `${sliced.slice(0, cutoff).trim()}…`;
};

export const buildCanonicalUrl = (pathname = '/', origin = '') => {
  const resolvedOrigin =
    origin || (typeof window !== 'undefined' ? window.location.origin : '');
  const rawPath = String(pathname || '/').split('?')[0].split('#')[0] || '/';
  const normalizedPath = rawPath === '/' ? '/' : rawPath.replace(/\/+$/, '');
  return resolvedOrigin ? `${resolvedOrigin}${normalizedPath}` : normalizedPath;
};

export const resolveAbsoluteUrl = (urlOrPath = '', origin = '') => {
  const value = String(urlOrPath || '').trim();
  if (!value) return '';
  if (/^https?:\/\//i.test(value)) return value;
  const resolvedOrigin =
    origin || (typeof window !== 'undefined' ? window.location.origin : '');
  if (!resolvedOrigin) return value;
  const path = value.startsWith('/') ? value : `/${value}`;
  return `${resolvedOrigin}${path}`;
};

export const buildPageTitle = (pageTitle, siteName = DEFAULT_SITE_NAME) => {
  const cleanTitle = normalizeWhitespace(pageTitle);
  const cleanSite = normalizeWhitespace(siteName) || DEFAULT_SITE_NAME;
  if (!cleanTitle || cleanTitle.toLowerCase() === cleanSite.toLowerCase()) {
    return cleanSite;
  }
  if (cleanTitle.toLowerCase().includes(cleanSite.toLowerCase())) {
    return cleanTitle;
  }
  return `${cleanTitle} | ${cleanSite}`;
};

export const buildBreadcrumbList = (items = [], origin = '') => {
  const valid = items.filter((item) => item && item.name && item.path);
  if (valid.length === 0) return null;
  return {
    '@type': 'BreadcrumbList',
    itemListElement: valid.map((item, idx) => ({
      '@type': 'ListItem',
      position: idx + 1,
      name: normalizeWhitespace(item.name),
      item: buildCanonicalUrl(item.path, origin),
    })),
  };
};

export const buildPlatformJsonLd = ({ origin = '', stores = [] } = {}) => {
  const canonicalOrigin = buildCanonicalUrl('/', origin);
  const logoUrl = resolveAbsoluteUrl('/logo512.png', origin);

  const graph = [
    {
      '@type': 'Organization',
      name: DEFAULT_SITE_NAME,
      url: canonicalOrigin,
      logo: logoUrl,
      description: DEFAULT_DESCRIPTION,
    },
    {
      '@type': 'WebSite',
      name: DEFAULT_SITE_NAME,
      url: canonicalOrigin,
      inLanguage: 'en-IN',
    },
    {
      '@type': 'SoftwareApplication',
      name: 'EasySell',
      applicationCategory: 'BusinessApplication',
      operatingSystem: 'Android, Web',
      description:
        'Multi-tenant digital catalog and B2B/retail ordering storefront platform managed from Android and web.',
      url: canonicalOrigin,
    },
  ];

  if (Array.isArray(stores) && stores.length > 0) {
    graph.push({
      '@type': 'ItemList',
      name: 'Active EasySell Storefronts',
      numberOfItems: stores.length,
      itemListElement: stores.slice(0, 20).map((store, idx) => ({
        '@type': 'ListItem',
        position: idx + 1,
        name: store.businessName || store.storeName || store.storeHandle,
      })),
    });
  }

  return {
    '@context': 'https://schema.org',
    '@graph': graph,
  };
};

export const buildStorefrontJsonLd = ({
  origin = '',
  storeName,
  storeDescription,
  storeLogo,
  catalogues = [],
  contact = {},
} = {}) => {
  const storeUrl = buildCanonicalUrl('/', origin);
  const resolvedName = normalizeWhitespace(storeName) || DEFAULT_SITE_NAME;
  const resolvedDesc = truncateDescription(
    storeDescription || `${resolvedName} — browse product collections and order online.`
  );
  const resolvedImage = resolveAbsoluteUrl(storeLogo || DEFAULT_OG_IMAGE_PATH, origin);

  const storeNode = {
    '@type': 'Store',
    name: resolvedName,
    url: storeUrl,
    description: resolvedDesc,
    image: resolvedImage,
  };

  if (storeLogo) storeNode.logo = resolveAbsoluteUrl(storeLogo, origin);
  if (contact.email) storeNode.email = contact.email;
  if (contact.phone) storeNode.telephone = contact.phone;
  if (contact.address) {
    storeNode.address = {
      '@type': 'PostalAddress',
      streetAddress: contact.address,
    };
  }

  const graph = [
    storeNode,
    {
      '@type': 'WebSite',
      name: resolvedName,
      url: storeUrl,
      inLanguage: 'en-IN',
    },
    {
      '@type': 'CollectionPage',
      name: `${resolvedName} Collections`,
      url: storeUrl,
      description: resolvedDesc,
    },
  ];

  if (Array.isArray(catalogues) && catalogues.length > 0) {
    graph.push({
      '@type': 'ItemList',
      name: `${resolvedName} Collections`,
      numberOfItems: catalogues.length,
      itemListElement: catalogues.slice(0, 24).map((cat, idx) => ({
        '@type': 'ListItem',
        position: idx + 1,
        name: cat.name || 'Collection',
        url: buildCanonicalUrl(`/catalogue/${cat.id}`, origin),
        ...(cat.imageUrl ? { image: resolveAbsoluteUrl(cat.imageUrl, origin) } : {}),
      })),
    });
  }

  const breadcrumbs = buildBreadcrumbList([{ name: resolvedName, path: '/' }], origin);
  if (breadcrumbs) graph.push(breadcrumbs);

  return {
    '@context': 'https://schema.org',
    '@graph': graph,
  };
};

export const buildCatalogueJsonLd = ({
  origin = '',
  storeName = DEFAULT_SITE_NAME,
  catalogue,
  products = [],
} = {}) => {
  if (!catalogue) return null;
  const pageUrl = buildCanonicalUrl(`/catalogue/${catalogue.id}`, origin);
  const resolvedStore = normalizeWhitespace(storeName) || DEFAULT_SITE_NAME;
  const resolvedDesc = truncateDescription(
    catalogue.description || `Browse ${catalogue.name} products from ${resolvedStore}.`
  );

  const graph = [
    {
      '@type': 'CollectionPage',
      name: catalogue.name,
      description: resolvedDesc,
      url: pageUrl,
      ...(catalogue.imageUrl ? { image: resolveAbsoluteUrl(catalogue.imageUrl, origin) } : {}),
      isPartOf: {
        '@type': 'WebSite',
        name: resolvedStore,
        url: buildCanonicalUrl('/', origin),
      },
    },
  ];

  if (Array.isArray(products) && products.length > 0) {
    graph.push({
      '@type': 'ItemList',
      name: catalogue.name,
      numberOfItems: products.length,
      itemListElement: products.slice(0, 24).map((prod, idx) => {
        const catId = prod.catalogueId || catalogue.id;
        const prodImg =
          prod.media?.find((m) => m.type === 'image')?.url
          || prod.media?.[0]?.url
          || prod.imageUrl
          || prod.images?.[0];
        return {
          '@type': 'ListItem',
          position: idx + 1,
          name: prod.title || 'Product',
          url: buildCanonicalUrl(`/product/${catId}/${prod.id}`, origin),
          ...(prodImg ? { image: resolveAbsoluteUrl(prodImg, origin) } : {}),
        };
      }),
    });
  }

  const breadcrumbs = buildBreadcrumbList(
    [
      { name: resolvedStore, path: '/' },
      { name: catalogue.name, path: `/catalogue/${catalogue.id}` },
    ],
    origin
  );
  if (breadcrumbs) graph.push(breadcrumbs);

  return {
    '@context': 'https://schema.org',
    '@graph': graph,
  };
};

export const buildProductJsonLd = ({
  origin = '',
  storeName = DEFAULT_SITE_NAME,
  product,
  catalogueId,
  isPublicStore = false,
  finalPriceWithTax = 0,
  inStock = true,
  isBackorder = false,
  imageUrls = [],
} = {}) => {
  if (!product) return null;
  const resolvedCatId = catalogueId || product.catalogueId;
  const productPath = resolvedCatId
    ? `/product/${resolvedCatId}/${product.id}`
    : `/product/${product.id}`;
  const productUrl = buildCanonicalUrl(productPath, origin);
  const resolvedStore = normalizeWhitespace(storeName) || DEFAULT_SITE_NAME;

  const productNode = {
    '@type': 'Product',
    name: product.title,
    description: truncateDescription(
      product.description || `${product.title} available from ${resolvedStore}.`,
      300
    ),
    url: productUrl,
    brand: {
      '@type': 'Brand',
      name: resolvedStore,
    },
  };

  if (product.sku) productNode.sku = String(product.sku);
  if (product.category) productNode.category = String(product.category);
  if (Array.isArray(imageUrls) && imageUrls.length > 0) {
    productNode.image = imageUrls.map((u) => resolveAbsoluteUrl(u, origin)).filter(Boolean);
  }

  // Only emit public pricing in structured data for public storefronts.
  // Private B2B catalogs gate pricing behind buyer approval and must not leak price into HTML.
  if (isPublicStore && Number(finalPriceWithTax) > 0) {
    let availability = 'https://schema.org/OutOfStock';
    if (inStock) availability = 'https://schema.org/InStock';
    else if (isBackorder) availability = 'https://schema.org/PreOrder';

    productNode.offers = {
      '@type': 'Offer',
      url: productUrl,
      priceCurrency: 'INR',
      price: Number(finalPriceWithTax).toFixed(2),
      availability,
      seller: {
        '@type': 'Organization',
        name: resolvedStore,
      },
    };
  }

  const crumbItems = [{ name: resolvedStore, path: '/' }];
  if (resolvedCatId) {
    crumbItems.push({
      name: product.category || 'Collection',
      path: `/catalogue/${resolvedCatId}`,
    });
  }
  crumbItems.push({ name: product.title, path: productPath });

  const graph = [productNode];
  const breadcrumbs = buildBreadcrumbList(crumbItems, origin);
  if (breadcrumbs) graph.push(breadcrumbs);

  return {
    '@context': 'https://schema.org',
    '@graph': graph,
  };
};
