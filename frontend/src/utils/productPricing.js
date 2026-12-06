import { FiCheckCircle, FiClock, FiXCircle } from 'react-icons/fi';

/**
 * Matches a variant object against selected option key-value pairs.
 */
export function findMatchingVariant(product, selectedOptions) {
  if (
    !product?.hasVariants
    || !product?.variantOptions
    || !selectedOptions
    || Object.keys(selectedOptions).length !== Object.keys(product.variantOptions).length
  ) {
    return null;
  }

  return (
    product.variants?.find((variant) =>
      Object.entries(selectedOptions).every(([key, value]) => variant?.options?.[key] === value)
    ) || 'unavailable'
  );
}

/**
 * Computes optional priceModifier delta when previewing an option selection.
 */
export function getVariantOptionPriceDiff(product, selectedOptions, optionName, value) {
  if (!product?.variants) return null;
  const tempOptions = { ...(selectedOptions || {}), [optionName]: value };
  const requiredKeys = Object.keys(product.variantOptions || {});
  const potentialVariant = product.variants.find((v) =>
    requiredKeys.every((key) => v?.options?.[key] === tempOptions[key])
  );
  if (potentialVariant && potentialVariant.priceModifier !== 0) {
    return potentialVariant.priceModifier;
  }
  return null;
}

/**
 * Resolves effective product stock status, MOQ, max qty, tax breakdown, and button metadata.
 */
export function resolveProductDisplayState({ product, selectedVariant, inventoryTracking }) {
  if (!product) return {};

  const isVariantSelected = Boolean(
    product.hasVariants && selectedVariant && selectedVariant !== 'unavailable'
  );
  const inventoryOff = inventoryTracking === false;
  const allowBackorder = inventoryOff ? false : product.allowBackorders === true;

  const variantQty = isVariantSelected ? selectedVariant.quantity : undefined;
  const productQty = product.availableQuantity;
  const relevantQty = isVariantSelected ? variantQty : productQty;
  const isUnlimitedStock = relevantQty === -1;

  let effectiveInStock = false;
  if (isUnlimitedStock) {
    effectiveInStock = true;
  } else {
    const variantFlag = isVariantSelected ? selectedVariant.inStock : undefined;
    effectiveInStock = variantFlag !== undefined ? variantFlag : product.inStock === true;
  }

  const availableQty = isUnlimitedStock ? Infinity : (relevantQty || 0);
  const minQty = product.minOrderQty > 0 ? product.minOrderQty : 1;
  const canMeetMOQ = inventoryOff || allowBackorder || isUnlimitedStock || availableQty >= minQty;

  if (!canMeetMOQ) {
    effectiveInStock = false;
  }

  let stockStatus;
  let stockColor;
  let stockIcon;
  let buttonText;
  let buttonColorScheme;

  if (inventoryOff || effectiveInStock) {
    stockStatus = 'In stock';
    stockColor = 'green';
    stockIcon = FiCheckCircle;
    buttonText = 'Add to cart';
    buttonColorScheme = 'accent';
  } else if (allowBackorder) {
    stockStatus = 'Available for pre-order';
    stockColor = 'orange';
    stockIcon = FiClock;
    buttonText = 'Pre-order';
    buttonColorScheme = 'orange';
  } else {
    stockStatus = !canMeetMOQ && availableQty > 0
      ? `Min order ${minQty} (${availableQty} available)`
      : 'Out of stock';
    stockColor = 'red';
    stockIcon = FiXCircle;
    buttonText = 'Out of stock';
    buttonColorScheme = 'gray';
  }

  const basePrice = product.price > 0 ? product.price : 0;
  const discountedPriceValue =
    product.discountedPrice > 0 && product.discountedPrice < basePrice ? product.discountedPrice : null;
  const priceBeforeVariant = discountedPriceValue ?? basePrice;
  const priceModifier = isVariantSelected ? selectedVariant.priceModifier || 0 : 0;

  const effectivePricePreTax = priceBeforeVariant + priceModifier;
  const taxRatePercent = product.taxRate || 0;
  const taxRateDecimal = taxRatePercent / 100;
  const taxAmount = effectivePricePreTax * taxRateDecimal;
  const finalPriceWithTax = effectivePricePreTax + taxAmount;

  const originalPriceWithTax = (basePrice + priceModifier) * (1 + taxRateDecimal);
  const showStrikeThrough = discountedPriceValue !== null;

  const isAddToCartDisabled = inventoryOff
    ? (product.hasVariants && !isVariantSelected)
    : ((product.hasVariants && !isVariantSelected) || (!effectiveInStock && !allowBackorder));

  const maxQty = inventoryOff
    ? undefined
    : ((isUnlimitedStock || allowBackorder) ? undefined : (availableQty < minQty ? minQty : availableQty));

  return {
    finalPriceWithTax,
    effectivePricePreTax,
    taxAmount,
    taxRatePercent,
    originalPriceWithTax,
    showStrikeThrough,
    stockStatus,
    stockColor,
    stockIcon,
    buttonText,
    buttonColorScheme,
    isAddToCartDisabled,
    minQty,
    maxQty,
    availableQty,
    isUnlimitedStock,
    isBackorder: !inventoryOff && !effectiveInStock && allowBackorder,
    inventoryOff,
  };
}
