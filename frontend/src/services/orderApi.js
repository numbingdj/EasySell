import axios from 'axios';
import { API_BASE_URL } from '../config';

async function authHeaders(currentUser) {
  if (!currentUser) {
    throw new Error('Please sign in to continue.');
  }
  const token = await currentUser.getIdToken();
  return { Authorization: `Bearer ${token}` };
}

export async function placeStorefrontOrder(currentUser, payload) {
  const headers = await authHeaders(currentUser);
  const { data } = await axios.post(`${API_BASE_URL}/api/orders`, payload, { headers });
  return data?.data || null;
}

export async function cancelStorefrontOrder(currentUser, orderId, catalogueId) {
  const headers = await authHeaders(currentUser);
  const { data } = await axios.post(
    `${API_BASE_URL}/api/orders/${orderId}/cancel`,
    { catalogueId },
    { headers }
  );
  return data?.data || null;
}
