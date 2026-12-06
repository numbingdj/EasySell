const configuredApiBaseUrl = String(process.env.REACT_APP_API_BASE_URL || '').trim();

export const ROOT_DOMAIN = (
  process.env.REACT_APP_ROOT_DOMAIN || 'store.mmproperty.in'
).trim().toLowerCase();

export const resolveApiBaseUrl = (
  configured = configuredApiBaseUrl,
  locationObj = typeof window !== 'undefined' ? window.location : null,
  rootDomain = ROOT_DOMAIN
) => {
  const normalizedConfigured = String(configured || '').trim().replace(/\/+$/, '');
  if (!normalizedConfigured) return '';

  if (locationObj && locationObj.protocol === 'https:') {
    const activeHost = String(locationObj.hostname || '').trim().toLowerCase();
    try {
      const configuredUrl = new URL(normalizedConfigured);
      const configuredHost = configuredUrl.hostname.toLowerCase();
      if (
        configuredHost === activeHost
        || configuredHost === rootDomain
        || configuredHost === `www.${rootDomain}`
      ) {
        // Use same-origin /api/* so Vercel Services routes requests on the active
        // storefront host (subdomains & custom domains) without extra DNS/CORS hops.
        return '';
      }
    } catch {
      return normalizedConfigured;
    }
  }

  return normalizedConfigured;
};

// Default to same-origin ('') so Vercel Services (/api/* -> backend) and `vercel dev`
// route API calls on the active host without hardcoded localhost ports.
export const API_BASE_URL = resolveApiBaseUrl();

export const CLOUDINARY_CLOUD_NAME =
  process.env.REACT_APP_CLOUDINARY_CLOUD_NAME || '';

export const CLOUDINARY_UPLOAD_PRESET =
  process.env.REACT_APP_CLOUDINARY_UPLOAD_PRESET || '';

export const getProxiedUrl = (originalUrl) => {
  if (!originalUrl) return '';
  return originalUrl;
};
