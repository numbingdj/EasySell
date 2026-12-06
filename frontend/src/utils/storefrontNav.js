export function formatStoreLabel(value = 'Store') {
  return String(value || 'Store')
    .replace(/\..*$/, '')
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
    .join(' ');
}

export function getStorefrontNavLinks(isStorefront) {
  if (!isStorefront) return [];
  return [
    { label: 'Collections', to: '/#store-collections' },
    { label: 'About', to: '/about-us' },
    { label: 'Contact', to: '/contact' },
  ];
}
