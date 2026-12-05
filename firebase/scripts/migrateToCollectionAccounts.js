const fs = require('fs');
const path = require('path');
const { getDb, getAdmin } = require('./_adminInit');

const args = new Set(process.argv.slice(2));
const APPLY = args.has('--apply');
const DELETE_LEDGERS = args.has('--delete-ledgers');
const EXPORT_LEDGER = args.has('--export') || DELETE_LEDGERS;

const admin = getAdmin();
const db = getDb();

function chunkArray(items, size) {
  const chunks = [];
  for (let i = 0; i < items.length; i += size) {
    chunks.push(items.slice(i, i + size));
  }
  return chunks;
}

function serializeForJson(value) {
  if (value == null) return value;
  if (typeof value?.toDate === 'function') return value.toDate().toISOString();
  if (Array.isArray(value)) return value.map((item) => serializeForJson(item));
  if (typeof value === 'object') {
    const out = {};
    Object.keys(value).forEach((key) => {
      out[key] = serializeForJson(value[key]);
    });
    return out;
  }
  return value;
}

async function batchUpdateDeleteField(docs, fieldName) {
  if (!docs.length) return;
  for (const docsChunk of chunkArray(docs, 400)) {
    const batch = db.batch();
    docsChunk.forEach((docSnap) => {
      batch.update(docSnap.ref, { [fieldName]: admin.firestore.FieldValue.delete() });
    });
    await batch.commit();
  }
}

async function batchDeleteDocs(docs) {
  if (!docs.length) return;
  for (const docsChunk of chunkArray(docs, 400)) {
    const batch = db.batch();
    docsChunk.forEach((docSnap) => batch.delete(docSnap.ref));
    await batch.commit();
  }
}

async function exportDebtLedgerDocs(ledgerDocs) {
  if (!ledgerDocs.length) return null;
  const exportDir = path.join(__dirname, 'exports');
  fs.mkdirSync(exportDir, { recursive: true });
  const timestamp = new Date().toISOString().replace(/[:.]/g, '-');
  const outPath = path.join(exportDir, `debtLedger-backup-${timestamp}.json`);
  const payload = ledgerDocs.map((docSnap) => ({
    id: docSnap.id,
    ...serializeForJson(docSnap.data() || {}),
  }));
  fs.writeFileSync(outPath, JSON.stringify(payload, null, 2), 'utf8');
  return outPath;
}

async function migrate() {
  console.log(`Mode: ${APPLY ? 'APPLY' : 'DRY-RUN'}`);
  const [ordersSnap, bucketsSnap, ledgersSnap] = await Promise.all([
    db.collection('orders').where('debtLedgerId', '!=', null).get().catch(() => db.collection('orders').get()),
    db.collection('buckets').where('debtLedgerId', '!=', null).get().catch(() => db.collection('buckets').get()),
    db.collection('debtLedger').get(),
  ]);

  const ordersWithDebtLedgerId = ordersSnap.docs.filter((d) => Object.prototype.hasOwnProperty.call(d.data() || {}, 'debtLedgerId'));
  const bucketsWithDebtLedgerId = bucketsSnap.docs.filter((d) => Object.prototype.hasOwnProperty.call(d.data() || {}, 'debtLedgerId'));
  const ledgerDocs = ledgersSnap.docs;

  console.log({
    ordersWithDebtLedgerId: ordersWithDebtLedgerId.length,
    bucketsWithDebtLedgerId: bucketsWithDebtLedgerId.length,
    ledgerDocs: ledgerDocs.length,
  });

  if (EXPORT_LEDGER) {
    const exportPath = await exportDebtLedgerDocs(ledgerDocs);
    if (exportPath) console.log(`debtLedger export saved (gitignored): ${exportPath}`);
  }

  if (!APPLY) return;
  await batchUpdateDeleteField(ordersWithDebtLedgerId, 'debtLedgerId');
  await batchUpdateDeleteField(bucketsWithDebtLedgerId, 'debtLedgerId');
  if (DELETE_LEDGERS) {
    await batchDeleteDocs(ledgerDocs);
  }
}

migrate()
  .then(() => process.exit(0))
  .catch((error) => {
    console.error('Migration failed:', error);
    process.exit(1);
  });
