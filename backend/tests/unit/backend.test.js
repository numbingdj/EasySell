const test = require('node:test');
const assert = require('node:assert/strict');

const { toPaise, fromPaise, isPositiveFiniteRupees, isWholeRupees } = require('../../src/utils/money');
const { sendError, buildError } = require('../../src/constants/paymentErrors');
const { pickRandomAvailableSuffix, suffixToDocId } = require('../../src/services/suffixEngineService');
const { validatePaymentProofUrl, validateUtr } = require('../../src/services/utrService');
const { areVariantsEqual, resolveUnitPrice, assertStorefrontBuyerAccess } = require('../../src/services/storefrontOrderService');
const { buildStoreDoc, normalizeStoreMode } = require('../../src/services/userClaimsService');
const requireRole = require('../../src/middleware/requireRole');
const requireStoreScope = require('../../src/middleware/requireStoreScope');
const { isOriginAllowed } = require('../../src/app');

function makeMockRes() {
  return {
    statusCode: 200,
    body: null,
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(payload) {
      this.body = payload;
      return this;
    },
  };
}

test('money helpers avoid IEEE-754 drift and reject Infinity/NaN', () => {
  assert.equal(toPaise(100.1 + 0.2), 10030);
  assert.equal(fromPaise(10030), 100.3);
  assert.equal(isPositiveFiniteRupees(Infinity), false);
  assert.equal(isPositiveFiniteRupees(NaN), false);
  assert.equal(isPositiveFiniteRupees(-5), false);
  assert.equal(isPositiveFiniteRupees(12.5), true);
  assert.equal(isWholeRupees(100), true);
  assert.equal(isWholeRupees(100.25), false);
});

test('sendError handles malformed JSON body as 400 INVALID_INPUT', () => {
  const res = makeMockRes();
  sendError(res, { type: 'entity.parse.failed', status: 400 });
  assert.equal(res.statusCode, 400);
  assert.equal(res.body.code, 'INVALID_INPUT');
});

test('sendError preserves domain error codes and defaults unknown errors to 500', () => {
  const resDomain = makeMockRes();
  sendError(resDomain, buildError('DUPLICATE_UTR'));
  assert.equal(resDomain.statusCode, 409);
  assert.equal(resDomain.body.code, 'DUPLICATE_UTR');

  const resUnknown = makeMockRes();
  sendError(resUnknown, new Error('Unexpected failure'));
  assert.equal(resUnknown.statusCode, 500);
  assert.equal(resUnknown.body.code, 'INTERNAL_ERROR');
});

test('suffix engine picks random unused suffix in 1..98 and returns null when full', () => {
  const used = new Set();
  for (let i = 1; i <= 97; i += 1) used.add(i);
  assert.equal(pickRandomAvailableSuffix(used), 98);
  used.add(98);
  assert.equal(pickRandomAvailableSuffix(used), null);
  assert.equal(suffixToDocId('b1', 5), 'b1_05');
});

test('UTR and paymentProofUrl validation enforce 12 digits and approved HTTPS host', () => {
  assert.throws(() => validateUtr(''), (err) => err?.code === 'INVALID_INPUT');
  assert.throws(() => validateUtr('12345abc7890'), (err) => err?.code === 'INVALID_INPUT');
  assert.doesNotThrow(() => validateUtr('123456789012'));

  assert.throws(
    () => validatePaymentProofUrl('http://res.cloudinary.com/a/b.jpg'),
    (err) => err?.code === 'INVALID_INPUT'
  );
  assert.throws(
    () => validatePaymentProofUrl('https://evil.example.com/a.jpg'),
    (err) => err?.code === 'INVALID_INPUT'
  );
  assert.equal(
    validatePaymentProofUrl('https://res.cloudinary.com/demo/image/upload/v1/proof.jpg'),
    'https://res.cloudinary.com/demo/image/upload/v1/proof.jpg'
  );
});

test('areVariantsEqual ignores object key order and resolveUnitPrice selects matching tier', () => {
  assert.equal(areVariantsEqual({ size: 'M', color: 'Red' }, { color: 'Red', size: 'M' }), true);
  assert.equal(areVariantsEqual({ size: 'L', color: 'Red' }, { color: 'Red', size: 'M' }), false);

  const product = {
    sellingPrice: 500,
    bulkDiscounts: [
      { minQty: 5, price: 450 },
      { minQty: 10, price: 400 },
    ],
  };
  assert.equal(resolveUnitPrice(product, 2, null), 500);
  assert.equal(resolveUnitPrice(product, 6, null), 450);
  assert.equal(resolveUnitPrice(product, 12, null), 400);
});

test('requireStoreScope reads strictly from verified JWT claims and ignores profile storeHandle', () => {
  let nextErr = null;
  const req = {
    auth: {
      uid: 'u1',
      tokenStoreHandle: '',
      claims: {},
      profile: { storeHandle: 'victim_store' },
    },
  };
  requireStoreScope(req, {}, (err) => {
    nextErr = err || null;
  });
  assert.equal(nextErr?.code, 'STORE_SCOPE_REQUIRED');

  const reqOk = {
    auth: {
      uid: 'u1',
      tokenStoreHandle: 'my_store',
      claims: { storeHandle: 'my_store' },
      profile: { storeHandle: 'victim_store' },
    },
  };
  let okErr = null;
  requireStoreScope(reqOk, {}, (err) => {
    okErr = err || null;
  });
  assert.equal(okErr, null);
  assert.equal(reqOk.storeHandleScope, 'my_store');
});

test('requireRole enforces buyer vs admin separation', () => {
  let errBuyer = null;
  requireRole('admin')({ auth: { role: 'buyer', userType: 'buyer' } }, {}, (e) => {
    errBuyer = e || null;
  });
  assert.equal(errBuyer?.code, 'FORBIDDEN');

  let errSeller = null;
  requireRole('admin')({ auth: { role: 'seller' } }, {}, (e) => {
    errSeller = e || null;
  });
  assert.equal(errSeller, null);
});

test('CORS allowlist accepts configured origins, Vercel deployment origins, and storefront subdomains, rejects unknown origins', () => {
  assert.equal(isOriginAllowed('http://localhost:3000'), true);
  assert.equal(isOriginAllowed('https://mystore.store.mmproperty.in'), true);
  assert.equal(isOriginAllowed('https://evil.example.com'), false);

  const prevVercelUrl = process.env.VERCEL_URL;
  process.env.VERCEL_URL = 'easysell-preview.vercel.app';
  try {
    assert.equal(isOriginAllowed('https://easysell-preview.vercel.app'), true);
    assert.equal(isOriginAllowed('https://other-site.vercel.app'), false);
  } finally {
    if (prevVercelUrl === undefined) {
      delete process.env.VERCEL_URL;
    } else {
      process.env.VERCEL_URL = prevVercelUrl;
    }
  }
});

test('buildStoreDoc normalizes private storeMode and projects public store metadata', () => {
  assert.equal(normalizeStoreMode('PRIVATE'), 'private');
  assert.equal(normalizeStoreMode('unknown', 'public'), 'public');

  const doc = buildStoreDoc({
    uid: 'seller_1',
    scoped: 'myshop',
    userData: {
      businessName: 'My Shop LLP',
      storeMode: 'public',
      requestProductEnabled: false,
      phone: '9999988888',
    },
    publicStoreMeta: {
      storeMode: 'private',
      requestProductEnabled: true,
      rewardsPointsPerRupee: 2,
    },
  });

  assert.equal(doc.ownerUid, 'seller_1');
  assert.equal(doc.storeHandle, 'myshop');
  assert.equal(doc.storeMode, 'private');
  assert.equal(doc.businessName, 'My Shop LLP');
  assert.equal(doc.storeName, 'My Shop LLP');
  assert.equal(doc.requestProductEnabled, true);
  assert.equal(doc.rewardsPointsPerRupee, 2);
  assert.equal(doc.contactPhone, '9999988888');
});

test('assertStorefrontBuyerAccess blocks unapproved buyers on private stores and allows approved/public', async () => {
  const makeMockDb = (docMap) => ({
    collection: () => ({
      doc: (id) => ({
        get: async () => (
          docMap[id]
            ? { exists: true, data: () => docMap[id] }
            : { exists: false, data: () => null }
        ),
      }),
    }),
  });

  const mockDb = makeMockDb({
    buyer_pending_myshop: { status: 'pending' },
    buyer_approved_myshop: { status: 'approved' },
  });

  await assert.doesNotReject(() => assertStorefrontBuyerAccess({
    db: mockDb,
    sellerData: { storeMode: 'public' },
    buyerId: 'any_buyer',
    storeHandle: 'myshop',
  }));

  await assert.rejects(
    () => assertStorefrontBuyerAccess({
      db: mockDb,
      sellerData: { storeMode: 'private' },
      buyerId: 'buyer_pending',
      storeHandle: 'myshop',
    }),
    (err) => err?.code === 'FORBIDDEN'
  );

  await assert.rejects(
    () => assertStorefrontBuyerAccess({
      db: mockDb,
      sellerData: { storeMode: 'private' },
      buyerId: 'missing_buyer',
      storeHandle: 'myshop',
    }),
    (err) => err?.code === 'FORBIDDEN'
  );

  await assert.doesNotReject(() => assertStorefrontBuyerAccess({
    db: mockDb,
    sellerData: { storeMode: 'private' },
    buyerId: 'buyer_approved',
    storeHandle: 'myshop',
  }));
});
