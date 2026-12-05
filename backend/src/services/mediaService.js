const crypto = require('crypto');
const config = require('../config/env');
const { buildError } = require('../constants/paymentErrors');

const ALLOWED_FOLDERS = new Set(['vyparsetu/proofs', 'vyparsetu/products', 'vyparsetu/profiles']);

function createSignedUploadParams({ uid, folder = 'vyparsetu/proofs' }) {
  const { cloudName, apiKey, apiSecret } = config.cloudinary;
  if (!cloudName || !apiKey || !apiSecret) {
    throw buildError('INTERNAL_ERROR', {
      message: 'Cloudinary signed upload credentials are not configured on server.',
    });
  }

  const normalizedFolder = String(folder || 'vyparsetu/proofs').trim();
  if (!ALLOWED_FOLDERS.has(normalizedFolder)) {
    throw buildError('INVALID_INPUT', { message: 'Unsupported upload folder.' });
  }

  const timestamp = Math.floor(Date.now() / 1000);
  const publicId = `${uid}_${timestamp}_${crypto.randomBytes(4).toString('hex')}`;

  // Cloudinary signature requires sorted params concatenated without secret, then appended apiSecret.
  const paramsToSign = `folder=${normalizedFolder}&public_id=${publicId}&timestamp=${timestamp}${apiSecret}`;
  const signature = crypto.createHash('sha1').update(paramsToSign).digest('hex');

  return {
    cloudName,
    apiKey,
    timestamp,
    folder: normalizedFolder,
    publicId,
    signature,
    uploadUrl: `https://api.cloudinary.com/v1_1/${cloudName}/image/upload`,
  };
}

module.exports = {
  createSignedUploadParams,
};
