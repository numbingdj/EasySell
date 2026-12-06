const test = require('node:test');
const assert = require('node:assert/strict');
const Module = require('node:module');

// In-memory Firestore stub installed before importing services under test.
const stores = {
  buckets: new Map(),
  orders: new Map(),
  suffixIndex: new Map(),
  utrIndex: new Map(),
};

function makeTimestamp(ms) {
  return {
    _ms: ms,
    toMillis() {
      return this._ms;
    },
  };
}

let autoIdCounter = 1;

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
      const col = stores[collectionName];
      const matches = [];
      for (const [id, doc] of col.entries()) {
        let ok = true;
        for (const f of filters) {
          const val = doc[f.field];
          if (f.op === '==') {
            if (val !== f.value) ok = false;
          } else if (f.op === 'in') {
            if (!Array.isArray(f.value) || !f.value.includes(val)) ok = false;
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
      return {
        empty: sliced.length === 0,
        docs: sliced,
      };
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
      if (options && options.merge && col.has(docId)) {
        col.set(docId, { ...col.get(docId), ...data });
      } else {
        col.set(docId, { ...data });
      }
    },
  };
}

const fakeDb = {
  collection(name) {
    if (!stores[name]) stores[name] = new Map();
    const baseQuery = makeQuery(name);
    return {
      doc(id) {
        const docId = id || `${name}_${autoIdCounter++}`;
        return makeDocRef(name, docId);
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
        if (options && options.merge && col.has(ref.id)) {
          col.set(ref.id, { ...col.get(ref.id), ...data });
        } else {
          col.set(ref.id, { ...data });
        }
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
        if (!col.has(ref.id)) {
          throw new Error(`Missing document: ${ref._collection}/${ref.id}`);
        }
        col.set(ref.id, { ...col.get(ref.id), ...patch });
      },
      delete(ref) {
        const col = stores[ref._collection];
        col.delete(ref.id);
      },
    };
    return fn(tx);
  },
};

const fakeAdmin = {
  firestore: {
    Timestamp: {
      now: () => makeTimestamp(Date.now()),
      fromMillis: (ms) => makeTimestamp(ms),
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

const {
  computeAvailable,
  computeAvailablePaise,
  createBucket,
  updateBucketStatus,
  reserveBucketAmountTx,
} = require('../../src/services/bucketAllocatorService');
const { createOrder, getPaymentReadiness } = require('../../src/services/orderPaymentService');
const { submitUtr, correctUtrOnce } = require('../../src/services/utrService');
const { confirmOrder, unresolveReconciledOrder } = require('../../src/services/adminConfirmationService');
const { resolveUnitPrice } = require('../../src/services/storefrontOrderService');
const { ORDER_STATUS, BUCKET_STATUS, CONFIRM_ACTION } = require('../../src/constants/paymentStatuses');

function resetStores() {
  Object.values(stores).forEach((m) => m.clear());
  autoIdCounter = 1;
}

test('computeAvailablePaise and computeAvailable avoid IEEE-754 drift', () => {
  const bucket = { limitAmount: 1000.1, reservedAmount: 200.05, collectedAmount: 100.05 };
  assert.equal(computeAvailablePaise(bucket), 70000);
  assert.equal(computeAvailable(bucket), 700);
});

test('createBucket and updateBucketStatus enforce active UPI uniqueness & closed lock', async () => {
  resetStores();
  const b1 = await createBucket(
    {
      vendorName: 'Main Account',
      vendorUpiId: 'Seller@OKAxis',
      qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png',
      qrType: 'UPI',
      priority: 1,
      limitAmount: 5000,
    },
    'MyStore'
  );
  assert.equal(b1.status, BUCKET_STATUS.PAUSED);
  assert.equal(b1.vendorUpiId, 'seller@okaxis');
  assert.equal(b1.storeHandle, 'mystore');

  const activated = await updateBucketStatus(b1.bucketId, BUCKET_STATUS.ACTIVE, 'mystore');
  assert.equal(activated.status, BUCKET_STATUS.ACTIVE);

  const b2 = await createBucket(
    {
      vendorName: 'Duplicate UPI Account',
      vendorUpiId: 'seller@okaxis',
      qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr2.png',
      qrType: 'UPI',
      priority: 2,
      limitAmount: 5000,
    },
    'mystore'
  );
  await assert.rejects(
    () => updateBucketStatus(b2.bucketId, BUCKET_STATUS.ACTIVE, 'mystore'),
    (err) => err.code === 'VENDOR_ACTIVE_BUCKET_EXISTS'
  );

  await updateBucketStatus(b2.bucketId, BUCKET_STATUS.CLOSED, 'mystore');
  await assert.rejects(
    () => updateBucketStatus(b2.bucketId, BUCKET_STATUS.ACTIVE, 'mystore'),
    (err) => err.code === 'INVALID_INPUT'
  );
});

test('reserveBucketAmountTx rejects overflow over bucket limit', () => {
  const txStub = { update() {} };
  assert.throws(
    () =>
      reserveBucketAmountTx(
        txStub,
        { ref: {}, limitAmount: 1000, reservedAmount: 400, collectedAmount: 500 },
        150
      ),
    (err) => err.code === 'BUCKET_CAPACITY_CHANGED'
  );
});

test('getPaymentReadiness and createOrder reserve capacity + suffix cleanly', async () => {
  resetStores();
  const bucket = await createBucket(
    {
      vendorName: 'Primary',
      vendorUpiId: 'merchant@upi',
      qrImageUrl: 'https://firebasestorage.googleapis.com/v0/b/demo/o/qr.png',
      qrType: 'UPI',
      priority: 1,
      limitAmount: 1000,
    },
    'demo-shop'
  );
  await updateBucketStatus(bucket.bucketId, BUCKET_STATUS.ACTIVE, 'demo-shop');

  const tooLarge = await getPaymentReadiness({ orderAmount: 1200, storeHandle: 'demo-shop' });
  assert.equal(tooLarge.ready, false);
  assert.equal(tooLarge.code, 'ORDER_TOO_LARGE_FOR_BUCKETS');
  assert.equal(tooLarge.retryable, true);

  const ready = await getPaymentReadiness({ orderAmount: 250, storeHandle: 'demo-shop' });
  assert.equal(ready.ready, true);
  assert.ok(ready.estimatedSuffix >= 1 && ready.estimatedSuffix <= 98);

  const order = await createOrder({
    buyerId: 'buyer_1',
    orderAmount: 250,
    storeHandle: 'demo-shop',
  });
  assert.ok(order.orderId);
  assert.ok(order.uniquePayableAmount > 250 && order.uniquePayableAmount < 251);
  assert.match(order.upiDeepLink, /^upi:\/\/pay\?pa=merchant%40upi/);

  const updatedBucket = stores.buckets.get(bucket.bucketId);
  assert.equal(updatedBucket.reservedAmount, 250);
  assert.equal(stores.suffixIndex.size, 1);
});

test('submitUtr supports idempotent replay, rejects duplicates & expired orders, and correctUtrOnce swaps index', async () => {
  resetStores();
  const futureMs = Date.now() + 10 * 60 * 1000;
  stores.orders.set('ord_1', {
    buyerId: 'buyer_1',
    storeHandle: 'demo-shop',
    paymentStatus: ORDER_STATUS.PENDING,
    expiresAt: makeTimestamp(futureMs),
    utrNumber: null,
    paymentProofUrl: null,
  });
  stores.orders.set('ord_2', {
    buyerId: 'buyer_2',
    storeHandle: 'demo-shop',
    paymentStatus: ORDER_STATUS.PENDING,
    expiresAt: makeTimestamp(futureMs),
    utrNumber: null,
    paymentProofUrl: null,
  });
  stores.orders.set('ord_expired', {
    buyerId: 'buyer_1',
    storeHandle: 'demo-shop',
    paymentStatus: ORDER_STATUS.PENDING,
    expiresAt: makeTimestamp(Date.now() - 1000),
  });

  const proofUrl = 'https://firebasestorage.googleapis.com/v0/b/easysell/o/proof.jpg';
  const submitted = await submitUtr('ord_1', 'buyer_1', '123456789012', proofUrl);
  assert.equal(submitted.paymentStatus, ORDER_STATUS.UTR_SUBMITTED);

  // Idempotent retry on same order & UTR succeeds
  const replay = await submitUtr('ord_1', 'buyer_1', '123456789012', proofUrl);
  assert.equal(replay.utrNumber, '123456789012');

  // Reusing same UTR on another order fails
  await assert.rejects(
    () => submitUtr('ord_2', 'buyer_2', '123456789012', proofUrl),
    (err) => err.code === 'DUPLICATE_UTR'
  );

  // Expired order rejects late UTR
  await assert.rejects(
    () => submitUtr('ord_expired', 'buyer_1', '999999999999', proofUrl),
    (err) => err.code === 'ORDER_EXPIRED_LATE_PAYMENT'
  );

  // Single-use UTR correction moves utrIndex entry cleanly
  const corrected = await correctUtrOnce('ord_1', 'buyer_1', '210987654321');
  assert.equal(corrected.utrCorrected, true);
  assert.equal(stores.utrIndex.has('123456789012'), false);
  assert.equal(stores.utrIndex.has('210987654321'), true);

  await assert.rejects(
    () => correctUtrOnce('ord_1', 'buyer_1', '333333333333'),
    (err) => err.code === 'UTR_CORRECTION_ALREADY_USED'
  );
});

test('confirmOrder RECONCILE fills bucket to FULL and unresolveReconciledOrder reverts cleanly', async () => {
  resetStores();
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

  const created = await createOrder({
    buyerId: 'buyer_1',
    orderAmount: 500,
    storeHandle: 'demo-shop',
  });
  await submitUtr(
    created.orderId,
    'buyer_1',
    '555566667777',
    'https://firebasestorage.googleapis.com/v0/b/easysell/o/slip.png'
  );

  const reconciled = await confirmOrder(created.orderId, CONFIRM_ACTION.RECONCILE, 'admin_1', 'demo-shop');
  assert.equal(reconciled.paymentStatus, ORDER_STATUS.RECONCILED);
  assert.equal(reconciled.bucketStatus, BUCKET_STATUS.FULL);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 0);
  assert.equal(stores.buckets.get(bucket.bucketId).collectedAmount, 500);
  assert.equal(stores.suffixIndex.size, 0);

  const unresolved = await unresolveReconciledOrder(created.orderId, 'admin_1', 'demo-shop');
  assert.equal(unresolved.paymentStatus, ORDER_STATUS.PAYMENT_UNDER_REVIEW);
  assert.equal(unresolved.bucketStatus, BUCKET_STATUS.ACTIVE);
  assert.equal(stores.buckets.get(bucket.bucketId).collectedAmount, 0);
  assert.equal(stores.buckets.get(bucket.bucketId).reservedAmount, 500);
  assert.equal(stores.suffixIndex.size, 1);
});

test('resolveUnitPrice applies matching variant price before bulk tier override', () => {
  const product = {
    price: 100,
    sellingPrice: 90,
    variants: [
      { attributes: { Size: 'M', Color: 'Black' }, sellingPrice: 120 },
      { attributes: { Size: 'L', Color: 'Black' }, sellingPrice: 140 },
    ],
    bulkDiscounts: [
      { minQty: 5, price: 85 },
      { minQty: 10, price: 75 },
    ],
  };

  assert.equal(resolveUnitPrice(product, 2, { Color: 'Black', Size: 'M' }), 120);
  assert.equal(resolveUnitPrice(product, 6, { Size: 'L', Color: 'Black' }), 85);
  assert.equal(resolveUnitPrice(product, 12, null), 75);
});
