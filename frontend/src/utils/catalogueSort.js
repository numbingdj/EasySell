export const SORT_OPTION_LABELS = {
  featured: 'Featured',
  'title-asc': 'Name: A to Z',
  'title-desc': 'Name: Z to A',
  'price-asc': 'Price: Low to High',
  'price-desc': 'Price: High to Low',
};

/**
 * Resolve the primary sortable price for a catalogue item, matching ProductCard priority:
 * variant base price -> discounted price -> regular price.
 */
export const getEffectiveSortPrice = (product) => {
  if (!product) return null;
  const basePrice = Number(product.price) > 0 ? Number(product.price) : 0;
  const discountedPrice =
    Number(product.discountedPrice) > 0 && (basePrice === 0 || Number(product.discountedPrice) < basePrice)
      ? Number(product.discountedPrice)
      : null;
  const variantPrice =
    Number(product.variants?.[0]?.price) > 0 ? Number(product.variants[0].price) : null;

  const candidate = variantPrice || discountedPrice || basePrice;
  return candidate > 0 ? candidate : null;
};

/**
 * Return allowed sort options for the current viewer.
 * Price sort options are suppressed when pricing is gated for private catalogs.
 */
export const getAvailableSortOptions = (hasAccess = false) => {
  const base = [
    { value: 'featured', label: SORT_OPTION_LABELS.featured },
    { value: 'title-asc', label: SORT_OPTION_LABELS['title-asc'] },
    { value: 'title-desc', label: SORT_OPTION_LABELS['title-desc'] },
  ];

  if (hasAccess) {
    base.push(
      { value: 'price-asc', label: SORT_OPTION_LABELS['price-asc'] },
      { value: 'price-desc', label: SORT_OPTION_LABELS['price-desc'] }
    );
  }

  return base;
};

export const sortCatalogueProducts = (products = [], sortBy = 'featured', hasAccess = false) => {
  const list = Array.isArray(products) ? [...products] : [];

  if (!sortBy || sortBy === 'featured') {
    return list;
  }

  // Prevent inferring relative prices on private catalogs when the viewer is not approved
  if (!hasAccess && (sortBy === 'price-asc' || sortBy === 'price-desc')) {
    return list;
  }

  if (sortBy === 'title-asc' || sortBy === 'title-desc') {
    const dir = sortBy === 'title-asc' ? 1 : -1;
    return list.sort((a, b) =>
      String(a?.title || '').localeCompare(String(b?.title || ''), undefined, { sensitivity: 'base' }) * dir
    );
  }

  if (sortBy === 'price-asc' || sortBy === 'price-desc') {
    const dir = sortBy === 'price-asc' ? 1 : -1;
    return list.sort((a, b) => {
      const priceA = getEffectiveSortPrice(a);
      const priceB = getEffectiveSortPrice(b);
      if (priceA === null && priceB === null) return 0;
      if (priceA === null) return 1;
      if (priceB === null) return -1;
      if (priceA === priceB) {
        return String(a?.title || '').localeCompare(String(b?.title || ''), undefined, { sensitivity: 'base' });
      }
      return (priceA - priceB) * dir;
    });
  }

  return list;
};
