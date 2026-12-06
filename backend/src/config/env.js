function parsePositiveInt(value, fallback) {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? Math.floor(n) : fallback;
}

function parseCorsOrigins(raw) {
  return String(raw || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
}

const config = {
  nodeEnv: String(process.env.NODE_ENV || 'development').trim(),
  isProduction: String(process.env.NODE_ENV || '').trim() === 'production',
  port: parsePositiveInt(process.env.PORT, 3001),
  rootStorefrontDomain: String(process.env.ROOT_STOREFRONT_DOMAIN || 'store.mmproperty.in').trim().toLowerCase(),
  corsOrigins: parseCorsOrigins(
    process.env.CORS_ORIGINS || 'http://localhost:3000,http://localhost:5173,https://store.mmproperty.in'
  ),
  cloudinary: {
    cloudName: String(process.env.CLOUDINARY_CLOUD_NAME || '').trim(),
    apiKey: String(process.env.CLOUDINARY_API_KEY || '').trim(),
    apiSecret: String(process.env.CLOUDINARY_API_SECRET || '').trim(),
    allowedProofHostPrefix: String(
      process.env.ALLOWED_PROOF_HOST_PREFIX || 'https://res.cloudinary.com/'
    ).trim(),
  },
  rateLimit: {
    windowMs: parsePositiveInt(process.env.RATE_LIMIT_WINDOW_MS, 60_000),
    maxRequests: parsePositiveInt(process.env.RATE_LIMIT_MAX_REQUESTS, 60),
  },
  expiryWorker: {
    enabled: String(process.env.ENABLE_EXPIRY_WORKER || 'true').toLowerCase() !== 'false',
    intervalMs: parsePositiveInt(process.env.EXPIRY_SWEEP_INTERVAL_MS, 300_000),
  },
};

module.exports = config;
