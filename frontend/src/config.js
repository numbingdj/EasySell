const configuredApiBaseUrl = String(process.env.REACT_APP_API_BASE_URL || '').trim();

// Default to same-origin ('') so Vercel Services (/api/* -> backend) and `vercel dev`
// route API calls on the active host without hardcoded localhost ports.
export const API_BASE_URL = configuredApiBaseUrl.replace(/\/+$/, '');

export const ROOT_DOMAIN = (
  process.env.REACT_APP_ROOT_DOMAIN || 'store.mmproperty.in'
).trim().toLowerCase();

export const CLOUDINARY_CLOUD_NAME =
  process.env.REACT_APP_CLOUDINARY_CLOUD_NAME || '';

export const CLOUDINARY_UPLOAD_PRESET =
  process.env.REACT_APP_CLOUDINARY_UPLOAD_PRESET || '';

export const getProxiedUrl = (originalUrl) => {
  if (!originalUrl) return '';
  return originalUrl;
};
