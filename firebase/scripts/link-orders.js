/**
 * link-orders.js
 * Backfills paymentOrderId links between nested catalogue orders and root payment orders.
 * Enforces buyer/store match, amount proximity, AND +/- 1 hour timestamp proximity.
 * Defaults to DRY_RUN=true; pass DRY_RUN=false to apply.
 */

const { getAdmin, getDb } = require('./_adminInit');

const admin = getAdmin();
const db = getDb();

const DRY_RUN = process.env.DRY_RUN !== 'false';
const BATCH_SIZE = 100;
const DELAY_MS = 500;
const ONE_HOUR_MS = 60 * 60 * 1000;

function toMillis(val) {
  if (!val) return null;
  if (typeof val.toMillis === 'function') return val.toMillis();
  if (typeof val === 'number') return val;
  const parsed = Date.parse(val);
  return Number.isNaN(parsed) ? null : parsed;
}

async function findPaymentOrderForNestedOrder(nestedOrder) {
  const buyerId = nestedOrder.buyerId || nestedOrder.userId;
  const catalogueOrderAmount = Number(nestedOrder.totalAmount || nestedOrder.orderAmount || 0);
  const storeHandle = nestedOrder.storeHandle || '';
  const nestedTs = toMillis(nestedOrder.orderDate || nestedOrder.createdAt);

  if (!buyerId || !storeHandle || catalogueOrderAmount <= 0) {
    return null;
  }

  const snap = await db
    .collection('orders')
    .where('storeHandle', '==', storeHandle)
    .where('buyerId', '==', buyerId)
    .get();

  if (snap.empty) return null;

  let bestMatch = null;
  let smallestDiff = Infinity;

  snap.docs.forEach((doc) => {
    const paymentOrder = doc.data() || {};
    const paymentAmount = Number(paymentOrder.orderAmount || 0);
    const diff = Math.abs(catalogueOrderAmount - paymentAmount);
    const paymentTs = toMillis(paymentOrder.createdAt || paymentOrder.orderDate);

    if (nestedTs != null && paymentTs != null && Math.abs(nestedTs - paymentTs) > ONE_HOUR_MS) {
      return;
    }

    if (diff <= catalogueOrderAmount * 0.1 && diff < smallestDiff) {
      smallestDiff = diff;
      bestMatch = { orderId: doc.id, ...paymentOrder };
    }
  });

  return bestMatch;
}

async function backfillPaymentOrderIds() {
  let totalScanned = 0;
  let totalUpdated = 0;
  let totalSkipped = 0;
  let totalNotFound = 0;
  let totalErrors = 0;

  const catalogues = await db.collection('catalogues').get();
  for (const catalogueDoc of catalogues.docs) {
    const ordersRef = db.collection('catalogues').doc(catalogueDoc.id).collection('orders');
    let lastDoc = null;
    let hasMore = true;

    while (hasMore) {
      let query = ordersRef.orderBy('__name__').limit(BATCH_SIZE);
      if (lastDoc) query = query.startAfter(lastDoc);
      const orders = await query.get();
      hasMore = orders.size === BATCH_SIZE;

      for (const orderDoc of orders.docs) {
        totalScanned += 1;
        const orderData = orderDoc.data() || {};
        if (orderData.paymentOrderId) {
          totalSkipped += 1;
          continue;
        }

        const paymentOrder = await findPaymentOrderForNestedOrder(orderData);
        if (!paymentOrder) {
          totalNotFound += 1;
          continue;
        }

        if (DRY_RUN) {
          console.log(`[DRY] Order ${orderDoc.id} => Payment ${paymentOrder.orderId}`);
        } else {
          try {
            await orderDoc.ref.update({
              paymentOrderId: paymentOrder.orderId,
              updatedAt: admin.firestore.Timestamp.now(),
            });
            totalUpdated += 1;
          } catch (err) {
            console.error(`Order ${orderDoc.id}: ${err.message}`);
            totalErrors += 1;
          }
        }
      }

      if (hasMore) {
        lastDoc = orders.docs[orders.docs.length - 1];
        await new Promise((resolve) => setTimeout(resolve, DELAY_MS));
      }
    }
  }

  return { totalScanned, totalUpdated, totalSkipped, totalNotFound, totalErrors };
}

backfillPaymentOrderIds()
  .then((res) => {
    console.log(`Summary (${DRY_RUN ? 'DRY RUN' : 'LIVE'}):`, res);
    process.exit(res.totalErrors > 0 ? 1 : 0);
  })
  .catch((err) => {
    console.error(err.message);
    process.exit(1);
  });
