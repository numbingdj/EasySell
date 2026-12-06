import React, { useState, useEffect, useMemo } from 'react';
import { useParams, useNavigate, useLocation, Link as RouterLink } from 'react-router-dom';
import { doc, getDoc } from 'firebase/firestore';
import { db } from '../firebase';
import {
  Box,
  Container,
  Flex,
  Image,
  Heading,
  Text,
  Button,
  VStack,
  HStack,
  useToast,
  SimpleGrid,
  AspectRatio,
  Input,
  Divider,
  Center,
  Icon,
  Table,
  Thead,
  Tbody,
  Tr,
  Th,
  Td,
  TableContainer,
  Badge,
  Alert,
  AlertIcon,
  useColorModeValue,
  Skeleton,
  Modal,
  ModalOverlay,
  ModalContent,
  ModalBody,
  ModalCloseButton,
  useDisclosure,
  IconButton,
  Link,
} from '@chakra-ui/react';
import {
  FiPlayCircle,
  FiShoppingCart,
  FiCheckCircle,
  FiXCircle,
  FiClock,
  FiLock,
  FiMaximize2,
  FiMinus,
  FiPlus,
  FiArrowLeft,
} from 'react-icons/fi';

import { useCart } from '../context/CartContext';
import { useAuth } from '../context/AuthContext';
import { canViewStorePricing, isStorePublic } from '../utils/storeAccess';
import SpinnerComponent from '../components/Spinner';
import SeoHead from '../components/SeoHead';
import { buildProductJsonLd } from '../utils/seo';
import { PRODUCT_FALLBACK_IMAGE } from '../utils/mediaFallback';

const formatCurrency = (amount) => `₹${(amount || 0).toFixed(2)}`;

const ProductDetailPage = () => {
  const { productId, catalogueId } = useParams();
  const { addToCart } = useCart();
  const { currentUser, userData, storeConfig, storeConfigLoaded, effectiveStoreHandle } = useAuth();
  const storeTitle = storeConfig?.businessName || storeConfig?.storeName || effectiveStoreHandle || 'EasySell';
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();

  const [product, setProduct] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [quantity, setQuantity] = useState(1);
  const [selectedOptions, setSelectedOptions] = useState({});
  const [selectedVariant, setSelectedVariant] = useState(null);
  const { isOpen, onOpen, onClose } = useDisclosure();
  const [activeMedia, setActiveMedia] = useState(null);

  const isPublicStore = isStorePublic(storeConfig);
  const hasAccess = canViewStorePricing({
    storeConfig,
    storeConfigLoaded,
    currentUser,
    userData,
  });

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textPrimary = useColorModeValue('#111827', '#F3F4F6');
  const textSecondary = useColorModeValue('#374151', '#D1D5DB');
  const textMuted = useColorModeValue('#4B5563', '#9CA3AF');
  const alternateRowBg = useColorModeValue('#F8FAFC', '#14171D');
  const imageBg = useColorModeValue('#F1F5F9', '#14171D');
  const hoverBg = useColorModeValue('#F1F5F9', '#222731');
  const quantityInputBgActive = useColorModeValue('#F1F5F9', '#222731');
  const selectedVariantBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const selectedVariantColor = useColorModeValue('#1D4ED8', '#93C5FD');

  useEffect(() => {
    const fetchProduct = async () => {
      setLoading(true);
      setError(null);
      try {
        const productRef = doc(db, 'products', productId);
        const productSnap = await getDoc(productRef);
        if (productSnap.exists()) {
          const productData = { id: productSnap.id, ...productSnap.data() };
          setProduct(productData);
          if (productData.minOrderQty > 1) setQuantity(productData.minOrderQty);
          else setQuantity(1);
        } else {
          setError('Product not found.');
        }
      } catch (err) {
        setError('Unable to load product details.');
        console.error('Fetch Error:', err);
      } finally {
        setLoading(false);
      }
    };
    if (productId) fetchProduct();
    else {
      setError('Product ID is missing.');
      setLoading(false);
    }
  }, [productId]);

  useEffect(() => {
    if (
      product?.hasVariants
      && product.variantOptions
      && Object.keys(selectedOptions).length === Object.keys(product.variantOptions).length
    ) {
      const foundVariant = product.variants?.find((variant) =>
        Object.entries(selectedOptions).every(([key, value]) => variant?.options?.[key] === value)
      );
      setSelectedVariant(foundVariant || 'unavailable');
    } else {
      setSelectedVariant(null);
    }
  }, [selectedOptions, product]);

  const displayMedia = useMemo(() => {
    if (!product) return [];
    let allMedia = [...(product.media || [])].filter((item) => item && item.url);
    if (selectedVariant && selectedVariant !== 'unavailable' && selectedVariant.imageUrl) {
      const variantMedia = { url: selectedVariant.imageUrl, type: 'image' };
      if (variantMedia.url && (!allMedia.length || allMedia[0]?.url !== variantMedia.url)) {
        allMedia = allMedia.filter((item) => item.url !== variantMedia.url);
        allMedia.unshift(variantMedia);
      }
    }
    return allMedia;
  }, [product, selectedVariant]);

  useEffect(() => {
    if (selectedVariant && selectedVariant !== 'unavailable' && selectedVariant.imageUrl) {
      setActiveMedia({ url: selectedVariant.imageUrl, type: 'image' });
    } else if (displayMedia.length > 0) {
      setActiveMedia(displayMedia[0]);
    } else {
      setActiveMedia(null);
    }
  }, [selectedVariant, displayMedia]);

  const handleOptionSelect = (optionName, value) => {
    setSelectedOptions((prev) => ({ ...prev, [optionName]: value }));
  };

  const handleAddToCart = async () => {
    if (!hasAccess) return;
    if (isPublicStore && !currentUser) {
      toast({
        title: 'Sign in to add items to your cart.',
        status: 'info',
        duration: 3000,
        isClosable: true,
        position: 'top',
      });
      return navigate('/login', { state: { from: location } });
    }

    const variantInfo = selectedVariant && selectedVariant !== 'unavailable' ? selectedVariant : null;
    const added = await addToCart(product, quantity, variantInfo);
    if (added === false) return;

    toast({
      title: 'Added to cart',
      description: `${quantity} × ${product.title}`,
      status: 'success',
      duration: 3000,
      isClosable: true,
      position: 'top',
    });
  };

  const getVariantPriceDiff = (optionName, value) => {
    if (!product?.variants) return null;
    const tempOptions = { ...selectedOptions, [optionName]: value };
    const requiredKeys = Object.keys(product.variantOptions || {});
    const potentialVariant = product.variants.find((v) =>
      requiredKeys.every((key) => v.options[key] === tempOptions[key])
    );
    if (potentialVariant && potentialVariant.priceModifier !== 0) {
      return potentialVariant.priceModifier;
    }
    return null;
  };

  const displayDetails = useMemo(() => {
    if (!product) return {};

    const isVariantSelected = product.hasVariants && selectedVariant && selectedVariant !== 'unavailable';
    const inventoryOff = storeConfig?.inventoryTracking === false;
    const allowBackorder = inventoryOff ? false : (product.allowBackorders === true);

    const variantQty = isVariantSelected ? selectedVariant.quantity : undefined;
    const productQty = product.availableQuantity;
    const relevantQty = isVariantSelected ? variantQty : productQty;
    const isUnlimitedStock = relevantQty === -1;

    let effectiveInStock = false;
    if (isUnlimitedStock) effectiveInStock = true;
    else {
      const variantFlag = isVariantSelected ? selectedVariant.inStock : undefined;
      if (variantFlag !== undefined) effectiveInStock = variantFlag;
      else effectiveInStock = product.inStock === true;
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
      stockStatus = !canMeetMOQ && availableQty > 0 ? `Min order ${minQty} (${availableQty} available)` : 'Out of stock';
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
  }, [product, selectedVariant, storeConfig?.inventoryTracking]);

  if (loading) {
    return (
      <>
        <SeoHead
          title="Product"
          siteName={storeTitle}
          description={`View product details on ${storeTitle}.`}
          canonicalPath={catalogueId ? `/product/${catalogueId}/${productId}` : `/product/${productId}`}
        />
        <SpinnerComponent />
      </>
    );
  }
  if (error) {
    return (
      <Center h="70vh" bg={pageBg}>
        <SeoHead
          title="Product Unavailable"
          siteName={storeTitle}
          description={error}
          noindex
        />
        <VStack spacing={4}>
          <Text color="red.500" fontWeight="600">{error}</Text>
          <Button variant="outline" onClick={() => navigate(-1)}>Go back</Button>
        </VStack>
      </Center>
    );
  }
  if (!product) {
    return (
      <Center h="70vh" bg={pageBg}>
        <SeoHead
          title="Product Not Found"
          siteName={storeTitle}
          description="Product not found."
          noindex
        />
        <Text color={textMuted}>Product not found.</Text>
      </Center>
    );
  }

  const backTarget = catalogueId || product.catalogueId ? `/catalogue/${catalogueId || product.catalogueId}` : '/';
  const resolvedCatalogueId = catalogueId || product.catalogueId;
  const canonicalProductPath = resolvedCatalogueId
    ? `/product/${resolvedCatalogueId}/${product.id}`
    : `/product/${product.id}`;
  const productImageUrls = displayMedia
    .filter((item) => item && item.type !== 'video' && item.url)
    .map((item) => item.url);

  return (
    <Box minH="100vh" bg={pageBg} py={{ base: 5, md: 9 }}>
      <SeoHead
        title={product.title}
        siteName={storeTitle}
        description={
          product.description
          || `${product.title}${product.category ? ` (${product.category})` : ''} — available on ${storeTitle}.`
        }
        canonicalPath={canonicalProductPath}
        ogType="product"
        ogImage={productImageUrls[0] || storeConfig?.logoUrl || storeConfig?.profileImageUrl || undefined}
        jsonLd={buildProductJsonLd({
          storeName: storeTitle,
          product,
          catalogueId: resolvedCatalogueId,
          isPublicStore,
          finalPriceWithTax: displayDetails.finalPriceWithTax,
          inStock: displayDetails.buttonText === 'Add to cart',
          isBackorder: displayDetails.isBackorder,
          imageUrls: productImageUrls,
        })}
      />
      <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
        <Link
          as={RouterLink}
          to={backTarget}
          display="inline-flex"
          alignItems="center"
          gap={1.5}
          fontSize="xs"
          fontWeight="600"
          color={textMuted}
          _hover={{ color: textPrimary }}
          mb={5}
        >
          <FiArrowLeft />
          Back to collection
        </Link>

        <SimpleGrid columns={{ base: 1, lg: 2 }} spacing={{ base: 6, lg: 12 }}>
          <VStack spacing={3} align="stretch" position={{ base: 'relative', lg: 'sticky' }} top={{ lg: '84px' }} h="max-content">
            <AspectRatio ratio={1} w="100%">
              <Box
                bg={imageBg}
                borderWidth="1px"
                borderColor={borderColor}
                borderRadius="12px"
                overflow="hidden"
                position="relative"
                role="group"
              >
                {!activeMedia ? (
                  <Skeleton height="100%" />
                ) : activeMedia.type === 'video' ? (
                  <Box as="video" src={activeMedia.url} controls autoPlay muted loop playsInline width="100%" height="100%" objectFit="contain" />
                ) : (
                  <Image
                    src={activeMedia.url}
                    alt={product.title}
                    objectFit="contain"
                    w="100%"
                    h="100%"
                    fallbackSrc={PRODUCT_FALLBACK_IMAGE}
                    cursor="zoom-in"
                    onClick={onOpen}
                  />
                )}
                {activeMedia && activeMedia.type !== 'video' && (
                  <IconButton
                    aria-label="View fullscreen image"
                    icon={<FiMaximize2 />}
                    position="absolute"
                    top="3"
                    right="3"
                    onClick={(e) => {
                      e.stopPropagation();
                      onOpen();
                    }}
                    opacity="0"
                    _groupHover={{ opacity: 1 }}
                    transition="opacity 0.16s"
                    bg="blackAlpha.600"
                    color="white"
                    _hover={{ bg: 'blackAlpha.800' }}
                    borderRadius="8px"
                    size="sm"
                  />
                )}
              </Box>
            </AspectRatio>

            {displayMedia.length > 1 && (
              <HStack spacing={2} overflowX="auto" py={1} css={{ '&::-webkit-scrollbar': { display: 'none' } }}>
                {displayMedia.map((mediaItem) => (
                  <Box
                    key={mediaItem.url}
                    as="button"
                    w="64px"
                    h="64px"
                    minW="64px"
                    borderWidth="1.5px"
                    borderRadius="8px"
                    overflow="hidden"
                    position="relative"
                    borderColor={activeMedia?.url === mediaItem.url ? 'accent.600' : borderColor}
                    onClick={() => setActiveMedia(mediaItem)}
                    transition="border-color 0.16s"
                  >
                    {mediaItem.type === 'video' ? (
                      <Center w="full" h="full" bg={imageBg}><Icon as={FiPlayCircle} color={textMuted} /></Center>
                    ) : (
                      <Image src={mediaItem.url} alt="" objectFit="cover" w="100%" h="100%" />
                    )}
                  </Box>
                ))}
              </HStack>
            )}
          </VStack>

          <VStack align="stretch" spacing={5}>
            <Box>
              {product.category && (
                <Text fontSize="xs" fontWeight="600" color={textMuted} mb={1.5}>
                  {product.category}
                </Text>
              )}
              <Heading
                as="h1"
                fontSize={{ base: 'xl', md: '2xl', lg: '3xl' }}
                fontWeight="800"
                lineHeight="1.2"
                color={textPrimary}
                mb={3}
              >
                {product.title}
              </Heading>

              {!displayDetails.inventoryOff && (
                <HStack spacing={2}>
                  <Icon as={displayDetails.stockIcon} color={`${displayDetails.stockColor}.500`} boxSize={4} />
                  <Text fontWeight="600" fontSize="sm" color={`${displayDetails.stockColor}.600`}>
                    {displayDetails.stockStatus}
                  </Text>
                </HStack>
              )}
            </Box>

            <Box p={5} bg={cardBg} borderRadius="12px" borderWidth="1px" borderColor={borderColor}>
              {hasAccess ? (
                <VStack align="start" spacing={1} className="tabular-nums">
                  <Text fontSize="xs" color={textMuted} fontWeight="600">
                    {displayDetails.taxRatePercent > 0 ? 'Price (incl. tax)' : 'Price'}
                  </Text>
                  <HStack align="baseline" spacing={3} flexWrap="wrap">
                    <Text fontSize={{ base: '2xl', md: '3xl' }} fontWeight="800" color={textPrimary} lineHeight="1.1">
                      {formatCurrency(displayDetails.finalPriceWithTax)}
                    </Text>
                    {displayDetails.showStrikeThrough && (
                      <Text as="s" color={textMuted} fontSize="md">
                        {formatCurrency(displayDetails.originalPriceWithTax)}
                      </Text>
                    )}
                    {displayDetails.showStrikeThrough && (
                      <Badge bg="#DC2626" color="white" borderRadius="6px" fontSize="xs">
                        {Math.round((1 - displayDetails.finalPriceWithTax / displayDetails.originalPriceWithTax) * 100)}% off
                      </Badge>
                    )}
                  </HStack>
                  {displayDetails.taxRatePercent > 0 && (
                    <Text fontSize="xs" color={textMuted}>
                      {formatCurrency(displayDetails.effectivePricePreTax)} + ₹{displayDetails.taxAmount?.toFixed(2)} tax ({displayDetails.taxRatePercent}%)
                    </Text>
                  )}
                </VStack>
              ) : (
                <HStack spacing={3} color={textMuted} py={1}>
                  <Icon as={FiLock} boxSize={5} flexShrink={0} />
                  <Text fontSize="sm" fontWeight="600">
                    {currentUser
                      ? (userData?.status === 'pending'
                        ? 'Verification pending — pricing unlocks after approval.'
                        : (userData?.status === 'rejected'
                          ? 'Verification declined by this store.'
                          : 'Complete your buyer verification to view pricing.'))
                      : 'Sign in with an approved buyer account to view pricing.'}
                  </Text>
                </HStack>
              )}
            </Box>

            {product.hasVariants && product.variantOptions && (
              <VStack align="start" spacing={4}>
                {Object.entries(product.variantOptions).map(([optionName, values]) => (
                  <Box key={optionName} w="full">
                    <HStack mb={2} justify="space-between">
                      <Text fontWeight="700" fontSize="xs" color={textMuted}>
                        {optionName}
                      </Text>
                      {selectedOptions[optionName] && (
                        <Text fontSize="xs" fontWeight="600" color={selectedVariantColor}>
                          {selectedOptions[optionName]}
                        </Text>
                      )}
                    </HStack>

                    <Flex wrap="wrap" gap={2}>
                      {values.map((value) => {
                        const isSelected = selectedOptions[optionName] === value;
                        const priceDiff = getVariantPriceDiff(optionName, value);

                        return (
                          <Box
                            as="button"
                            type="button"
                            key={value}
                            onClick={() => handleOptionSelect(optionName, value)}
                            borderRadius="8px"
                            px={4}
                            py={2}
                            minW="68px"
                            fontSize="sm"
                            fontWeight="600"
                            transition="all 0.16s"
                            borderWidth="1.5px"
                            bg={isSelected ? selectedVariantBg : cardBg}
                            borderColor={isSelected ? 'accent.600' : borderColor}
                            color={isSelected ? selectedVariantColor : textPrimary}
                            _hover={{ bg: isSelected ? selectedVariantBg : hoverBg }}
                            textAlign="center"
                          >
                            <Text lineHeight="1.2">{value}</Text>
                            {hasAccess && priceDiff !== null && (
                              <Text fontSize="xs" color={priceDiff > 0 ? 'orange.500' : 'green.500'} fontWeight="700" className="tabular-nums">
                                {priceDiff > 0 ? '+' : ''}{formatCurrency(priceDiff)}
                              </Text>
                            )}
                          </Box>
                        );
                      })}
                    </Flex>
                  </Box>
                ))}

                {selectedVariant === 'unavailable' && (
                  <Text color="red.500" fontSize="sm" fontWeight="500">
                    This combination is unavailable.
                  </Text>
                )}

                {product.hasVariants && !selectedVariant && (
                  <Text fontSize="xs" fontWeight="600" color={textMuted}>
                    Select {Object.entries(product.variantOptions).filter(([k]) => !selectedOptions[k]).map(([k]) => k).join(' and ')} to continue.
                  </Text>
                )}
              </VStack>
            )}

            {!displayDetails.inventoryOff && displayDetails.isBackorder && (
              <Alert status="warning" variant="left-accent" borderRadius="10px" py={2.5} fontSize="sm">
                <AlertIcon />
                Pre-order item. Dispatch may take longer than usual.
              </Alert>
            )}

            <Flex gap={3} pt={1} align="stretch" w="full">
              {hasAccess ? (
                <>
                  <HStack
                    spacing={0}
                    borderWidth="1px"
                    borderColor={borderColor}
                    bg={cardBg}
                    borderRadius="8px"
                    overflow="hidden"
                    h="48px"
                    w="128px"
                    flexShrink={0}
                  >
                    <IconButton
                      icon={<FiMinus size="15px" />}
                      aria-label="Decrease quantity"
                      variant="ghost"
                      color={textPrimary}
                      h="full"
                      w="38px"
                      borderRadius="0"
                      onClick={() => setQuantity(Math.max(displayDetails.minQty, quantity - 1))}
                      isDisabled={quantity <= displayDetails.minQty}
                      _hover={{ bg: hoverBg }}
                    />
                    <Input
                      type="number"
                      value={quantity}
                      onChange={(e) => {
                        const val = parseInt(e.target.value, 10);
                        if (!isNaN(val)) setQuantity(val);
                        else setQuantity('');
                      }}
                      onBlur={() => {
                        let val = parseInt(quantity, 10);
                        if (isNaN(val) || val < displayDetails.minQty) {
                          val = displayDetails.minQty;
                          toast({
                            title: `Minimum order quantity is ${displayDetails.minQty}`,
                            status: 'info',
                            duration: 3000,
                            isClosable: true,
                            position: 'top-right',
                          });
                        }
                        if (displayDetails.maxQty && val > displayDetails.maxQty) val = displayDetails.maxQty;
                        setQuantity(val);
                      }}
                      flex="1"
                      h="full"
                      textAlign="center"
                      fontSize="sm"
                      fontWeight="700"
                      color={textPrimary}
                      bg="transparent"
                      border="none"
                      className="tabular-nums"
                      _focus={{ boxShadow: 'none', bg: quantityInputBgActive }}
                      px={0}
                      sx={{
                        '&::-webkit-inner-spin-button, &::-webkit-outer-spin-button': {
                          WebkitAppearance: 'none',
                          margin: 0,
                        },
                        MozAppearance: 'textfield',
                      }}
                    />
                    <IconButton
                      icon={<FiPlus size="15px" />}
                      aria-label="Increase quantity"
                      variant="ghost"
                      color={textPrimary}
                      h="full"
                      w="38px"
                      borderRadius="0"
                      onClick={() => setQuantity(quantity + 1)}
                      isDisabled={displayDetails.maxQty && quantity >= displayDetails.maxQty}
                      _hover={{ bg: hoverBg }}
                    />
                  </HStack>

                  <Button
                    size="lg"
                    flex="1"
                    colorScheme={displayDetails.buttonColorScheme}
                    h="48px"
                    fontSize="sm"
                    onClick={handleAddToCart}
                    isDisabled={displayDetails.isAddToCartDisabled}
                    leftIcon={<Icon as={displayDetails.isBackorder ? FiClock : FiShoppingCart} />}
                  >
                    {displayDetails.buttonText}
                  </Button>
                </>
              ) : (
                <Button
                  w="full"
                  size="lg"
                  variant={currentUser && !!userData && (userData.status === 'pending' || userData.status === 'rejected') ? 'outline' : 'solid'}
                  isDisabled={currentUser && !!userData && (userData.status === 'pending' || userData.status === 'rejected')}
                  h="48px"
                  fontSize="sm"
                  onClick={() => navigate('/login', { state: { from: location } })}
                  leftIcon={currentUser && !!userData && userData.status !== undefined ? <Icon as={FiLock} /> : undefined}
                >
                  {currentUser
                    ? (userData
                      ? (userData.status === 'pending'
                        ? 'Verification pending'
                        : (userData.status === 'rejected' ? 'Access declined' : 'Request access'))
                      : 'Complete buyer setup')
                    : 'Sign in to view price'}
                </Button>
              )}
            </Flex>

            {product.bulkDiscounts && product.bulkDiscounts.length > 0 && hasAccess && (
              <Box>
                <Text fontSize="xs" fontWeight="700" mb={2} color={textMuted}>
                  Volume pricing
                </Text>
                <TableContainer bg={cardBg} borderWidth="1px" borderColor={borderColor} borderRadius="12px" overflow="hidden">
                  <Table variant="simple" size="sm" className="tabular-nums">
                    <Thead bg={alternateRowBg}>
                      <Tr>
                        <Th py={2.5} fontSize="xs">Quantity</Th>
                        <Th py={2.5} isNumeric fontSize="xs">Unit price</Th>
                        <Th py={2.5} isNumeric fontSize="xs" w="84px">Savings</Th>
                      </Tr>
                    </Thead>
                    <Tbody>
                      {[...product.bulkDiscounts]
                        .sort((a, b) => a.startQty - b.startQty)
                        .map((discount, index) => (
                          <Tr key={index}>
                            <Td fontSize="sm" py={2.5} fontWeight="500">{discount.startQty}+ units</Td>
                            <Td isNumeric fontSize="sm" fontWeight="700" py={2.5}>{formatCurrency(discount.pricePerUnit)}</Td>
                            <Td isNumeric py={2.5}>
                              <Badge colorScheme="green" fontSize="xs">
                                -{Math.round(((product.price - discount.pricePerUnit) / product.price) * 100)}%
                              </Badge>
                            </Td>
                          </Tr>
                        ))}
                    </Tbody>
                  </Table>
                </TableContainer>
              </Box>
            )}
          </VStack>
        </SimpleGrid>

        <Box mt={{ base: 10, md: 14 }}>
          <Divider mb={8} borderColor={borderColor} />

          <SimpleGrid columns={{ base: 1, md: 3 }} spacing={8}>
            <Box gridColumn={{ md: 'span 2' }}>
              <Heading size="md" mb={3} color={textPrimary}>
                Description
              </Heading>
              <Text color={textSecondary} fontSize="sm" lineHeight="1.75" whiteSpace="pre-wrap" maxW="72ch">
                {product.description || 'No description provided.'}
              </Text>
            </Box>

            <Box>
              <Heading size="md" mb={3} color={textPrimary}>
                Specifications
              </Heading>
              <VStack align="stretch" spacing={0} bg={cardBg} borderWidth="1px" borderColor={borderColor} borderRadius="12px" overflow="hidden">
                {product.sku && (
                  <Flex p={3.5} bg={alternateRowBg} justify="space-between" borderBottomWidth="1px" borderColor={borderColor}>
                    <Text color={textMuted} fontWeight="500" fontSize="sm">SKU</Text>
                    <Text fontWeight="600" color={textPrimary} fontSize="sm" className="tabular-nums">{product.sku}</Text>
                  </Flex>
                )}
                {product.weight > 0 && (
                  <Flex p={3.5} justify="space-between" borderBottomWidth="1px" borderColor={borderColor}>
                    <Text color={textMuted} fontWeight="500" fontSize="sm">Weight</Text>
                    <Text fontWeight="600" color={textPrimary} fontSize="sm" className="tabular-nums">{product.weight} {product.weightUnit}</Text>
                  </Flex>
                )}
                {!displayDetails.inventoryOff && (
                  <Flex p={3.5} bg={alternateRowBg} justify="space-between" borderBottomWidth="1px" borderColor={borderColor}>
                    <Text color={textMuted} fontWeight="500" fontSize="sm">Backorders</Text>
                    <Badge colorScheme={product.allowBackorders ? 'green' : 'red'} fontSize="xs">
                      {product.allowBackorders ? 'Allowed' : 'No'}
                    </Badge>
                  </Flex>
                )}
                {product.customFields && Object.entries(product.customFields).map(([k, v], i) => (
                  <Flex key={k} p={3.5} bg={i % 2 !== 0 ? alternateRowBg : 'transparent'} justify="space-between" borderBottomWidth="1px" borderColor={borderColor}>
                    <Text color={textMuted} fontWeight="500" fontSize="sm">{k}</Text>
                    <Text fontWeight="600" color={textPrimary} fontSize="sm">{String(v)}</Text>
                  </Flex>
                ))}
              </VStack>
            </Box>
          </SimpleGrid>
        </Box>
      </Container>

      <Modal isOpen={isOpen} onClose={onClose} size="full" isCentered motionPreset="scale">
        <ModalOverlay bg="blackAlpha.900" />
        <ModalContent bg="transparent" boxShadow="none">
          <ModalCloseButton color="white" size="lg" position="absolute" top={4} right={4} zIndex={9999} bg="blackAlpha.600" rounded="full" />
          <ModalBody p={0} display="flex" alignItems="center" justifyContent="center" height="100vh" onClick={onClose}>
            {activeMedia && (
              activeMedia.type === 'video' ? (
                <Box as="video" src={activeMedia.url} controls autoPlay width="90%" height="90%" objectFit="contain" onClick={(e) => e.stopPropagation()} />
              ) : (
                <Image src={activeMedia.url} alt={product.title} maxH="95vh" maxW="95vw" objectFit="contain" onClick={(e) => e.stopPropagation()} borderRadius="8px" />
              )
            )}
          </ModalBody>
        </ModalContent>
      </Modal>
    </Box>
  );
};

export default ProductDetailPage;
