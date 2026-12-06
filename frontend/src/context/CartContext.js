import React, { createContext, useContext, useState, useEffect, useMemo, useRef } from 'react';
import { doc, getDoc } from 'firebase/firestore';
import { db } from '../firebase';
import { useAuth } from './AuthContext';
import { canViewStorePricing } from '../utils/storeAccess';

const CartContext = createContext();

export const useCart = () => useContext(CartContext);

const getEffectivePricePerUnit = (baseOrDiscountedPrice, bulkDiscounts, quantity) => {
  const priceInput = Number(baseOrDiscountedPrice) || 0;
  const qtyInput = Number(quantity) || 0;
  let effectivePrice = priceInput;
  if (Array.isArray(bulkDiscounts) && bulkDiscounts.length > 0) {
    const sortedDiscounts = [...bulkDiscounts]
      .filter((d) => typeof d.startQty === 'number' && typeof d.pricePerUnit === 'number')
      .sort((a, b) => b.startQty - a.startQty);
    for (const discount of sortedDiscounts) {
      if (qtyInput >= discount.startQty) {
        if (discount.endQty && qtyInput > discount.endQty) continue;
        effectivePrice = Number(discount.pricePerUnit) || 0;
        break;
      }
    }
  }
  return effectivePrice;
};

const calculateItemPriceDetails = (item) => {
  if (!item || !item.productData || typeof item.quantity !== 'number') {
    return {
      baseUnitPrice: 0,
      discountAmountUnit: 0,
      bulkDiscountAmountUnit: 0,
      variantModifierUnit: 0,
      effectiveUnitPricePreTax: 0,
      taxAmountUnit: 0,
      finalUnitPriceWithTax: 0,
      lineItemSubtotal: 0,
      lineItemTax: 0,
      lineItemTotal: 0,
    };
  }
  const { productData, quantity, variant } = item;
  const taxRateDecimal = (Number(productData.taxRate) || 0) / 100;
  const baseUnitPrice = Number(productData.price) || 0;
  const discountedUnitPriceValue =
    Number(productData.discountedPrice) > 0 && Number(productData.discountedPrice) < baseUnitPrice
      ? Number(productData.discountedPrice)
      : null;
  const priceBeforeBulk = discountedUnitPriceValue ?? baseUnitPrice;
  const discountAmountUnit = discountedUnitPriceValue ? baseUnitPrice - discountedUnitPriceValue : 0;
  const effectiveUnitPriceAfterBulk = getEffectivePricePerUnit(priceBeforeBulk, productData.bulkDiscounts, quantity);
  const bulkDiscountAmountUnit = priceBeforeBulk - effectiveUnitPriceAfterBulk;
  const variantModifierUnit = variant ? Number(variant.priceModifier) || 0 : 0;
  const effectiveUnitPricePreTax = effectiveUnitPriceAfterBulk + variantModifierUnit;
  const taxAmountUnit = effectiveUnitPricePreTax * taxRateDecimal;
  const finalUnitPriceWithTax = effectiveUnitPricePreTax + taxAmountUnit;
  const lineItemSubtotal = effectiveUnitPricePreTax * quantity;
  const lineItemTax = taxAmountUnit * quantity;
  const lineItemTotal = finalUnitPriceWithTax * quantity;
  return {
    baseUnitPrice,
    discountAmountUnit,
    bulkDiscountAmountUnit,
    variantModifierUnit,
    effectiveUnitPricePreTax,
    taxAmountUnit,
    finalUnitPriceWithTax,
    lineItemSubtotal,
    lineItemTax,
    lineItemTotal,
  };
};

export const CartProvider = ({ children }) => {
  const { currentUser, userData, storeConfig, storeConfigLoaded, effectiveStoreHandle } = useAuth();
  const [cartItems, setCartItems] = useState([]);
  const [billingMode, setBillingMode] = useState('withBill');
  const [loadingProductData, setLoadingProductData] = useState(false);
  const [catalogueSellerCache, setCatalogueSellerCache] = useState({});
  const loadedStorageKeyRef = useRef(null);

  const storageKey = useMemo(() => {
    if (!currentUser?.uid) return null;
    const storeScope = effectiveStoreHandle || 'default';
    return `cart_${storeScope}_${currentUser.uid}`;
  }, [currentUser?.uid, effectiveStoreHandle]);

  // --- 1. LOAD CART ON LOGIN / STORE CHANGE ---
  useEffect(() => {
    if (!storageKey) {
      loadedStorageKeyRef.current = null;
      setCartItems([]);
      return;
    }

    try {
      const localData = localStorage.getItem(storageKey);
      const parsedData = localData ? JSON.parse(localData) : [];
      setCartItems(Array.isArray(parsedData) ? parsedData : []);
    } catch (error) {
      console.error('Error loading user cart:', error);
      setCartItems([]);
    } finally {
      loadedStorageKeyRef.current = storageKey;
    }
  }, [storageKey]);

  // --- 2. SAVE CART ONLY AFTER THAT EXACT KEY WAS LOADED ---
  useEffect(() => {
    if (!storageKey || loadedStorageKeyRef.current !== storageKey) return;
    try {
      const itemsToStore = cartItems.map(({ priceDetails, ...rest }) => rest);
      localStorage.setItem(storageKey, JSON.stringify(itemsToStore));
    } catch (error) {
      console.error('Error saving user cart:', error);
    }
  }, [cartItems, storageKey]);

  const cartWithPriceDetails = useMemo(
    () =>
      cartItems.map((item) => ({
        ...item,
        priceDetails: calculateItemPriceDetails(item),
      })),
    [cartItems]
  );

  const cartTotals = useMemo(() => {
    let subtotal = 0;
    let totalTax = 0;
    let grandTotal = 0;
    let totalItems = 0;

    cartWithPriceDetails.forEach((item) => {
      subtotal += item.priceDetails.lineItemSubtotal;
      totalTax += item.priceDetails.lineItemTax;
      grandTotal += item.priceDetails.lineItemTotal;
      totalItems += item.quantity;
    });

    return { subtotal, totalTax, grandTotal, itemCount: totalItems };
  }, [cartWithPriceDetails]);

  const addToCart = async (product, quantity, selectedVariant = null) => {
    if (!currentUser) return false;
    if (!canViewStorePricing({ storeConfig, storeConfigLoaded, currentUser, userData })) {
      return false;
    }

    const validQuantity = Math.max(1, Number(quantity) || 1);
    setLoadingProductData(true);
    let fetchedSellerId = null;

    try {
      let productData = product;
      if (typeof productData.price !== 'number' || typeof productData.taxRate !== 'number' || !productData.catalogueId) {
        const productSnap = await getDoc(doc(db, 'products', product.id));
        if (!productSnap.exists()) {
          throw new Error(`Product data not found: ${product.id}`);
        }
        productData = { id: productSnap.id, ...productSnap.data() };
      }

      const currentCatalogueId = productData.catalogueId;
      if (currentCatalogueId && !catalogueSellerCache[currentCatalogueId]) {
        const catalogueSnap = await getDoc(doc(db, 'catalogues', currentCatalogueId));
        if (catalogueSnap.exists()) {
          fetchedSellerId = catalogueSnap.data()?.userId;
          if (fetchedSellerId) {
            setCatalogueSellerCache((prev) => ({ ...prev, [currentCatalogueId]: fetchedSellerId }));
          }
        }
      } else if (currentCatalogueId) {
        fetchedSellerId = catalogueSellerCache[currentCatalogueId];
      }

      setCartItems((prevItems) => {
        const currentItems = Array.isArray(prevItems) ? prevItems : [];

        // Keep cart scoped to a single catalogue so checkout totals/seller match cleanly
        const existingCatalogueId = currentItems[0]?.productData?.catalogueId;
        const baseItems =
          existingCatalogueId && currentCatalogueId && existingCatalogueId !== currentCatalogueId
            ? []
            : currentItems;

        const cartId = selectedVariant
          ? `${productData.id}-${Object.keys(selectedVariant.options || {})
              .sort()
              .map((k) => `${k}:${selectedVariant.options[k]}`)
              .join('-')}`
          : productData.id;

        const existingItemIndex = baseItems.findIndex((item) => item.cartId === cartId);

        const essentialProductData = {
          price: productData.price,
          discountedPrice: productData.discountedPrice,
          bulkDiscounts: productData.bulkDiscounts || null,
          taxRate: productData.taxRate || 0,
          priceUnit: productData.priceUnit || null,
          minOrderQty: productData.minOrderQty || 1,
          catalogueId: currentCatalogueId,
          sellerId: fetchedSellerId || catalogueSellerCache[currentCatalogueId] || null,
          availableQuantity: productData.availableQuantity ?? -1,
          allowBackorders: productData.allowBackorders || false,
          inStock: productData.inStock !== false,
        };

        const inventoryOn = storeConfig?.inventoryTracking !== false;
        const maxStock = selectedVariant?.quantity !== undefined ? selectedVariant.quantity : productData.availableQuantity;
        const minQty = productData.minOrderQty || 1;
        const enforceStock = inventoryOn && typeof maxStock === 'number' && maxStock > -1 && !productData.allowBackorders;

        if (existingItemIndex > -1) {
          const updatedItems = [...baseItems];
          let newTotalQty = updatedItems[existingItemIndex].quantity + validQuantity;
          if (enforceStock) {
            if (maxStock < minQty) return baseItems;
            newTotalQty = Math.min(newTotalQty, maxStock);
          }
          updatedItems[existingItemIndex] = {
            ...updatedItems[existingItemIndex],
            quantity: newTotalQty,
            productData: essentialProductData,
          };
          return updatedItems;
        }

        let initialQty = validQuantity;
        if (enforceStock) {
          if (maxStock < minQty) return baseItems;
          initialQty = Math.min(initialQty, maxStock);
        }

        const newItem = {
          cartId,
          productId: productData.id,
          title: productData.title,
          quantity: initialQty,
          productData: essentialProductData,
          imageUrl: selectedVariant?.imageUrl || productData.media?.find((m) => m.type === 'image')?.url || null,
          variant: selectedVariant
            ? {
                options: selectedVariant.options,
                priceModifier: selectedVariant.priceModifier,
                skuOverride: selectedVariant.skuOverride,
                imageUrl: selectedVariant.imageUrl,
              }
            : null,
        };
        return [...baseItems, newItem];
      });
    } catch (error) {
      console.error('Error adding item to cart:', error);
    } finally {
      setLoadingProductData(false);
    }
  };

  const removeFromCart = (cartId) => {
    setCartItems((prevItems) => (Array.isArray(prevItems) ? prevItems.filter((item) => item.cartId !== cartId) : []));
  };

  const updateQuantity = (cartId, quantity) => {
    const newQuantityRaw = Number(quantity);
    if (Number.isNaN(newQuantityRaw)) return;

    setCartItems((prevItems) => {
      const currentItems = Array.isArray(prevItems) ? prevItems : [];
      const itemIndex = currentItems.findIndex((item) => item.cartId === cartId);
      if (itemIndex === -1) return currentItems;

      const currentItem = currentItems[itemIndex];
      const minQty = currentItem.productData?.minOrderQty || 1;
      let newQuantity = Math.max(minQty, newQuantityRaw);

      const inventoryOn = storeConfig?.inventoryTracking !== false;
      const maxStock = currentItem.productData?.availableQuantity;
      if (inventoryOn && typeof maxStock === 'number' && maxStock > -1 && !currentItem.productData?.allowBackorders) {
        if (maxStock < minQty) {
          return currentItems.filter((item) => item.cartId !== cartId);
        }
        newQuantity = Math.min(newQuantity, maxStock);
      }

      if (newQuantityRaw <= 0 && minQty <= 1) {
        return currentItems.filter((item) => item.cartId !== cartId);
      }
      if (currentItem.quantity === newQuantity) return currentItems;

      const updatedItems = [...currentItems];
      updatedItems[itemIndex] = { ...currentItem, quantity: newQuantity };
      return updatedItems;
    });
  };

  const clearCart = () => {
    setCartItems([]);
    if (storageKey) {
      localStorage.removeItem(storageKey);
    }
  };

  const value = {
    cartItems: cartWithPriceDetails,
    cartSubtotal: cartTotals.subtotal,
    cartTotalTax: cartTotals.totalTax,
    cartGrandTotal: cartTotals.grandTotal,
    itemCount: cartTotals.itemCount,
    billingMode,
    setBillingMode,
    addToCart,
    removeFromCart,
    updateQuantity,
    clearCart,
    loadingProductData,
  };

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
};
