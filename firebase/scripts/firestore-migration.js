/**
 * firestore-migration.js
 * Populates missing sellerId and storeHandle fields on nested catalogue orders.
 * Defaults to DRY_RUN=true; pass DRY_RUN=false to write changes.
 */

const { getDb } = require('./_adminInit');

const DRY_RUN = process.env.DRY_RUN !== 'false';
const BATCH_SIZE = 100;
const DELAY_MS = 500;

const db = getDb();

async function getSellerStoreHandle(sellerId) {
  const userDoc = await db.collection('users').doc(sellerId).get();
  return userDoc.exists ? userDoc.data().storeHandle || null : null;
}

async function migrateCatalogueOrders() {
  let totalScanned = 0;
  let totalUpdated = 0;
  let totalErrors = 0;

  const catalogues = await db.collection('catalogues').get();
  for (const catalogueDoc of catalogues.docs) {
    const catalogueId = catalogueDoc.id;
    const catalogueData = catalogueDoc.data() || {};
    if (!catalogueData.userId) continue;

    const ordersRef = db.collection('catalogues').doc(catalogueId).collection('orders');
    const orders = await ordersRef.get();
    if (orders.empty) continue;

    const sellerHandle = catalogueData.storeHandle || (await getSellerStoreHandle(catalogueData.userId));
    for (const orderDoc of orders.docs) {
      totalScanned += 1;
      const orderData = orderDoc.data() || {};
      const updates = {};

      if (!orderData.sellerId && catalogueData.userId) {
        updates.sellerId = catalogueData.userId;
      }
      if (!orderData.storeHandle && sellerHandle) {
        updates.storeHandle = sellerHandle;
      }

      if (Object.keys(updates).length > 0) {
        if (DRY_RUN) {
          console.log(`[DRY] Order ${orderDoc.id}: would set`, Object.keys(updates));
        } else {
          try {
            await ordersRef.doc(orderDoc.id).update(updates);
            totalUpdated += 1;
          } catch (err) {
            console.error(`Order ${orderDoc.id} error: ${err.message}`);
            totalErrors += 1;
          }
        }
      }
    }
  }

  return { totalScanned, totalUpdated, totalErrors };
}

async function verifyRootOrders() {
  let totalScanned = 0;
  let missingStoreHandle = 0;
  let lastDoc = null;
  let hasMore = true;

  while (hasMore) {
    let query = db.collection('orders').orderBy('__name__').limit(BATCH_SIZE);
    if (lastDoc) query = query.startAfter(lastDoc);
    const snap = await query.get();
    hasMore = snap.size === BATCH_SIZE;

    for (const doc of snap.docs) {
      totalScanned += 1;
      if (!(doc.data() || {}).storeHandle) {
        missingStoreHandle += 1;
        console.warn(`Root order ${doc.id} is missing storeHandle`);
      }
    }

    if (hasMore) {
      lastDoc = snap.docs[snap.docs.length - 1];
      await new Promise((resolve) => setTimeout(resolve, DELAY_MS));
    }
  }

  return { totalScanned, missingStoreHandle };
}

async function main() {
  console.log(`Mode: ${DRY_RUN ? 'DRY RUN (no changes)' : 'LIVE (writes enabled)'}`);
  const catalogueOrders = await migrateCatalogueOrders();
  const rootOrders = await verifyRootOrders();
  console.log('Summary:', { catalogueOrders, rootOrders });
  process.exit(catalogueOrders.totalErrors > 0 ? 1 : 0);
}

main().catch((err) => {
  console.error('Migration failed:', err.message);
  process.exit(1);
});
