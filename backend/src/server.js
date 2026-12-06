const config = require('./config/env');
const { createApp } = require('./app');
const { startOrderExpiryJob, stopOrderExpiryJob } = require('./services/orderExpiryService');

const app = createApp();

if (!process.env.VERCEL) {
  if (config.expiryWorker.enabled) {
    startOrderExpiryJob();
  }

  const server = app.listen(config.port, () => {
    console.log(`Server started. Listening on port ${config.port} (${config.nodeEnv})`);
  });

  const shutdown = async (signal) => {
    console.log(`Received ${signal}. Shutting down gracefully...`);
    try {
      await stopOrderExpiryJob();
    } catch (err) {
      console.error('Error stopping expiry job:', err.message || err);
    }
    server.close(() => {
      process.exit(0);
    });
  };

  process.on('SIGTERM', () => shutdown('SIGTERM'));
  process.on('SIGINT', () => shutdown('SIGINT'));
}

module.exports = app;
