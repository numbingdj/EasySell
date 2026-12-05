const admin = require('firebase-admin');
const fs = require('fs');
const path = require('path');

function initFirebaseAdmin() {
  if (admin.apps.length) {
    return admin;
  }

  if (process.env.FIREBASE_SERVICE_ACCOUNT) {
    const parsed = JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT);
    admin.initializeApp({ credential: admin.credential.cert(parsed) });
    return admin;
  }

  const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!credPath) {
    throw new Error(
      'Missing credentials. Set FIREBASE_SERVICE_ACCOUNT (JSON) or GOOGLE_APPLICATION_CREDENTIALS (path to key outside repo).'
    );
  }

  const resolved = path.resolve(credPath);
  if (!fs.existsSync(resolved)) {
    throw new Error(`Service account file not found at ${resolved}`);
  }

  admin.initializeApp({
    credential: admin.credential.cert(JSON.parse(fs.readFileSync(resolved, 'utf8'))),
  });
  return admin;
}

module.exports = {
  initFirebaseAdmin,
  getAdmin: () => initFirebaseAdmin(),
  getDb: () => initFirebaseAdmin().firestore(),
};
