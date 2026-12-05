const admin = require('firebase-admin');

if (process.env.NODE_ENV === 'production' || process.env.ALLOW_SMOKE_TEST !== 'true') {
  console.error('Refusing to run smoke test. Set NODE_ENV=development and ALLOW_SMOKE_TEST=true.');
  process.exit(1);
}

function ensureFirebaseCredentialEnv() {
  if (process.env.FIREBASE_SERVICE_ACCOUNT) return;
  if (process.env.GOOGLE_APPLICATION_CREDENTIALS) return;
  throw new Error('Set FIREBASE_SERVICE_ACCOUNT or GOOGLE_APPLICATION_CREDENTIALS before running smoke test.');
}

async function idToken(uid, claims, apiKey) {
  const customToken = await admin.auth().createCustomToken(uid, claims);
  const resp = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=${apiKey}`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ token: customToken, returnSecureToken: true }),
    }
  );
  const data = await resp.json();
  if (!resp.ok) throw new Error(`Token exchange failed: ${JSON.stringify(data)}`);
  return data.idToken;
}

async function call(base, name, method, route, token, body, expected = [200]) {
  const resp = await fetch(`${base}${route}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  });

  const text = await resp.text();
  const json = text ? JSON.parse(text) : null;
  if (!expected.includes(resp.status)) {
    throw new Error(`${name} failed with status ${resp.status}: ${text}`);
  }
  console.log(`[PASS] ${name} -> ${resp.status}`);
  return json;
}

async function main() {
  ensureFirebaseCredentialEnv();
  const apiKey = process.env.FIREBASE_WEB_API_KEY;
  if (!apiKey) {
    throw new Error('Set FIREBASE_WEB_API_KEY to your staging/emulator Firebase Web API key.');
  }

  if (!admin.apps.length) {
    const creds = process.env.FIREBASE_SERVICE_ACCOUNT
      ? JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT)
      : require(process.env.GOOGLE_APPLICATION_CREDENTIALS);
    admin.initializeApp({ credential: admin.credential.cert(creds) });
  }

  const db = admin.firestore();
  const base = process.env.SMOKE_BASE_URL || 'http://127.0.0.1:3001';
  const health = await fetch(`${base}/health`);
  if (!health.ok) throw new Error(`Backend not reachable at ${base}`);

  const runId = Date.now();
  const storeHandle = `smoke-${runId}`;
  const adminUid = `smoke-admin-${runId}`;
  const buyerUid = `smoke-buyer-${runId}`;
  const createdOrders = [];
  const createdBuckets = [];
  const proofUrl = 'https://res.cloudinary.com/demo/image/upload/v1/smoke-proof.jpg';

  try {
    await Promise.all([
      db.collection('users').doc(adminUid).set({ userType: 'seller', storeHandle }, { merge: true }),
      db.collection('users').doc(buyerUid).set({ userType: 'buyer', storeHandle }, { merge: true }),
    ]);

    const adminToken = await idToken(adminUid, { role: 'admin', storeHandle }, apiKey);
    const buyerToken = await idToken(buyerUid, { role: 'buyer', storeHandle }, apiKey);

    const account1 = await call(base, 'create-account', 'POST', '/api/admin/payment/buckets', adminToken, {
      vendorName: 'Smoke Vendor',
      vendorUpiId: `smoke${runId}@upi`,
      qrImageUrl: proofUrl,
      qrType: 'UPI',
      priority: 1,
      limitAmount: 5000,
    });
    const bucketId = account1.data.bucketId;
    createdBuckets.push(bucketId);

    await call(base, 'activate-account', 'PATCH', `/api/admin/payment/buckets/${bucketId}/status`, adminToken, {
      status: 'ACTIVE',
    });

    const order1 = await call(base, 'create-order', 'POST', '/api/payment/orders', buyerToken, {
      buyerId: buyerUid,
      orderAmount: 500,
      storeHandle,
    });
    const orderId = order1.data.orderId;
    createdOrders.push(orderId);

    const utr1 = String(runId).slice(-12).padStart(12, '1');
    await call(base, 'submit-utr', 'POST', `/api/payment/orders/${orderId}/submit-utr`, buyerToken, {
      utrNumber: utr1,
      paymentProofUrl: proofUrl,
    });
    await call(base, 'confirm-reconcile', 'POST', `/api/admin/payment/orders/${orderId}/confirm`, adminToken, {
      action: 'RECONCILE',
    });

    console.log('SMOKE TEST COMPLETED');
  } finally {
    const batch = db.batch();
    batch.delete(db.collection('users').doc(adminUid));
    batch.delete(db.collection('users').doc(buyerUid));
    createdOrders.forEach((id) => batch.delete(db.collection('orders').doc(id)));
    createdBuckets.forEach((id) => batch.delete(db.collection('buckets').doc(id)));
    await batch.commit().catch(() => {});
  }
}

main().catch((err) => {
  console.error('SMOKE TEST FAILED:', err);
  process.exit(1);
});
