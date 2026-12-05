const admin = require('firebase-admin');
const fs = require('fs');
const path = require('path');

let serviceAccount = null;
let serviceAccountErrors = [];

function parseJson(raw, sourceLabel) {
  try {
    return JSON.parse(raw);
  } catch (error) {
    serviceAccountErrors.push(`${sourceLabel}: ${error.message}`);
    return null;
  }
}

function getCandidatePaths() {
  const candidates = [];
  if (process.env.GOOGLE_APPLICATION_CREDENTIALS) {
    candidates.push(path.resolve(process.env.GOOGLE_APPLICATION_CREDENTIALS));
  }
  candidates.push(path.join(__dirname, '../../serviceAccountKey.json'));
  return candidates;
}

function getServiceAccount() {
  if (serviceAccount) return serviceAccount;
  serviceAccountErrors = [];

  if (process.env.FIREBASE_SERVICE_ACCOUNT) {
    serviceAccount = parseJson(process.env.FIREBASE_SERVICE_ACCOUNT, 'FIREBASE_SERVICE_ACCOUNT env var');
    if (serviceAccount) return serviceAccount;
  }

  for (const candidatePath of getCandidatePaths()) {
    if (!fs.existsSync(candidatePath)) continue;
    const raw = fs.readFileSync(candidatePath, 'utf8');
    serviceAccount = parseJson(raw, path.basename(candidatePath));
    if (serviceAccount) return serviceAccount;
  }

  serviceAccount = null;
  return serviceAccount;
}

function initFirebaseAdmin() {
  if (admin.apps.length) return admin;
  const creds = getServiceAccount();
  if (!creds) {
    const parseHint = serviceAccountErrors.length
      ? ` Parse errors: ${serviceAccountErrors.join(' | ')}`
      : '';
    throw new Error(
      `Firebase Admin credentials not configured. Set FIREBASE_SERVICE_ACCOUNT or GOOGLE_APPLICATION_CREDENTIALS.${parseHint}`
    );
  }
  admin.initializeApp({
    credential: admin.credential.cert(creds),
  });
  return admin;
}

function getAdmin() {
  return initFirebaseAdmin();
}

function getDb() {
  return getAdmin().firestore();
}

function getMessaging() {
  return getAdmin().messaging();
}

module.exports = {
  getAdmin,
  getDb,
  getMessaging,
};
