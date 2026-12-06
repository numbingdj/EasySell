const { getDb, getAdmin } = require('../utils/firebaseAdmin');
const { ORDER_STATUS } = require('../constants/paymentStatuses');
const { buildError } = require('../constants/paymentErrors');
const { runWithRetry } = require('./transactionRetry');
const { createOrder: createPaymentOrder } = require('./orderPaymentService');
const { cancelPendingOrder } = require('./buyerCancelService');
const { toPaise, fromPaise } = require('../utils/money');
const notificationService = require('../utils/notificationService');
const analyticsService = require('../utils/analyticsService');

function areVariantsEqual(a, b) {
  if (!a && !b) return true;
  if (!a || !b || typeof a !== 'object' || typeof b !== 'object') {
    return String(a || '') === String(b || '');
  }
  const keysA = Object.keys(a).filter((k) => a[k] !== undefined && a[k] !== null && a[k] !== '').sort();
  const keysB = Object.keys(b).filter((k) => b[k] !== undefined && b[k] !== null && b[k] !== '').sort();
  if (keysA.length !== keysB.length) return false;
  return keysA.every((key, i) => key === keysB[i] && String(a[key]) === String(b[key]));
}

function resolveUnitPrice(product, quantity, selectedVariant) {
  let basePrice = Number(product.sellingPrice ?? product.price ?? 0);

  if (selectedVariant && Array.isArray(product.variants)) {
    const matched = product.variants.find((v) =>
      areVariantsEqual(v.attributes || v.variant || v, selectedVariant)
    );
    if (matched && Number.isFinite(Number(matched.sellingPrice ?? matched.price))) {
      basePrice = Number(matched.sellingPrice ?? matched.price);
    }
  }

  if (Array.isArray(product.bulkDiscounts) && product.bulkDiscounts.length > 0) {
    const sortedTiers = [...product.bulkDiscounts]
      .filter((t) => Number(t.minQty || 0) <= quantity)
      .sort((a, b) => Number(b.minQty || 0) - Number(a.minQty || 0));
    if (sortedTiers.length > 0 && Number.isFinite(Number(sortedTiers[0].price))) {
      basePrice = Number(sortedTiers[0].price);
    }
  }

  if (!Number.isFinite(basePrice) || basePrice < 0) {
    throw buildError('INVALID_INPUT', { message: 'Invalid authoritative product pricing.' });
  }

  return basePrice;
}

function isPrivateStoreMode(sellerData) {
  return String(sellerData?.storeMode || 'public').trim().toLowerCase() === 'private';
}

async function assertStorefrontBuyerAccess({ db, sellerData, buyerId, storeHandle }) {
  if (!isPrivateStoreMode(sellerData)) return;
  const normalizedHandle = String(storeHandle || '').trim().toLowerCase();
  const accessSnap = await db.collection('store_access_requests').doc(`${buyerId}_${normalizedHandle}`).get();
  const accessStatus = accessSnap.exists ? String(accessSnap.data()?.status || '').trim().toLowerCase() : '';
  if (accessStatus !== 'approved') {
    throw buildError('FORBIDDEN', {
      message: 'Store access approval is required before placing orders in this private store.',
    });
  }
}

/**
 * Authoritative storefront checkout: computes totals from Firestore product/seller records,
 * validates & decrements inventory atomically, and optionally allocates a UPI payment bucket.
 */
async function createStorefrontOrder({
  buyerId,
  catalogueId,
  storeHandle,
  items,
  paymentMethod = 'UPI',
  shippingAddress = null,
  customerName = '',
  customerPhone = '',
  customerEmail = '',
  redeemRewardId = null,
}) {
  const db = getDb();
  const admin = getAdmin();

  const normalizedHandle = String(storeHandle || '').trim().toLowerCase();
  if (!buyerId || !catalogueId || !normalizedHandle || !Array.isArray(items) || items.length === 0) {
    throw buildError('INVALID_INPUT', {
      message: 'buyerId, catalogueId, storeHandle, and non-empty items are required.',
    });
  }

  const catalogueSnap = await db.collection('catalogues').doc(catalogueId).get();
  if (!catalogueSnap.exists) {
    throw buildError('INVALID_INPUT', { message: 'Catalogue not found.' });
  }
  const catalogueData = catalogueSnap.data() || {};
  const sellerId = String(catalogueData.userId || '').trim();
  if (!sellerId) {
    throw buildError('INVALID_INPUT', { message: 'Catalogue has no owner.' });
  }

  const sellerSnap = await db.collection('users').doc(sellerId).get();
  const sellerData = sellerSnap.exists ? (sellerSnap.data() || {}) : {};
  await assertStorefrontBuyerAccess({
    db,
    sellerData,
    buyerId,
    storeHandle: normalizedHandle,
  });
  const inventoryTracking = sellerData.inventoryTracking !== false;
  const taxRate = Math.max(0, Number(sellerData.taxRate || 0));

  const txResult = await runWithRetry(() => db.runTransaction(async (tx) => {
    const lineItems = [];
    let subtotalPaise = 0;

    for (const reqItem of items) {
      const productId = String(reqItem.productId || reqItem.id || '').trim();
      const qty = Math.floor(Number(reqItem.quantity || 0));
      if (!productId || !Number.isFinite(qty) || qty <= 0) {
        throw buildError('INVALID_INPUT', { message: 'Each item requires productId and positive quantity.' });
      }

      const productRef = db.collection('products').doc(productId);
      // eslint-disable-next-line no-await-in-loop
      const productSnap = await tx.get(productRef);
      if (!productSnap.exists) {
        throw buildError('PRODUCT_NOT_FOUND', { message: `Product ${productId} not found.` });
      }

      const product = productSnap.data() || {};
      if (product.catalogueId && product.catalogueId !== catalogueId) {
        throw buildError('INVALID_INPUT', { message: `Product ${productId} does not belong to catalogue.` });
      }

      const unitPrice = resolveUnitPrice(product, qty, reqItem.selectedVariant || null);
      const lineTotalPaise = toPaise(unitPrice) * qty;
      subtotalPaise += lineTotalPaise;

      if (inventoryTracking) {
        const currentQty = Number(product.availableQuantity ?? -1);
        if (currentQty >= 0) {
          if (currentQty < qty) {
            throw buildError('INSUFFICIENT_STOCK', {
              message: `Insufficient stock for ${product.name || productId}.`,
            });
          }
          tx.update(productRef, {
            availableQuantity: currentQty - qty,
            updatedAt: admin.firestore.Timestamp.now(),
          });
        }
      }

      lineItems.push({
        productId,
        name: product.name || 'Item',
        quantity: qty,
        unitPrice,
        totalPrice: fromPaise(lineTotalPaise),
        selectedVariant: reqItem.selectedVariant || null,
        imageUrl: product.imageUrl || (Array.isArray(product.mediaUrls) ? product.mediaUrls[0] : null) || null,
      });
    }

    let discountPaise = 0;
    let pointsRedeemed = 0;
    const pointsDocId = `${buyerId}__${normalizedHandle}`;
    const pointsRef = db.collection('buyer_points').doc(pointsDocId);

    if (redeemRewardId) {
      const rewardRef = db.collection('users').doc(sellerId).collection('reward_items').doc(String(redeemRewardId));
      const [rewardSnap, pointsSnap] = await Promise.all([tx.get(rewardRef), tx.get(pointsRef)]);
      if (!rewardSnap.exists) {
        throw buildError('INVALID_INPUT', { message: 'Selected reward item not found.' });
      }
      const reward = rewardSnap.data() || {};
      const requiredPoints = Math.max(0, Number(reward.pointsRequired || 0));
      const availablePoints = pointsSnap.exists ? Number(pointsSnap.data()?.points || 0) : 0;
      if (availablePoints < requiredPoints) {
        throw buildError('INSUFFICIENT_POINTS');
      }

      const discountValue = Number(reward.discountValue || 0);
      if (reward.discountType === 'percentage') {
        discountPaise = Math.round((subtotalPaise * Math.min(100, Math.max(0, discountValue))) / 100);
      } else {
        discountPaise = Math.min(subtotalPaise, toPaise(Math.max(0, discountValue)));
      }
      pointsRedeemed = requiredPoints;

      tx.set(
        pointsRef,
        {
          buyerUid: buyerId,
          storeHandle: normalizedHandle,
          points: availablePoints - requiredPoints,
          updatedAt: admin.firestore.Timestamp.now(),
        },
        { merge: true }
      );
    }

    const taxablePaise = Math.max(0, subtotalPaise - discountPaise);
    const taxPaise = Math.round((taxablePaise * taxRate) / 100);
    const totalPaise = taxablePaise + taxPaise;
    const totalAmount = fromPaise(totalPaise);

    const nestedOrderRef = db.collection('catalogues').doc(catalogueId).collection('orders').doc();
    const now = admin.firestore.Timestamp.now();

    tx.set(nestedOrderRef, {
      orderId: nestedOrderRef.id,
      catalogueId,
      sellerId,
      storeHandle: normalizedHandle,
      userId: buyerId,
      buyerId,
      customerName: String(customerName || '').trim(),
      customerPhone: String(customerPhone || '').trim(),
      customerEmail: String(customerEmail || '').trim(),
      shippingAddress: shippingAddress || null,
      items: lineItems,
      subtotal: fromPaise(subtotalPaise),
      discountAmount: fromPaise(discountPaise),
      taxAmount: fromPaise(taxPaise),
      totalAmount,
      pointsRedeemed,
      redeemRewardId: redeemRewardId || null,
      paymentMethod: String(paymentMethod || 'UPI').toUpperCase(),
      status: 'pending',
      paymentStatus: String(paymentMethod || 'UPI').toUpperCase() === 'UPI' ? ORDER_STATUS.PENDING : 'COD',
      inventoryTracked: inventoryTracking,
      orderDate: now,
      createdAt: now,
      updatedAt: now,
    });

    return {
      nestedOrderId: nestedOrderRef.id,
      totalAmount,
      lineItems,
      pointsRedeemed,
    };
  }));

  let paymentDetails = null;
  if (String(paymentMethod || 'UPI').toUpperCase() === 'UPI' && txResult.totalAmount > 0) {
    try {
      paymentDetails = await createPaymentOrder({
        buyerId,
        orderAmount: txResult.totalAmount,
        storeHandle: normalizedHandle,
        nestedOrderId: txResult.nestedOrderId,
        catalogueId,
      });

      await db.collection('catalogues').doc(catalogueId).collection('orders').doc(txResult.nestedOrderId).update({
        paymentOrderId: paymentDetails.orderId,
        uniquePayableAmount: paymentDetails.uniquePayableAmount,
        updatedAt: admin.firestore.Timestamp.now(),
      });
    } catch (paymentErr) {
      // Roll back nested order & inventory if UPI allocation fails.
      await cancelStorefrontOrder({
        orderId: txResult.nestedOrderId,
        catalogueId,
        buyerId,
        reason: 'PAYMENT_ALLOCATION_FAILED',
      }).catch(() => {});
      throw paymentErr;
    }
  }

  // Non-blocking notifications & analytics
  notificationService.notifyNewOrder(
    txResult.nestedOrderId,
    catalogueId,
    txResult.totalAmount,
    customerName || 'Customer',
    normalizedHandle
  ).catch(() => {});

  analyticsService.trackOrder(normalizedHandle, {
    gmv: txResult.totalAmount,
    buyerEmail: customerEmail || '',
    buyerName: customerName || 'Customer',
    items: txResult.lineItems.map((i) => ({
      id: i.productId,
      name: i.name,
      qty: i.quantity,
      price: i.unitPrice,
    })),
  }).catch(() => {});

  return {
    nestedOrderId: txResult.nestedOrderId,
    catalogueId,
    totalAmount: txResult.totalAmount,
    payment: paymentDetails,
  };
}

async function cancelStorefrontOrder({ orderId, catalogueId, buyerId, reason = 'CANCELLED_BY_BUYER' }) {
  const db = getDb();
  const admin = getAdmin();

  if (!orderId || !catalogueId || !buyerId) {
    throw buildError('INVALID_INPUT', { message: 'orderId, catalogueId, and buyerId are required.' });
  }

  const orderRef = db.collection('catalogues').doc(catalogueId).collection('orders').doc(orderId);
  const txOutcome = await runWithRetry(() => db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) throw buildError('ORDER_NOT_FOUND');

    const order = snap.data() || {};
    if (order.buyerId !== buyerId && order.userId !== buyerId) {
      throw buildError('FORBIDDEN');
    }
    if (['cancelled', 'delivered', 'completed'].includes(String(order.status || '').toLowerCase())) {
      throw buildError('INVALID_INPUT', { message: 'Order can no longer be cancelled.' });
    }

    if (order.inventoryTracked && Array.isArray(order.items)) {
      for (const item of order.items) {
        if (!item.productId) continue;
        const pRef = db.collection('products').doc(item.productId);
        // eslint-disable-next-line no-await-in-loop
        const pSnap = await tx.get(pRef);
        if (pSnap.exists) {
          const curQty = Number(pSnap.data()?.availableQuantity ?? -1);
          if (curQty >= 0) {
            tx.update(pRef, {
              availableQuantity: curQty + Number(item.quantity || 0),
              updatedAt: admin.firestore.Timestamp.now(),
            });
          }
        }
      }
    }

    const pointsRedeemed = Number(order.pointsRedeemed || 0);
    if (pointsRedeemed > 0 && order.storeHandle) {
      const pointsRef = db.collection('buyer_points').doc(`${buyerId}__${String(order.storeHandle).toLowerCase()}`);
      const pointsSnap = await tx.get(pointsRef);
      const currentPoints = pointsSnap.exists ? Number(pointsSnap.data()?.points || 0) : 0;
      tx.set(
        pointsRef,
        {
          points: currentPoints + pointsRedeemed,
          updatedAt: admin.firestore.Timestamp.now(),
        },
        { merge: true }
      );
    }

    tx.update(orderRef, {
      status: 'cancelled',
      paymentStatus: ORDER_STATUS.CANCELLED_BY_BUYER,
      cancelReason: reason,
      cancelledAt: admin.firestore.Timestamp.now(),
      updatedAt: admin.firestore.Timestamp.now(),
    });

    return { paymentOrderId: order.paymentOrderId || null };
  }));

  if (txOutcome.paymentOrderId) {
    await cancelPendingOrder(txOutcome.paymentOrderId, buyerId).catch(() => {});
  }

  return { orderId, catalogueId, cancelled: true };
}

async function transitionRewardClaim({ claimId, action, sellerUid, storeHandle }) {
  const db = getDb();
  const admin = getAdmin();
  const normalizedAction = String(action || '').trim().toLowerCase();
  if (!['approve', 'reject'].includes(normalizedAction)) {
    throw buildError('INVALID_INPUT', { message: 'action must be approve or reject.' });
  }

  const claimRef = db.collection('reward_claim_requests').doc(claimId);
  return runWithRetry(() => db.runTransaction(async (tx) => {
    const snap = await tx.get(claimRef);
    if (!snap.exists) throw buildError('CLAIM_NOT_FOUND');

    const claim = snap.data() || {};
    if (String(claim.storeHandle || '').trim().toLowerCase() !== String(storeHandle || '').trim().toLowerCase()) {
      throw buildError('STORE_SCOPE_MISMATCH');
    }
    if (String(claim.status || '').toLowerCase() !== 'pending') {
      throw buildError('INVALID_INPUT', { message: 'Only pending reward claims can be transitioned.' });
    }

    const nextStatus = normalizedAction === 'approve' ? 'approved' : 'rejected';
    const pointsCost = Number(claim.pointsCost || claim.pointsUsed || 0);

    if (nextStatus === 'rejected' && pointsCost > 0 && claim.buyerUid) {
      const pointsRef = db.collection('buyer_points').doc(`${claim.buyerUid}__${String(storeHandle).toLowerCase()}`);
      const pointsSnap = await tx.get(pointsRef);
      const currentPoints = pointsSnap.exists ? Number(pointsSnap.data()?.points || 0) : 0;
      tx.set(
        pointsRef,
        {
          buyerUid: claim.buyerUid,
          storeHandle: String(storeHandle).toLowerCase(),
          points: currentPoints + pointsCost,
          updatedAt: admin.firestore.Timestamp.now(),
        },
        { merge: true }
      );
    }

    tx.update(claimRef, {
      status: nextStatus,
      reviewedBy: sellerUid,
      reviewedAt: admin.firestore.Timestamp.now(),
      updatedAt: admin.firestore.Timestamp.now(),
    });

    return { claimId, status: nextStatus };
  }));
}

module.exports = {
  areVariantsEqual,
  resolveUnitPrice,
  isPrivateStoreMode,
  assertStorefrontBuyerAccess,
  createStorefrontOrder,
  cancelStorefrontOrder,
  transitionRewardClaim,
};
