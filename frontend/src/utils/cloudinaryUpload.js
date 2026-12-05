import axios from 'axios';
import { API_BASE_URL, CLOUDINARY_CLOUD_NAME, CLOUDINARY_UPLOAD_PRESET } from '../config';

/**
 * Uploads an image using backend-signed Cloudinary credentials when authenticated,
 * falling back to configured environment preset when unauthenticated.
 */
export async function uploadImageToCloudinary(
  file,
  { currentUser = null, folder = 'vyparsetu/proofs' } = {}
) {
  if (currentUser) {
    const token = await currentUser.getIdToken();
    const { data } = await axios.post(
      `${API_BASE_URL}/api/media/upload-signature`,
      { folder },
      { headers: { Authorization: `Bearer ${token}` } }
    );
    const sig = data?.data;
    if (!sig?.signature || !sig?.uploadUrl) {
      throw new Error('Failed to obtain signed upload parameters.');
    }

    const formData = new FormData();
    formData.append('file', file);
    formData.append('api_key', sig.apiKey);
    formData.append('timestamp', String(sig.timestamp));
    formData.append('signature', sig.signature);
    formData.append('folder', sig.folder);
    formData.append('public_id', sig.publicId);

    const res = await fetch(sig.uploadUrl, { method: 'POST', body: formData });
    const json = await res.json();
    if (json.secure_url) return json.secure_url;
    throw new Error(json.error?.message || 'Signed image upload failed');
  }

  if (!CLOUDINARY_CLOUD_NAME || !CLOUDINARY_UPLOAD_PRESET) {
    throw new Error('Cloudinary upload configuration is missing.');
  }

  const formData = new FormData();
  formData.append('file', file);
  formData.append('upload_preset', CLOUDINARY_UPLOAD_PRESET);

  const res = await fetch(
    `https://api.cloudinary.com/v1_1/${CLOUDINARY_CLOUD_NAME}/image/upload`,
    { method: 'POST', body: formData }
  );
  const json = await res.json();
  if (json.secure_url) return json.secure_url;
  throw new Error(json.error?.message || 'Image upload failed');
}
