/**
 * Safely backfills userType: 'seller' ONLY for users missing userType who
 * actually own a storeHandle or at least one catalogue (never promotes buyers).
 * Defaults to DRY_RUN=true; pass DRY_RUN=false to apply.
 */

const { getDb } = require('./_adminInit');

const DRY_RUN = process.env.DRY_RUN !== 'false';
const db = getDb();

async function backfillUserTypeSeller() {
  const cataloguesSnap = await db.collection('catalogues').get();
  const catalogueOwners = new Set(
    cataloguesSnap.docs.map((d) => String((d.data() || {}).userId || '').trim()).filter(Boolean)
  );

  const usersSnap = await db.collection('users').get();
  if (usersSnap.empty) {
    console.log('No users found.');
    return;
  }

  let updated = 0;
  let skipped = 0;
  let batch = db.batch();
  let batchOps = 0;

  for (const doc of usersSnap.docs) {
    const data = doc.data() || {};
    const currentType = String(data.userType || '').trim().toLowerCase();
    const hasStoreHandle = Boolean(String(data.storeHandle || '').trim());
    const ownsCatalogue = catalogueOwners.has(doc.id);

    if (currentType || (!hasStoreHandle && !ownsCatalogue)) {
      skipped += 1;
      continue;
    }

    if (DRY_RUN) {
      console.log(`[DRY] Would set userType='seller' on ${doc.id}`);
      updated += 1;
      continue;
    }

    batch.update(doc.ref, { userType: 'seller' });
    batchOps += 1;
    updated += 1;

    if (batchOps >= 450) {
      await batch.commit();
      batch = db.batch();
      batchOps = 0;
    }
  }

  if (!DRY_RUN && batchOps > 0) {
    await batch.commit();
  }

  console.log(`Backfill complete (${DRY_RUN ? 'DRY RUN' : 'LIVE'}). Updated: ${updated}, Skipped: ${skipped}`);
}

backfillUserTypeSeller()
  .then(() => process.exit(0))
  .catch((error) => {
    console.error('Backfill failed:', error);
    process.exit(1);
  });
