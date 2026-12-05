const { getMessaging } = require('./firebaseAdmin');

function sanitizeTopicSegment(storeHandle) {
  return String(storeHandle || '').trim().toLowerCase().replace(/[^a-z0-9-_.~%]/g, '');
}

async function notifyNewOrder(orderId, catalogueId, amount, customerName, storeHandle) {
  const safeHandle = sanitizeTopicSegment(storeHandle);
  const topicName = safeHandle ? `admin_orders_${safeHandle}` : 'admin_orders';
  const messaging = getMessaging();

  await messaging.send({
    notification: {
      title: 'New Order Received!',
      body: `Order #${orderId} from ${customerName} for ₹${amount}`,
    },
    data: {
      orderId: String(orderId || ''),
      catalogueId: String(catalogueId || ''),
      type: 'order',
      storeHandle: safeHandle,
    },
    topic: topicName,
  });
}

async function notifyNewUser(userName, userEmail, storeHandle) {
  const safeHandle = sanitizeTopicSegment(storeHandle);
  const topicName = safeHandle ? `admin_new_users_${safeHandle}` : 'admin_new_users';
  const messaging = getMessaging();

  await messaging.send({
    notification: {
      title: 'New User Registered',
      body: `${userName} just joined.`,
    },
    data: {
      email: String(userEmail || ''),
      type: 'user',
      storeHandle: safeHandle,
    },
    topic: topicName,
  });
}

async function notifyNewProductRequest(productName, buyerName, storeHandle) {
  const safeHandle = sanitizeTopicSegment(storeHandle);
  const topicName = safeHandle ? `admin_product_requests_${safeHandle}` : 'admin_product_requests';
  const messaging = getMessaging();

  await messaging.send({
    notification: {
      title: 'New Product Request!',
      body: `${buyerName} requested: ${productName}`,
    },
    data: {
      productName: String(productName || ''),
      buyerName: String(buyerName || ''),
      type: 'product_request',
      storeHandle: safeHandle,
    },
    topic: topicName,
  });
}

module.exports = { notifyNewOrder, notifyNewUser, notifyNewProductRequest };
