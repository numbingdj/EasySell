export const API_BASE_URL =
  process.env.REACT_APP_API_BASE_URL || 'http://localhost:3001';

export const ROOT_DOMAIN = (
  process.env.REACT_APP_ROOT_DOMAIN || 'store.bydj.dev'
).trim().toLowerCase();

export const CLOUDINARY_CLOUD_NAME =
  process.env.REACT_APP_CLOUDINARY_CLOUD_NAME || '';

export const CLOUDINARY_UPLOAD_PRESET =
  process.env.REACT_APP_CLOUDINARY_UPLOAD_PRESET || '';

export const getProxiedUrl = (originalUrl) => {
  if (!originalUrl) return '';
  return originalUrl;
};
