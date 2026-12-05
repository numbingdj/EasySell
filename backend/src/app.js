const express = require('express');
const cors = require('cors');
const config = require('./config/env');
const paymentBuyerRoutes = require('./routes/paymentBuyerRoutes');
const paymentAdminRoutes = require('./routes/paymentAdminRoutes');
const orderRoutes = require('./routes/orderRoutes');
const mediaRoutes = require('./routes/mediaRoutes');
const notificationRoutes = require('./routes/notificationRoutes');
const analyticsRoutes = require('./routes/analyticsRoutes');
const errorHandler = require('./middleware/errorHandler');

function isOriginAllowed(origin) {
  if (!origin) return true; // Mobile / curl / server-to-server requests without Origin header
  if (config.corsOrigins.includes('*') || config.corsOrigins.includes(origin)) {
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

  app.get('/health', (_req, res) => {
    res.json({ ok: true, env: config.nodeEnv });
  });

  app.use('/api/orders', orderRoutes);
  app.use('/api/media', mediaRoutes);
  app.use('/api/payment', paymentBuyerRoutes);
  app.use('/api/admin/payment', paymentAdminRoutes);
  app.use('/api/analytics', analyticsRoutes);
  app.use('/api', notificationRoutes);

  app.use(errorHandler);
  return app;
}

module.exports = {
  createApp,
  isOriginAllowed,
};
