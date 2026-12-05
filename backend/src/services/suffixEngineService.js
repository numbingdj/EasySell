const { getDb } = require('../utils/firebaseAdmin');
const { buildError } = require('../constants/paymentErrors');

function suffixToDocId(bucketId, suffix) {
  return `${bucketId}_${String(suffix).padStart(2, '0')}`;
}

function pickRandomAvailableSuffix(usedSet) {
  const available = [];
  for (let i = 1; i <= 98; i += 1) {
    if (!usedSet.has(i)) {
      available.push(i);
    }
  }
  if (!available.length) return null;
  const randomIdx = Math.floor(Math.random() * available.length);
  return available[randomIdx];
}

async function allocateSuffixTx(tx, bucketId) {
  const db = getDb();
  const suffixSnap = await tx.get(
    db.collection('suffixIndex').where('bucketId', '==', bucketId)
  );

  const used = new Set();
  suffixSnap.docs.forEach((doc) => {
    const value = Number(doc.data().suffix);
    if (value >= 1 && value <= 98) used.add(value);
  });

  const selected = pickRandomAvailableSuffix(used);
  if (!selected) {
    throw buildError('SUFFIX_POOL_EXHAUSTED');
  }

  return selected;
}

function reserveSuffixTx(tx, bucketId, suffix, orderId) {
  const db = getDb();
  const suffixId = suffixToDocId(bucketId, suffix);
  const suffixRef = db.collection('suffixIndex').doc(suffixId);
  tx.create(suffixRef, {
    bucketId,
    suffix,
    orderId,
    createdAt: new Date(),
  });
  return suffixRef;
}

module.exports = {
  allocateSuffixTx,
  reserveSuffixTx,
  suffixToDocId,
  pickRandomAvailableSuffix,
};
