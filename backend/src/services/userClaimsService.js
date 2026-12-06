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

function normalizeStoreMode(value, fallback = 'public') {
  const raw = String(value ?? '').trim().toLowerCase();
  if (raw === 'private') return 'private';
  if (raw === 'public') return 'public';
  return fallback === 'private' ? 'private' : 'public';
}

function buildStoreDoc({ uid, scoped, userData = {}, publicStoreMeta = null, updatedAt = null }) {
  const rawMode = publicStoreMeta?.storeMode ?? userData.storeMode ?? 'public';
  const storeMode = normalizeStoreMode(rawMode, 'public');

  return {
    ownerUid: uid,
    storeHandle: scoped,
    storeName:
      publicStoreMeta?.storeName
      ?? publicStoreMeta?.businessName
      ?? userData.storeName
      ?? userData.businessName
      ?? userData.name
      ?? scoped,
    businessName:
      publicStoreMeta?.businessName
      ?? userData.businessName
      ?? publicStoreMeta?.storeName
      ?? userData.storeName
      ?? null,
    storeDescription: publicStoreMeta?.storeDescription ?? userData.storeDescription ?? null,
    customDomain: publicStoreMeta?.customDomain ?? userData.customDomain ?? null,
    logoUrl: publicStoreMeta?.logoUrl ?? userData.logoUrl ?? userData.profileImageUrl ?? null,
    storeMode,
    inventoryTracking:
      publicStoreMeta?.inventoryTracking ?? userData.inventoryTracking ?? true,
    requestProductEnabled: Boolean(
      publicStoreMeta?.requestProductEnabled ?? userData.requestProductEnabled ?? false
    ),
    rewardsEnabled: Boolean(publicStoreMeta?.rewardsEnabled ?? userData.rewardsEnabled ?? false),
    rewardsPointsPerRupee: Number(
      publicStoreMeta?.rewardsPointsPerRupee ?? userData.rewardsPointsPerRupee ?? 1
    ),
    rewardsAllowCheckoutRedeem:
      publicStoreMeta?.rewardsAllowCheckoutRedeem ?? userData.rewardsAllowCheckoutRedeem ?? true,
    taxRate: Number(publicStoreMeta?.taxRate ?? userData.taxRate ?? 0),
    contactEmail: publicStoreMeta?.contactEmail ?? userData.contactEmail ?? null,
    contactPhone: publicStoreMeta?.contactPhone ?? userData.contactPhone ?? userData.phone ?? null,
    contactWhatsapp: publicStoreMeta?.contactWhatsapp ?? userData.contactWhatsapp ?? null,
    contactAddress:
      publicStoreMeta?.contactAddress ?? userData.contactAddress ?? userData.address ?? null,
    updatedAt,
  };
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

    const userPatch = {
      storeHandle: scoped,
      userType: normalizedRole === 'admin' ? 'seller' : normalizedRole,
      claimsSyncedAt: admin.firestore.FieldValue.serverTimestamp(),
    };
    if (publicStoreMeta && Object.prototype.hasOwnProperty.call(publicStoreMeta, 'storeMode')) {
      userPatch.storeMode = normalizeStoreMode(publicStoreMeta.storeMode, 'public');
    }

    tx.set(userRef, userPatch, { merge: true });

    const storeDoc = buildStoreDoc({
      uid,
      scoped,
      userData,
      publicStoreMeta,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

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
  normalizeStoreMode,
  buildStoreDoc,
};
