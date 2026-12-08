const MAX_SITEMAP_URLS = 50000;

function escapeXml(value = '') {
  return String(value || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;');
}

function normalizeHost(rawHost = '', rootDomain = 'store.mmproperty.in') {
  const host = String(rawHost || '')
    .split(',')[0]
    .trim()
    .toLowerCase()
    .split(':')[0];
  return host || String(rootDomain || 'store.mmproperty.in').trim().toLowerCase();
}

function resolveHostTarget(rawHost, rootDomain = 'store.mmproperty.in') {
  const normalizedRoot = String(rootDomain || 'store.mmproperty.in').trim().toLowerCase();
  const host = normalizeHost(rawHost, normalizedRoot);

  if (
    !host ||
    host === normalizedRoot ||
    host === `www.${normalizedRoot}` ||
    host === 'localhost' ||
    host === '127.0.0.1' ||
    host.endsWith('.vercel.app')
  ) {
    return { type: 'main', host: normalizedRoot };
  }

  if (host.endsWith(`.${normalizedRoot}`)) {
    const prefix = host.slice(0, -(normalizedRoot.length + 1));
    if (prefix && prefix !== 'www') {
      return { type: 'subdomain', handle: prefix, host };
    }
    return { type: 'main', host: normalizedRoot };
  }

  return { type: 'customDomain', domain: host, host };
}

function toIsoDate(value) {
  if (!value) return null;
  try {
    if (typeof value.toDate === 'function') {
      return value.toDate().toISOString().split('T')[0];
    }
    if (typeof value.toMillis === 'function') {
      return new Date(value.toMillis()).toISOString().split('T')[0];
    }
    const parsed = new Date(value);
    if (!Number.isNaN(parsed.getTime())) {
      return parsed.toISOString().split('T')[0];
    }
  } catch {
    return null;
  }
  return null;
}

function isHttpUrl(value) {
  return /^https?:\/\/[^\s]+$/i.test(String(value || '').trim());
}

function buildSitemapXml(entries = []) {
  const seen = new Set();
  const urlBlocks = [];

  for (const entry of entries) {
    if (!entry || !entry.loc) continue;
    if (seen.has(entry.loc)) continue;
    seen.add(entry.loc);
    if (urlBlocks.length >= MAX_SITEMAP_URLS) break;

    const lines = ['  <url>', `    <loc>${escapeXml(entry.loc)}</loc>`];
    if (entry.lastmod) lines.push(`    <lastmod>${escapeXml(entry.lastmod)}</lastmod>`);
    if (entry.changefreq) lines.push(`    <changefreq>${escapeXml(entry.changefreq)}</changefreq>`);
    if (entry.priority !== undefined && entry.priority !== null) {
      lines.push(`    <priority>${escapeXml(String(entry.priority))}</priority>`);
    }
    if (isHttpUrl(entry.imageUrl)) {
      lines.push('    <image:image>');
      lines.push(`      <image:loc>${escapeXml(entry.imageUrl.trim())}</image:loc>`);
      if (entry.imageTitle) {
        lines.push(`      <image:title>${escapeXml(entry.imageTitle)}</image:title>`);
      }
      lines.push('    </image:image>');
    }
    lines.push('  </url>');
    urlBlocks.push(lines.join('\n'));
  }

  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:image="http://www.google.com/schemas/sitemap-image/1.1">',
    ...urlBlocks,
    '</urlset>',
  ].join('\n');
}

function buildSitemapIndexXml(sitemaps = []) {
  const seen = new Set();
  const blocks = [];

  for (const item of sitemaps) {
    if (!item || !item.loc) continue;
    if (seen.has(item.loc)) continue;
    seen.add(item.loc);
    if (blocks.length >= MAX_SITEMAP_URLS) break;

    const lines = ['  <sitemap>', `    <loc>${escapeXml(item.loc)}</loc>`];
    if (item.lastmod) lines.push(`    <lastmod>${escapeXml(item.lastmod)}</lastmod>`);
    lines.push('  </sitemap>');
    blocks.push(lines.join('\n'));
  }

  return [
    '<?xml version="1.0" encoding="UTF-8"?>',
    '<sitemapindex xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">',
    ...blocks,
    '</sitemapindex>',
  ].join('\n');
}

function buildRobotsTxt(host) {
  const resolvedHost = normalizeHost(host);
  return [
    '# https://www.robotstxt.org/robotstxt.html',
    'User-agent: *',
    'Allow: /',
    'Disallow: /cart',
    'Disallow: /checkout',
    'Disallow: /orders',
    'Disallow: /order-details/',
    'Disallow: /order-payment/',
    'Disallow: /profile',
    'Disallow: /request-product',
    'Disallow: /login',
    'Disallow: /signup',
    'Disallow: /api/',
    '',
    `Sitemap: https://${resolvedHost}/sitemap.xml`,
    '',
  ].join('\n');
}

module.exports = {
  buildRobotsTxt,
  buildSitemapIndexXml,
  buildSitemapXml,
  escapeXml,
  normalizeHost,
  resolveHostTarget,
  toIsoDate,
};
