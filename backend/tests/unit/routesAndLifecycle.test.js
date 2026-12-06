const test = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const Module = require('node:module');

const stores = {
  users: new Map(),
  stores: new Map(),
  buckets: new Map(),
  orders: new Map(),
  suffixIndex: new Map(),
  utrIndex: new Map(),
  alertLogs: new Map(),
};

const authUsers = new Map();
const tokenRegistry = new Map();
let idSeq = 1;

function makeTimestamp(ms) {
  return {
    _ms: ms,
    toMillis() {
      return this._ms;
    },
  };
}

function makeDocRef(collectionName, docId) {
  return {
    id: docId,
    _collection: collectionName,
    async get() {
      const col = stores[collectionName];
      const exists = col.has(docId);
      const data = exists ? { ...col.get(docId) } : undefined;
      return {
        id: docId,
        exists,
        ref: this,
        data: () => (data ? { ...data } : undefined),
        get: (k) => (data ? data[k] : undefined),
      };
    },
    async set(data, options = {}) {
      const col = stores[collectionName];
      col.set(docId, options?.merge && col.has(docId) ? { ...col.get(docId), ...data } : { ...data });
    },
    async update(patch) {
      const col = stores[collectionName];
      col.set(docId, { ...(col.get(docId) || {}), ...patch });
    },
  };
}

function toComparable(val) {
  if (val && typeof val.toMillis === 'function') return val.toMillis();
  return val;
}

function makeQuery(collectionName, filters = [], limitCount = null) {
  return {
    where(field, op, value) {
      return makeQuery(collectionName, [...filters, { field, op, value }], limitCount);
    },
    orderBy() {
      return this;
    },
    limit(n) {
      return makeQuery(collectionName, filters, n);
    },
    startAfter() {
      return this;
    },
    async get() {
      const col = stores[collectionName] || new Map();
      const matches = [];
      for (const [id, doc] of col.entries()) {
        let ok = true;
        for (const f of filters) {
          const left = toComparable(doc[f.field]);
          const right = toComparable(f.value);
          if (f.op === '==') {
            if (left !== right) ok = false;
          } else if (f.op === '<=') {
            if (!(left <= right)) ok = false;
          } else if (f.op === 'in') {
            if (!Array.isArray(f.value) || !f.value.includes(doc[f.field])) ok = false;
          }
        }
        if (ok) {
          const snapshotData = { ...doc };
          matches.push({
            id,
            exists: true,
            ref: makeDocRef(collectionName, id),
            data: () => ({ ...snapshotData }),
            get: (k) => snapshotData[k],
          });
        }
      }
      const sliced = limitCount ? matches.slice(0, limitCount) : matches;
      return { empty: sliced.length === 0, docs: sliced };
    },
  };
}

const fakeDb = {
  collection(name) {
    if (!stores[name]) stores[name] = new Map();
    const baseQuery = makeQuery(name);
    return {
      doc(id) {
        return makeDocRef(name, id || `${name}_${idSeq++}`);
      },
      where: baseQuery.where,
      orderBy: baseQuery.orderBy,
      limit: baseQuery.limit,
      get: baseQuery.get,
    };
  },
  collectionGroup() {
    return {
      where() {
        return {
          async get() {
            return { empty: true, docs: [] };
          },
        };
      },
    };
  },
  batch() {
    const ops = [];
    return {
      update(ref, patch) {
        ops.push(() => {
          const col = stores[ref._collection];
          col.set(ref.id, { ...(col.get(ref.id) || {}), ...patch });
        });
      },
      async commit() {
        ops.forEach((fn) => fn());
      },
    };
  },
  async runTransaction(fn) {
    const tx = {
      async get(target) {
        return target.get();
      },
      set(ref, data, options = {}) {
        const col = stores[ref._collection];
        col.set(ref.id, options?.merge && col.has(ref.id) ? { ...col.get(ref.id), ...data } : { ...data });
      },
      create(ref, data) {
        const col = stores[ref._collection];
        if (col.has(ref.id)) {
          throw new Error(`Document already exists: ${ref._collection}/${ref.id}`);
        }
        col.set(ref.id, { ...data });
      },
      update(ref, patch) {
        const col = stores[ref._collection];
        if (!col.has(ref.id)) throw new Error(`Missing document: ${ref._collection}/${ref.id}`);
        col.set(ref.id, { ...col.get(ref.id), ...patch });
      },
      delete(ref) {
        stores[ref._collection].delete(ref.id);
      },
    };
    return fn(tx);
  },
};

const fakeAdmin = {
  auth: () => ({
    async verifyIdToken(token) {
      const claims = tokenRegistry.get(token);
      if (!claims) throw new Error('Invalid token');
      return claims;
    },
    async getUser(uid) {
      return authUsers.get(uid) || { uid, customClaims: {} };
    },
    async setCustomUserClaims(uid, customClaims) {
      const prev = authUsers.get(uid) || { uid, customClaims: {} };
      authUsers.set(uid, { ...prev, customClaims: { ...customClaims } });
    },
  }),
  firestore: {
    Timestamp: {
      now: () => makeTimestamp(Date.now()),
      fromMillis: (ms) => makeTimestamp(ms),
    },
    FieldValue: {
      serverTimestamp: () => makeTimestamp(Date.now()),
    },
  },
};

const firebaseAdminPath = require.resolve('../../src/utils/firebaseAdmin');
require.cache[firebaseAdminPath] = new Module(firebaseAdminPath);
require.cache[firebaseAdminPath].filename = firebaseAdminPath;
require.cache[firebaseAdminPath].loaded = true;
require.cache[firebaseAdminPath].exports = {
  getDb: () => fakeDb,
  getAdmin: () => fakeAdmin,
  getMessaging: () => ({ sendEachForMulticast: async () => ({ successCount: 0, failureCount: 0 }) }),
};

const { createApp } = require('../../src/app');
const { createRateLimiter } = require('../../src/middleware/rateLimiter');
const { createBucket, updateBucketStatus } = require('../../src/services/bucketAllocatorService');
const { createOrder } = require('../../src/services/orderPaymentService');
const { cancelPendingOrder } = require('../../src/services/buyerCancelService');
const { expireOrder, resetSweepThrottle, runExpirySweep } = require('../../src/services/orderExpiryService');
const { reopenDisputedOrder } = require('../../src/services/reopenService');
const { checkBucketHealth } = require('../../src/services/bucketHealthService');
const { submitUtr } = require('../../src/services/utrService');
const { confirmOrder } = require('../../src/services/adminConfirmationService');
const { ORDER_STATUS, BUCKET_STATUS, CONFIRM_ACTION } = require('../../src/constants/paymentStatuses');

function resetAll() {
  Object.values(stores).forEach((m) => m.clear());
  authUsers.clear();
  tokenRegistry.clear();
  idSeq = 1;
}

async function withServer(fn) {
  const app = createApp();
  const server = http.createServer(app);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  try {
    await fn(baseUrl);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

async function apiJson(baseUrl, path, { method = 'GET', token = null, body = null } = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(`${baseUrl}${path}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json();
  return { status: res.status, json };
}

test('HTTP routes enforce auth, buyer/admin roles, store scope, and end-to-end payment flow', async () => {
  resetAll();
  stores.users.set('buyer_1', { userType: 'buyer' });
  stores.users.set('seller_1', { userType: 'seller', storeHandle: 'acme-shop' });
  stores.users.set('seller_unscoped', { userType: 'seller', storeHandle: 'unverified-claim' });
  tokenRegistry.set('tok_buyer', { uid: 'buyer_1', role: 'buyer', userType: 'buyer' });
  tokenRegistry.set('tok_seller', { uid: 'seller_1', role: 'seller', storeHandle: 'acme-shop' });
  tokenRegistry.set('tok_unscoped', { uid: 'seller_unscoped', role: 'seller' });

  await withServer(async (baseUrl) => {
    const health = await apiJson(baseUrl, '/api/health');
    assert.equal(health.status, 200);
    assert.equal(health.json.ok, true);

    // Unauthenticated rejected
    const unauth = await apiJson(baseUrl, '/api/payment/orders', { method: 'POST', body: { orderAmount: 100 } });
    assert.equal(unauth.status, 401);
    assert.equal(unauth.json.code, 'UNAUTHORIZED');

    // Buyer cannot access admin endpoint
    const wrongRole = await apiJson(baseUrl, '/api/admin/payment/buckets', { token: 'tok_buyer' });
    assert.equal(wrongRole.status, 403);
    assert.equal(wrongRole.json.code, 'FORBIDDEN');

    // Seller without verified JWT storeHandle claim rejected on scoped admin route
    const noScope = await apiJson(baseUrl, '/api/admin/payment/buckets', { token: 'tok_unscoped' });
    assert.equal(noScope.status, 403);
    assert.equal(noScope.json.code, 'STORE_SCOPE_REQUIRED');

    // Seller claims sync reserves unique handle and sets custom claims
    const syncRes = await apiJson(baseUrl, '/api/admin/payment/claims/sync', {
      method: 'POST',
      token: 'tok_seller',
      body: { storeHandle: 'acme-shop', storeMeta: { storeName: 'Acme Shop' } },
    });
    assert.equal(syncRes.status, 200);
    assert.equal(authUsers.get('seller_1').customClaims.storeHandle, 'acme-shop');

    // Different seller cannot hijack existing storeHandle
    const hijack = await apiJson(baseUrl, '/api/admin/payment/claims/sync', {
      method: 'POST',
      token: 'tok_unscoped',
      body: { storeHandle: 'acme-shop' },
    });
    assert.equal(hijack.status, 409);
    assert.equal(hijack.json.code, 'STORE_HANDLE_TAKEN');

    // Admin creates and activates a collection bucket via HTTP
    const createBucketRes = await apiJson(baseUrl, '/api/admin/payment/buckets', {
      method: 'POST',
      token: 'tok_seller',
      body: {
        vendorName: 'Acme Primary',
        vendorUpiId: 'acme@upi',
        qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png',
        qrType: 'UPI',
        priority: 1,
        limitAmount: 2000,
      },
    });
    assert.equal(createBucketRes.status, 200);
    const bucketId = createBucketRes.json.data.bucketId;

    const activateRes = await apiJson(baseUrl, `/api/admin/payment/buckets/${bucketId}/status`, {
      method: 'PATCH',
      token: 'tok_seller',
      body: { status: BUCKET_STATUS.ACTIVE },
    });
    assert.equal(activateRes.status, 200);

    // Buyer creates payment order, submits UTR, polls status, and admin confirms via HTTP
    const createOrderRes = await apiJson(baseUrl, '/api/payment/orders', {
      method: 'POST',
      token: 'tok_buyer',
      body: { buyerId: 'buyer_1', orderAmount: 300, storeHandle: 'acme-shop' },
    });
    assert.equal(createOrderRes.status, 200);
    const orderId = createOrderRes.json.data.orderId;

    const utrRes = await apiJson(baseUrl, `/api/payment/orders/${orderId}/submit-utr`, {
      method: 'POST',
      token: 'tok_buyer',
      body: {
        utrNumber: '111122223333',
        paymentProofUrl: 'https://firebasestorage.googleapis.com/v0/b/easysell/o/slip.jpg',
      },
    });
    assert.equal(utrRes.status, 200);
    assert.equal(utrRes.json.data.paymentStatus, ORDER_STATUS.UTR_SUBMITTED);

    const statusRes = await apiJson(baseUrl, `/api/payment/orders/${orderId}/status`, { token: 'tok_buyer' });
    assert.equal(statusRes.status, 200);
    assert.equal(statusRes.json.data.paymentStatus, ORDER_STATUS.UTR_SUBMITTED);

    const confirmRes = await apiJson(baseUrl, `/api/admin/payment/orders/${orderId}/confirm`, {
      method: 'POST',
      token: 'tok_seller',
      body: { action: CONFIRM_ACTION.RECONCILE },
    });
    assert.equal(confirmRes.status, 200);
    assert.equal(confirmRes.json.data.paymentStatus, ORDER_STATUS.RECONCILED);
  });
});

test('createRateLimiter emits headers and returns RATE_LIMITED error past maxRequests', () => {
  const limiter = createRateLimiter({ keyPrefix: 'test-limit', windowMs: 10000, maxRequests: 2 });
  const headers = {};
  const req = { auth: { uid: 'u1' }, ip: '127.0.0.1', headers: {} };
  const res = {
    setHeader(k, v) {
      headers[k] = v;
    },
  };
  const nextErrors = [];
  const next = (err) => nextErrors.push(err || null);

  limiter(req, res, next);
  limiter(req, res, next);
  limiter(req, res, next);

  assert.equal(headers['X-RateLimit-Limit'], '2');
  assert.equal(nextErrors[0], null);
  assert.equal(nextErrors[1], null);
  assert.equal(nextErrors[2].code, 'RATE_LIMITED');
});

test('cancelPendingOrder, runExpirySweep, reopenDisputedOrder, and checkBucketHealth keep ledger consistent', async () => {
  resetAll();
  const bucket = await createBucket(
    {
      vendorName: 'Main',
      vendorUpiId: 'main@upi',
      qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png',
      qrType: 'UPI',
      priority: 1,
      limitAmount: 1000,
    },
    'demo-shop'
  );
  await updateBucketStatus(bucket.bucketId, BUCKET_STATUS.ACTIVE, 'demo-shop');

  // 1. Create pending order & check health while active vs paused
  const o1 = await createOrder({ buyerId: 'b1', orderAmount: 200, storeHandle: 'demo-shop' });
  const healthy = await checkBucketHealth(o1.orderId, 'b1');
  assert.equal(healthy.healthy, true);

  await updateBucketStatus(bucket.bucketId, BUCKET_STATUS.PAUSED, 'demo-shop');
  const pausedHealth = await checkBucketHealth(o1.orderId, 'b1');
  assert.equal(pausedHealth.healthy, false);
  assert.equal(pausedHealth.reason, 'BUCKET_NOT_ACTIVE');

  // Cancel releases reservedAmount + suffixIndex
  const cancelled = await cancelPendingOrder(o1.orderId, 'b1');
  assert.equal(cancelled.cancelled, true);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 0);
  assert.equal(stores.suffixIndex.size, 0);

  // 2. Expiry sweep expires stale PENDING orders and leaves active future ones alone
  await updateBucketStatus(bucket.bucketId, BUCKET_STATUS.ACTIVE, 'demo-shop');
  const oStale = await createOrder({ buyerId: 'b1', orderAmount: 150, storeHandle: 'demo-shop' });
  const oFresh = await createOrder({ buyerId: 'b2', orderAmount: 100, storeHandle: 'demo-shop' });
  stores.orders.set(oStale.orderId, {
    ...stores.orders.get(oStale.orderId),
    expiresAt: makeTimestamp(Date.now() - 5000),
  });

  await runExpirySweep();
  assert.equal(stores.orders.get(oStale.orderId).paymentStatus, ORDER_STATUS.EXPIRED);
  assert.equal(stores.orders.get(oFresh.orderId).paymentStatus, ORDER_STATUS.PENDING);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 100);

  // Clean up oFresh via direct expireOrder
  await expireOrder(oFresh.orderId);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 0);

  // 3. Disputed order reopen re-reserves amount and restores suffix
  const oDispute = await createOrder({ buyerId: 'b3', orderAmount: 400, storeHandle: 'demo-shop' });
  await submitUtr(
    oDispute.orderId,
    'b3',
    '444455556666',
    'https://firebasestorage.googleapis.com/v0/b/easysell/o/slip2.png'
  );
  await confirmOrder(oDispute.orderId, CONFIRM_ACTION.DISPUTE, 'admin_1', 'demo-shop');
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 0);
  assert.equal(stores.suffixIndex.size, 0);

  const reopened = await reopenDisputedOrder(oDispute.orderId, 'admin_1', 'demo-shop');
  assert.equal(reopened.paymentStatus, ORDER_STATUS.PAYMENT_UNDER_REVIEW);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 400);
  assert.equal(stores.suffixIndex.size, 1);
});

test('POST /api/internal/expiry-sweep requires CRON_SECRET and sweeps expired pending orders', async () => {
  resetAll();
  const prevSecret = process.env.CRON_SECRET;
  const bucket = await createBucket(
    {
      vendorName: 'Main',
      vendorUpiId: 'main@upi',
      qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png',
      qrType: 'UPI',
      priority: 1,
      limitAmount: 500,
    },
    'demo-shop'
  );
  await updateBucketStatus(bucket.bucketId, BUCKET_STATUS.ACTIVE, 'demo-shop');

  const stale = await createOrder({ buyerId: 'b1', orderAmount: 400, storeHandle: 'demo-shop' });
  stores.orders.set(stale.orderId, {
    ...stores.orders.get(stale.orderId),
    expiresAt: makeTimestamp(Date.now() - 10_000),
  });

  try {
    delete process.env.CRON_SECRET;
    await withServer(async (baseUrl) => {
      const noSecret = await apiJson(baseUrl, '/api/internal/expiry-sweep', {
        method: 'POST',
        token: 'anything',
      });
      assert.equal(noSecret.status, 401);

      process.env.CRON_SECRET = 'super-secret-cron-token-1234';
      const wrongSecret = await apiJson(baseUrl, '/api/internal/expiry-sweep', {
        method: 'POST',
        token: 'wrong-token',
      });
      assert.equal(wrongSecret.status, 401);

      const okRes = await apiJson(baseUrl, '/api/internal/expiry-sweep', {
        method: 'POST',
        token: 'super-secret-cron-token-1234',
      });
      assert.equal(okRes.status, 200);
      assert.equal(okRes.json.data.expired, 1);
      assert.equal(stores.orders.get(stale.orderId).paymentStatus, ORDER_STATUS.EXPIRED);
      assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 0);

      // X-Request-Id header correlation check
      const healthResp = await fetch(`${baseUrl}/api/health`, {
        headers: { 'X-Request-Id': 'req-trace-abc' },
      });
      assert.equal(healthResp.headers.get('x-request-id'), 'req-trace-abc');
    });
  } finally {
    if (prevSecret === undefined) delete process.env.CRON_SECRET;
    else process.env.CRON_SECRET = prevSecret;
  }
});

test('createOrder opportunistically runs expiry sweep when capacity is blocked by expired order', async () => {
  resetAll();
  resetSweepThrottle();
  const bucket = await createBucket(
    {
      vendorName: 'Main',
      vendorUpiId: 'main@upi',
      qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png',
      qrType: 'UPI',
      priority: 1,
      limitAmount: 500,
    },
    'demo-shop'
  );
  await updateBucketStatus(bucket.bucketId, BUCKET_STATUS.ACTIVE, 'demo-shop');

  const stale = await createOrder({ buyerId: 'b1', orderAmount: 500, storeHandle: 'demo-shop' });
  stores.orders.set(stale.orderId, {
    ...stores.orders.get(stale.orderId),
    expiresAt: makeTimestamp(Date.now() - 10_000),
  });

  // Bucket currently has 0 available; createOrder triggers throttled sweep and recovers!
  const fresh = await createOrder({ buyerId: 'b2', orderAmount: 350, storeHandle: 'demo-shop' });
  assert.ok(fresh.orderId);
  assert.equal(stores.orders.get(stale.orderId).paymentStatus, ORDER_STATUS.EXPIRED);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 350);
});
