let vercelMetric = null;

try {
  ({ metric: vercelMetric } = require('@vercel/functions'));
} catch (_ignored) {
  vercelMetric = null;
}

function emitMetric(name, value, tags = undefined) {
  if (typeof vercelMetric !== 'function') return;
  try {
    vercelMetric(name, Number(value), tags);
  } catch (_ignored) {
    // Non-blocking telemetry safeguard
  }
}

module.exports = {
  emitMetric,
};
