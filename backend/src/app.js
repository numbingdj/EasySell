const express = require('express');
const cors = require('cors');
const config = require('./config/env');
const paymentBuyerRoutes = require('./routes/paymentBuyerRoutes');
const paymentAdminRoutes = require('./routes/paymentAdminRoutes');
const orderRoutes = require('./routes/orderRoutes');
const mediaRoutes = require('./routes/mediaRoutes');
const notificationRoutes = require('./routes/notificationRoutes');
const analyticsRoutes = require('./routes/analyticsRoutes');
const internalRoutes = require('./routes/internalRoutes');
const seoRoutes = require('./routes/seoRoutes');
const requestContext = require('./middleware/requestContext');
const errorHandler = require('./middleware/errorHandler');

function getVercelSystemOrigins() {
  return [
    process.env.VERCEL_URL,
    process.env.VERCEL_BRANCH_URL,
    process.env.VERCEL_PROJECT_PRODUCTION_URL,
  ]
    .map((host) => String(host || '').trim().toLowerCase())
    .filter(Boolean)
    .map((host) => `https://${host}`);
}

function isOriginAllowed(origin) {
  if (!origin) return true; // Mobile / curl / server-to-server requests without Origin header
  const normalizedOrigin = String(origin || '').trim().toLowerCase();
  if (
    config.corsOrigins.includes('*') ||
    config.corsOrigins.includes(origin) ||
    getVercelSystemOrigins().includes(normalizedOrigin)
  ) {
    return true;
  }

  try {
    const parsed = new URL(origin);
    const host = parsed.hostname.toLowerCase();
    if (
      host === config.rootStorefrontDomain ||
      host.endsWith(`.${config.rootStorefrontDomain}`)
    ) {
      return parsed.protocol === 'https:' || !config.isProduction;
    }
  } catch (e) {
    return false;
  }

  return false;
}

function createApp() {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', 1);
  app.use(requestContext);

  app.use(
    cors({
      origin(origin, callback) {
        if (isOriginAllowed(origin)) {
          return callback(null, true);
        }
        return callback(new Error('Not allowed by CORS'));
      },
      credentials: true,
    })
  );

  app.use(express.json({ limit: '1mb' }));

  app.get('/', (_req, res) => {
    res.send('Vyparsetu Backend is running!');
  });

  const handleHealth = (_req, res) => {
    res.json({ ok: true, env: config.nodeEnv });
  };
  app.get('/health', handleHealth);
  app.get('/api/health', handleHealth);

  app.use('/api/orders', orderRoutes);
  app.use('/api/media', mediaRoutes);
  app.use('/api/payment', paymentBuyerRoutes);
  app.use('/api/admin/payment', paymentAdminRoutes);
  app.use('/api/analytics', analyticsRoutes);
  app.use('/api/internal', internalRoutes);
  app.use('/api/seo', seoRoutes);
  app.use('/', seoRoutes);
  app.use('/api', notificationRoutes);

  app.use(errorHandler);
  return app;
}

module.exports = {
  createApp,
  isOriginAllowed,
};
