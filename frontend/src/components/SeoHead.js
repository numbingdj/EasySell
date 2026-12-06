import { useEffect } from 'react';
import {
  DEFAULT_DESCRIPTION,
  DEFAULT_OG_IMAGE_PATH,
  DEFAULT_SITE_NAME,
  buildCanonicalUrl,
  buildPageTitle,
  resolveAbsoluteUrl,
  truncateDescription,
} from '../utils/seo';

const upsertMetaTag = (attrName, attrValue, content) => {
  if (typeof document === 'undefined') return;
  let el = document.head.querySelector(`meta[${attrName}="${attrValue}"]`);
  if (!content) {
    if (el) el.remove();
    return;
  }
  if (!el) {
    el = document.createElement('meta');
    el.setAttribute(attrName, attrValue);
    document.head.appendChild(el);
  }
  el.setAttribute('content', content);
};

const upsertCanonicalLink = (href) => {
  if (typeof document === 'undefined') return;
  let el = document.head.querySelector('link[rel="canonical"]');
  if (!href) {
    if (el) el.remove();
    return;
  }
  if (!el) {
    el = document.createElement('link');
    el.setAttribute('rel', 'canonical');
    document.head.appendChild(el);
  }
  el.setAttribute('href', href);
};

const upsertJsonLd = (data) => {
  if (typeof document === 'undefined') return;
  let el = document.getElementById('easysell-jsonld');
  if (!data) {
    if (el) el.remove();
    return;
  }
  if (!el) {
    el = document.createElement('script');
    el.type = 'application/ld+json';
    el.id = 'easysell-jsonld';
    document.head.appendChild(el);
  }
  el.textContent = JSON.stringify(data);
};

const SeoHead = ({
  title,
  siteName = DEFAULT_SITE_NAME,
  description = DEFAULT_DESCRIPTION,
  canonicalPath,
  ogType = 'website',
  ogImage,
  noindex = false,
  keywords,
  jsonLd = null,
}) => {
  const serializedJsonLd = jsonLd ? JSON.stringify(jsonLd) : '';

  useEffect(() => {
    const resolvedTitle = buildPageTitle(title, siteName);
    const resolvedDescription = truncateDescription(description);
    const currentPath =
      canonicalPath || (typeof window !== 'undefined' ? window.location.pathname : '/');
    const canonicalUrl = buildCanonicalUrl(currentPath);
    const resolvedImage = resolveAbsoluteUrl(ogImage || DEFAULT_OG_IMAGE_PATH);
    const robotsContent = noindex
      ? 'noindex, nofollow'
      : 'index, follow, max-image-preview:large, max-snippet:-1, max-video-preview:-1';

    document.title = resolvedTitle;

    upsertMetaTag('name', 'description', resolvedDescription);
    upsertMetaTag('name', 'robots', robotsContent);
    if (keywords) {
      upsertMetaTag('name', 'keywords', keywords);
    }

    upsertCanonicalLink(noindex ? '' : canonicalUrl);

    upsertMetaTag('property', 'og:type', ogType);
    upsertMetaTag('property', 'og:site_name', siteName || DEFAULT_SITE_NAME);
    upsertMetaTag('property', 'og:title', resolvedTitle);
    upsertMetaTag('property', 'og:description', resolvedDescription);
    upsertMetaTag('property', 'og:url', canonicalUrl);
    upsertMetaTag('property', 'og:image', resolvedImage);

    upsertMetaTag('name', 'twitter:card', 'summary_large_image');
    upsertMetaTag('name', 'twitter:title', resolvedTitle);
    upsertMetaTag('name', 'twitter:description', resolvedDescription);
    upsertMetaTag('name', 'twitter:image', resolvedImage);

    upsertJsonLd(noindex || !serializedJsonLd ? null : JSON.parse(serializedJsonLd));
  }, [title, siteName, description, canonicalPath, ogType, ogImage, noindex, keywords, serializedJsonLd]);

  return null;
};

export default SeoHead;
