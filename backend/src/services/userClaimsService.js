const { getAdmin, getDb } = require('../utils/firebaseAdmin');
const { buildError } = require('../constants/paymentErrors');

const STORE_HANDLE_REGEX = /^[a-z0-9][a-z0-9-_]{1,38}[a-z0-9]$/;

function normalizeHandle(value) {
  return String(value || '').trim().toLowerCase();
}

function validateStoreHandle(storeHandle) {
  const normalized = normalizeHandle(storeHandle);
  if (!STORE_HANDLE_REGEX.test(normalized)) {
    throw buildError('INVALID_INPUT', {
      message: 'storeHandle must be 3-40 chars (lowercase alphanumeric, hyphen, underscore).',
    });
  }
  return normalized;
}

/**
 * Sets storeHandle + role custom claims while preserving unrelated existing claims (e.g. superAdmin),
 * and maintains the public non-PII `/stores/{storeHandle}` projection.
 */
async function setStoreHandleClaim(uid, storeHandle, role = 'seller', publicStoreMeta = null) {
  if (!uid) throw buildError('INVALID_INPUT', { message: 'uid required' });
  const scoped = validateStoreHandle(storeHandle);
  const normalizedRole = String(role || 'seller').trim().toLowerCase();

  const admin = getAdmin();
  const db = getDb();

  const storeRef = db.collection('stores').doc(scoped);
  await db.runTransaction(async (tx) => {
    const storeSnap = await tx.get(storeRef);
    if (storeSnap.exists) {
      const existingOwner = String(storeSnap.data()?.ownerUid || '').trim();
      if (existingOwner && existingOwner !== uid) {
        throw buildError('STORE_HANDLE_TAKEN');
      }
    }

    const userRef = db.collection('users').doc(uid);
    const userSnap = await tx.get(userRef);
    const userData = userSnap.exists ? (userSnap.data() || {}) : {};
    const prevHandle = normalizeHandle(userData.storeHandle);

    if (prevHandle && prevHandle !== scoped) {
      const prevStoreRef = db.collection('stores').doc(prevHandle);
      const prevSnap = await tx.get(prevStoreRef);
      if (prevSnap.exists && String(prevSnap.data()?.ownerUid || '') === uid) {
        tx.delete(prevStoreRef);
      }
    }

    tx.set(
      userRef,
      {
        storeHandle: scoped,
        userType: normalizedRole === 'admin' ? 'seller' : normalizedRole,
        claimsSyncedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    const storeDoc = {
      ownerUid: uid,
      storeHandle: scoped,
      storeName: publicStoreMeta?.storeName ?? userData.storeName ?? userData.name ?? scoped,
      customDomain: publicStoreMeta?.customDomain ?? userData.customDomain ?? null,
      logoUrl: publicStoreMeta?.logoUrl ?? userData.logoUrl ?? userData.profileImageUrl ?? null,
      storeMode: publicStoreMeta?.storeMode ?? userData.storeMode ?? 'public',
      inventoryTracking:
        publicStoreMeta?.inventoryTracking ?? userData.inventoryTracking ?? true,
      rewardsEnabled: Boolean(publicStoreMeta?.rewardsEnabled ?? userData.rewardsEnabled ?? false),
      taxRate: Number(publicStoreMeta?.taxRate ?? userData.taxRate ?? 0),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    };

    tx.set(storeRef, storeDoc, { merge: true });
  });

  const userRecord = await admin.auth().getUser(uid);
  const existingClaims = userRecord.customClaims || {};
  await admin.auth().setCustomUserClaims(uid, {
    ...existingClaims,
    storeHandle: scoped,
    role: normalizedRole,
  });

  return { uid, storeHandle: scoped, role: normalizedRole };
}

module.exports = {
  setStoreHandleClaim,
  validateStoreHandle,
};
