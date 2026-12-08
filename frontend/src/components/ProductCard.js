import React from 'react';
import { Link as RouterLink, useLocation } from 'react-router-dom';
import {
  Box,
  Image,
  Text,
  VStack,
  useColorModeValue,
  Flex,
  Badge,
  Icon,
} from '@chakra-ui/react';
import { FiLock, FiShoppingCart } from 'react-icons/fi';
import { useCart } from '../context/CartContext';
import { useAuth } from '../context/AuthContext';
import { canViewStorePricing, getPrivateAccessLabel } from '../utils/storeAccess';
import { PRODUCT_FALLBACK_IMAGE } from '../utils/mediaFallback';

const ProductCard = ({ product }) => {
  const location = useLocation();
  const { storeConfig, storeConfigLoaded, currentUser, userData } = useAuth();
  const { billingMode } = useCart();

  const hasAccess = canViewStorePricing({
    storeConfig,
    storeConfigLoaded,
    currentUser,
    userData,
  });
  const privateAccessLabel = getPrivateAccessLabel({ currentUser, userData });

  const catalogueId = product.catalogueId || location.pathname.split('/catalogue/')?.[1] || '';
  const productRoute = catalogueId ? `/product/${catalogueId}/${product.id}` : `/product/${product.id}`;

  const bg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const borderHover = useColorModeValue('#94A3B8', '#4B5563');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const priceColor = useColorModeValue('#111827', '#F9FAFB');
  const originalPriceColor = useColorModeValue('#9CA3AF', '#6B7280');
  const imageBg = useColorModeValue('#F1F5F9', '#14171D');

  const taxMultiplier = billingMode === 'withoutBill' ? 1 : (1 + (product.taxRate || 0) / 100);
  const basePricePreTax = product.price > 0 ? product.price : 0;
  const discountedPricePreTax =
    product.discountedPrice > 0 && product.discountedPrice < basePricePreTax
      ? product.discountedPrice
      : null;
  const variantPricePreTax = product.variants?.[0]?.price;

  const basePrice = Math.round(basePricePreTax * taxMultiplier);
  const discountedPrice = discountedPricePreTax ? Math.round(discountedPricePreTax * taxMultiplier) : null;
  const variantPrice = variantPricePreTax ? Math.round(variantPricePreTax * taxMultiplier) : null;

  const displayPrice = variantPrice || discountedPrice || basePrice;
  const originalPrice = discountedPrice ? basePrice : null;
  const discountPercent = discountedPricePreTax
    ? Math.round(((basePricePreTax - discountedPricePreTax) / basePricePreTax) * 100)
    : null;

  const inventoryOn = storeConfig?.inventoryTracking !== false;
  const allowBackorders = product.allowBackorders === true;
  let isOutOfStock = false;
  let isLowStock = false;

  if (inventoryOn) {
    const minQty = product.minOrderQty > 0 ? product.minOrderQty : 1;

    if (product.variants && product.variants.length > 0) {
      const anyInStock = product.variants.some(
        (v) => v.inStock === true || v.quantity >= minQty || v.quantity === -1
      );
      isOutOfStock = !anyInStock && !allowBackorders;
      if (!isOutOfStock) {
        const finiteVariants = product.variants.filter((v) => v.quantity !== -1 && v.quantity >= minQty);
        if (finiteVariants.length > 0) {
          const maxQty = Math.max(...finiteVariants.map((v) => v.quantity));
          if (maxQty <= 5) isLowStock = true;
        }
      }
    } else {
      const isUnlimited = product.availableQuantity === -1;
      const effectiveQty = isUnlimited ? Infinity : (product.availableQuantity || 0);
      const canMeetMOQ = isUnlimited || product.inStock === true || effectiveQty >= minQty;

      isOutOfStock = !canMeetMOQ && !allowBackorders;

      if (!isOutOfStock && !isUnlimited && effectiveQty >= minQty && effectiveQty <= 5) {
        isLowStock = true;
      }
    }
  }

  return (
    <Box
      as={RouterLink}
      to={productRoute}
      display="flex"
      flexDirection="column"
      bg={bg}
      borderWidth="1px"
      borderColor={borderColor}
      borderRadius="12px"
      overflow="hidden"
      _hover={{ borderColor: borderHover, shadow: 'cardHover' }}
      _focusVisible={{ outline: '2px solid', outlineColor: 'accent.600', outlineOffset: '2px' }}
      transition="border-color 0.16s ease, box-shadow 0.16s ease"
      role="group"
      position="relative"
    >
      <Box position="relative" overflow="hidden" bg={imageBg} w="full" h="0" pb="100%">
        <Image
          src={
            product.media?.find((m) => m.type === 'image')?.url
            || product.media?.[0]?.url
            || product.imageUrl
            || product.images?.[0]
          }
          alt={product.title || 'Product image'}
          w="full"
          h="full"
          objectFit="cover"
          objectPosition="center"
          position="absolute"
          top="0"
          left="0"
          fallbackSrc={PRODUCT_FALLBACK_IMAGE}
          transition="transform 0.3s ease"
          _groupHover={{ transform: 'scale(1.03)' }}
          loading="lazy"
          decoding="async"
        />

        <Flex position="absolute" top={2.5} left={2.5} direction="column" gap={1.5} alignItems="flex-start" zIndex={2}>
          {hasAccess && discountPercent && (
            <Badge bg="#DC2626" color="white" fontSize="11px" fontWeight="700" px={2} py={0.5} borderRadius="6px">
              {discountPercent}% off
            </Badge>
          )}
          {isLowStock && (
            <Badge bg="#D97706" color="white" fontSize="11px" fontWeight="700" px={2} py={0.5} borderRadius="6px">
              Low stock
            </Badge>
          )}
        </Flex>

        {isOutOfStock && (
          <Flex
            position="absolute"
            inset="0"
            bg="blackAlpha.600"
            align="center"
            justify="center"
            zIndex={2}
          >
            <Badge bg="white" color="#111827" fontSize="xs" fontWeight="700" px={3} py={1} borderRadius="6px">
              Out of stock
            </Badge>
          </Flex>
        )}

        {hasAccess && !isOutOfStock && (
          <Flex
            position="absolute"
            bottom={2.5}
            right={2.5}
            w={8}
            h={8}
            bg="accent.600"
            borderRadius="8px"
            align="center"
            justify="center"
            color="white"
            opacity={0}
            _groupHover={{ opacity: 1 }}
            transition="opacity 0.16s ease"
          >
            <Icon as={FiShoppingCart} boxSize={3.5} />
          </Flex>
        )}
      </Box>

      <VStack align="stretch" p={3.5} spacing={1.5} flex="1" justify="space-between">
        <Box>
          {product.category && (
            <Text fontSize="xs" fontWeight="500" color={mutedColor} noOfLines={1}>
              {product.category}
            </Text>
          )}
          <Text
            fontWeight="600"
            fontSize="sm"
            noOfLines={2}
            color={textColor}
            lineHeight="1.4"
            mt={product.category ? 0.5 : 0}
          >
            {product.title}
          </Text>
        </Box>

        {hasAccess ? (
          <Flex align="baseline" gap={2} pt={1} className="tabular-nums">
            <Text fontWeight="700" fontSize="md" color={priceColor}>
              ₹{displayPrice.toLocaleString('en-IN')}
            </Text>
            {originalPrice && (
              <Text fontSize="xs" color={originalPriceColor} textDecoration="line-through">
                ₹{originalPrice.toLocaleString('en-IN')}
              </Text>
            )}
          </Flex>
        ) : (
          <Flex align="center" gap={1.5} pt={1} color={mutedColor}>
            <Icon as={FiLock} boxSize={3.5} flexShrink={0} />
            <Text fontSize="xs" fontWeight="600" noOfLines={1}>
              {privateAccessLabel}
            </Text>
          </Flex>
        )}
      </VStack>
    </Box>
  );
};

export default ProductCard;
