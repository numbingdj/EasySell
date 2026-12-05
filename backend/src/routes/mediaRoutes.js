const express = require('express');
const auth = require('../middleware/auth');
const { createRateLimiter } = require('../middleware/rateLimiter');
const { success } = require('../constants/paymentErrors');
const { createSignedUploadParams } = require('../services/mediaService');

const router = express.Router();
const uploadSigLimiter = createRateLimiter({ keyPrefix: 'media-signature', maxRequests: 30 });

router.post('/upload-signature', auth, uploadSigLimiter, (req, res, next) => {
  try {
    const data = createSignedUploadParams({
      uid: req.auth.uid,
      folder: req.body?.folder,
    });
    res.json(success({ data }, 'Upload signature created'));
  } catch (error) {
    next(error);
  }
});

module.exports = router;
