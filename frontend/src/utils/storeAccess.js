export const isStorePublic = (storeConfig) => (
  String(storeConfig?.storeMode || '').trim().toLowerCase() === 'public'
);

export const isApprovedBuyer = ({ currentUser, userData }) => (
  Boolean(currentUser && userData?.status === 'approved')
);

/**
 * Returns true only when store configuration has loaded and either the store is
 * explicitly public or the authenticated buyer has been approved by the seller.
 * Fails closed whenever storeConfig is missing or unloaded so prices never flash.
 */
export const canViewStorePricing = ({
  storeConfig,
  storeConfigLoaded = true,
  currentUser = null,
  userData = null,
}) => {
  if (!storeConfigLoaded || !storeConfig) return false;
  if (isStorePublic(storeConfig)) return true;
  return isApprovedBuyer({ currentUser, userData });
};

export const getPrivateAccessLabel = ({ currentUser = null, userData = null }) => {
  if (!currentUser) return 'Sign in to view price';
  if (userData?.status === 'pending') return 'Approval pending';
  if (userData?.status === 'rejected') return 'Access denied';
  return 'Request access for price';
};
