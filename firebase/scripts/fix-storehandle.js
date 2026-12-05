/**
 * Populates missing storeHandle on nested catalogue orders from seller lookup.
 * Defaults to DRY_RUN=true; pass DRY_RUN=false to apply updates.
 */

const { getDb } = require('./_adminInit');

const DRY_RUN = process.env.DRY_RUN !== 'false';
const db = getDb();

async function fixCatalogueOrderStoreHandles() {
  console.log(`Mode: ${DRY_RUN ? 'DRY RUN' : 'LIVE'}`);
  let totalScanned = 0;
  let totalUpdated = 0;
  let totalErrors = 0;

  const catalogues = await db.collection('catalogues').get();
  for (const catalogueDoc of catalogues.docs) {
    const catalogueData = catalogueDoc.data() || {};
    const sellerId = catalogueData.userId;
    if (!sellerId) continue;

    const sellerDoc = await db.collection('users').doc(sellerId).get();
    const storeHandle = sellerDoc.exists ? sellerDoc.data().storeHandle : null;
    if (!storeHandle) continue;

    const ordersRef = db.collection('catalogues').doc(catalogueDoc.id).collection('orders');
    const orders = await ordersRef.get();
    for (const orderDoc of orders.docs) {
      totalScanned += 1;
      if ((orderDoc.data() || {}).storeHandle) continue;

      if (DRY_RUN) {
        console.log(`[DRY] Order ${orderDoc.id}: would add storeHandle="${storeHandle}"`);
      } else {
        try {
          await ordersRef.doc(orderDoc.id).update({ storeHandle });
          totalUpdated += 1;
        } catch (err) {
          console.error(`Order ${orderDoc.id}: ${err.message}`);
          totalErrors += 1;
        }
      }
    }
  }

  console.log({ totalScanned, totalUpdated, totalErrors });
  process.exit(totalErrors > 0 ? 1 : 0);
}

fixCatalogueOrderStoreHandles().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
