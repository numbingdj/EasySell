import { ROOT_DOMAIN } from '../config';

export const resolveStoreContext = (
  hostname = window.location.hostname,
  search = window.location.search
) => {
  const host = String(hostname || '').trim().toLowerCase();
  const params = new URLSearchParams(search || '');
  const queryStoreOverride = String(params.get('store') || '').trim().toLowerCase();
  const isLocalHost = host === 'localhost' || host === '127.0.0.1' || host.endsWith('.localhost');
  const isVercelPreview = host.endsWith('.vercel.app');

  if ((isLocalHost || isVercelPreview) && queryStoreOverride) {
    return { type: 'subdomain', handle: queryStoreOverride };
  }

  const parts = host.split('.').filter(Boolean);

  // Local development subdomain: handle.localhost
  if (host.endsWith('.localhost') && parts.length >= 2 && parts[0] !== 'www') {
    return { type: 'subdomain', handle: parts[0] };
  }

  if (isLocalHost || isVercelPreview) {
    return { type: 'main' };
  }

  // Production subdomain: <handle>.<ROOT_DOMAIN>
  const rootParts = ROOT_DOMAIN.split('.').filter(Boolean);
  if (host === ROOT_DOMAIN || host === `www.${ROOT_DOMAIN}`) {
    return { type: 'main' };
  }

  if (parts.length > rootParts.length && host.endsWith(`.${ROOT_DOMAIN}`)) {
    const handle = parts.slice(0, parts.length - rootParts.length).join('.');
    if (handle && handle !== 'www') {
      return { type: 'subdomain', handle };
    }
    return { type: 'main' };
  }

  if (host) {
    return { type: 'customDomain', domain: host };
  }

  return { type: 'main' };
};
