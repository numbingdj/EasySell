import React, { useEffect, useState } from "react";
import {
  Container,
  Heading,
  VStack,
  HStack,
  Text,
  Button,
  Box,
  Image,
  IconButton,
  Divider,
  SimpleGrid,
  useToast,
  Flex,
  Radio,
  RadioGroup,
  Stack,
  Badge,
  Icon,
  useColorModeValue,
  Input,
} from "@chakra-ui/react";
import { FiTrash2, FiMinus, FiPlus, FiShoppingCart, FiArrowRight, FiShield, FiGift } from "react-icons/fi";
import { useCart } from "../context/CartContext";
import { useAuth } from "../context/AuthContext";
import { useNavigate, Link as RouterLink } from "react-router-dom";
import SpinnerComponent from "../components/Spinner";
import { collection, getDocs } from 'firebase/firestore';
import { db } from '../firebase';
import SeoHead from '../components/SeoHead';
import CheckoutStepper from '../components/checkout/CheckoutStepper';
import { PRODUCT_FALLBACK_IMAGE } from '../utils/mediaFallback';
import { formatCurrency } from '../utils/orderPaymentHelpers';
import { formatRewardLabel, getRewardSavings } from '../utils/rewardDiscount';

const CartPage = () => {
  const {
    cartItems,
    removeFromCart,
    updateQuantity,
    clearCart,
    cartSubtotal,
    cartTotalTax,
    cartGrandTotal,
    itemCount,
    loadingProductData,
  } = useCart();

  const navigate = useNavigate();
  const toast = useToast();
  const { storeConfig, buyerPoints, selectedRedeemReward, selectRedeemReward, clearRedeemReward } = useAuth();
  const [billingMode, setBillingMode] = useState("withBill");
  const [availableRewards, setAvailableRewards] = useState([]);
  const [rewardsLoading, setRewardsLoading] = useState(false);

  // Theme
  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const inputBorder = useColorModeValue('#DCE2EA', '#2A303C');
  const hoverBg = useColorModeValue('#F8FAFC', '#222731');
  const priceColor = useColorModeValue('#111827', '#F9FAFB');
  const stepBg = useColorModeValue('#EFF6FF', 'rgba(59, 130, 246, 0.14)');
  const stepActiveColor = useColorModeValue('accent.600', 'accent.400');
  const emptyIconBg = useColorModeValue('#EEF2F6', '#222731');
  const imageBg = useColorModeValue('#F1F5F9', '#14171D');
  const quantityInputBgActive = useColorModeValue('blackAlpha.50', 'whiteAlpha.100');
  const trashHoverBg = useColorModeValue('#FEF2F2', 'rgba(239, 68, 68, 0.14)');

  const displayGrandTotal = billingMode === "withBill" ? cartGrandTotal : cartSubtotal;
  const currentPoints = buyerPoints?.points || 0;
  const rewardsEnabled = storeConfig?.rewardsEnabled && (storeConfig?.rewardsAllowCheckoutRedeem !== false);
  const rewardOwnerUid = storeConfig?.uid || selectedRedeemReward?.sellerUid || null;
  const rewardBaseTotal = displayGrandTotal;

  const suggestedRewards = availableRewards
    .filter((reward) => reward.active !== false && currentPoints >= Number(reward.pointsCost || 0))
    .map((reward) => ({ reward, savings: getRewardSavings(reward, rewardBaseTotal) }))
    .filter(({ savings }) => savings > 0)
    .sort((left, right) => right.savings - left.savings)
    .slice(0, 3);
  const suggestedRewardById = new Map(
    suggestedRewards.map(({ reward, savings }) => [reward.id, savings])
  );
  const topSuggestedRewardId = suggestedRewards[0]?.reward?.id || null;

  const rewardDiscountPreview = getRewardSavings(
    selectedRedeemReward,
    billingMode === "withBill" ? cartGrandTotal : cartSubtotal
  );

  useEffect(() => {
    const fetchRewards = async () => {
      if (!rewardsEnabled || !rewardOwnerUid) {
        setRewardsLoading(false);
        setAvailableRewards([]);
        return;
      }
      setRewardsLoading(true);
      try {
        const itemsRef = collection(db, 'users', rewardOwnerUid, 'reward_items');
        const snap = await getDocs(itemsRef);
        const items = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((item) => item.active !== false && (item.type === 'percent_off' || item.type === 'flat_off'));
        setAvailableRewards(items);
      } catch (err) {
        console.error('Failed to load rewards in cart:', err);
        setAvailableRewards([]);
      } finally {
        setRewardsLoading(false);
      }
    };
    fetchRewards();
  }, [rewardsEnabled, rewardOwnerUid, selectedRedeemReward?.sellerUid]);

  const handleRemove = (cartId, title) => {
    removeFromCart(cartId);
    toast({
      title: "Item removed",
      description: `${title} removed from cart.`,
      status: "info",
      duration: 2000,
      isClosable: true,
      position: "top",
    });
  };

  const handleCheckout = () => navigate("/checkout", {
    state: {
      billingMode,
      preselectedRewardId: selectedRedeemReward?.id || null,
    },
  });

  if (loadingProductData) {
    return (
      <>
        <SeoHead title="Shopping Cart" siteName="EasySell" noindex />
        <SpinnerComponent />
      </>
    );
  }

  if (cartItems.length === 0) {
    return (
      <Box bg={pageBg} minH="80vh">
        <SeoHead title="Shopping Cart" siteName="EasySell" noindex />
        <Container maxW="container.md" py={20} centerContent>
          <VStack spacing={5} p={{ base: 8, md: 10 }} bg={cardBg} borderRadius="12px" borderWidth="1px" borderColor={borderColor} boxShadow="card" textAlign="center">
            <Flex w={16} h={16} bg={emptyIconBg} borderRadius="12px" align="center" justify="center">
              <Icon as={FiShoppingCart} boxSize={8} color={mutedColor} />
            </Flex>
            <Heading size="lg" color={textColor}>Your cart is empty</Heading>
            <Text color={mutedColor} fontSize="sm">Add items from the catalog to build an order.</Text>
            <Button variant="solid" size="md" as={RouterLink} to="/" px={7}>
              Browse catalog
            </Button>
          </VStack>
        </Container>
      </Box>
    );
  }

  return (
    <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 10 }}>
      <SeoHead title="Shopping Cart" siteName="EasySell" noindex />
      <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
        <CheckoutStepper activeStep={1} />
        <Flex justify="space-between" align="center" mb={6}>
          <HStack spacing={3} align="baseline">
            <Heading fontSize={{ base: 'xl', md: '2xl' }} color={textColor} fontWeight="800" letterSpacing="-0.02em">
              Shopping Cart
            </Heading>
            <Text fontSize="sm" color={mutedColor} fontWeight="600" className="tabular-nums">({itemCount} {itemCount === 1 ? 'item' : 'items'})</Text>
          </HStack>
          <Button variant="ghost" color={mutedColor} size="sm" onClick={clearCart} _hover={{ color: 'red.500', bg: trashHoverBg }}>
            Clear cart
          </Button>
        </Flex>

        <SimpleGrid columns={{ base: 1, lg: 3 }} spacing={{ base: 6, lg: 8 }}>
          {/* ====== LEFT: Cart Items ====== */}
          <Box gridColumn={{ lg: "span 2" }}>
            <VStack spacing={3} align="stretch">
              {cartItems.map((item) => {
                const priceDetails = item.priceDetails || {};
                const lineTotal = billingMode === "withBill" ? priceDetails.lineItemTotal : priceDetails.lineItemSubtotal;
                const totalUnitDiscount = (priceDetails.discountAmountUnit || 0) + (priceDetails.bulkDiscountAmountUnit || 0);

                return (
                  <Box
                    key={item.cartId}
                    p={{ base: 4, md: 5 }}
                    borderWidth="1px"
                    borderRadius="12px"
                    bg={cardBg}
                    borderColor={borderColor}
                    boxShadow="card"
                    transition="border-color 0.16s ease"
                    _hover={{ borderColor: stepActiveColor }}
                  >
                    <Flex direction={{ base: "column", sm: "row" }} gap={4}>
                      {/* Image */}
                      <Box borderRadius="8px" overflow="hidden" w={{ base: "full", sm: "100px" }} h={{ base: "180px", sm: "100px" }} bg={imageBg} borderWidth="1px" borderColor={borderColor} flexShrink={0}>
                        <Image
                          src={item.imageUrl}
                          alt={item.title}
                          w="100%"
                          h="100%"
                          objectFit="contain"
                          fallbackSrc={PRODUCT_FALLBACK_IMAGE}
                        />
                      </Box>

                      {/* Info */}
                      <Box flex="1" w="full">
                        <Flex justify="space-between" align="start" gap={3}>
                          <Box flex="1">
                            <Heading size="sm" noOfLines={2} color={textColor} mb={1} fontWeight="700">
                              {item.title}
                            </Heading>
                            <Text fontSize="xs" color={mutedColor}>
                              {item.variant ? Object.values(item.variant.options).join(" / ") : "Standard"}
                            </Text>

                            {/* Compact price breakdown */}
                            <VStack align="start" spacing={0} mt={2} fontSize="xs" color={mutedColor}>
                              <HStack spacing={2}>
                                <Text>Base: {formatCurrency(priceDetails.baseUnitPrice)}</Text>
                                {totalUnitDiscount > 0 && (
                                  <Text color="green.500">-{formatCurrency(totalUnitDiscount)}</Text>
                                )}
                                {priceDetails.variantModifierUnit !== 0 && (
                                  <Text>Variant: {priceDetails.variantModifierUnit > 0 ? "+" : ""}{formatCurrency(priceDetails.variantModifierUnit)}</Text>
                                )}
                              </HStack>
                              {priceDetails.taxAmountUnit > 0 && (
                                <Text>
                                  Unit: {formatCurrency(priceDetails.effectiveUnitPricePreTax)} + ₹{priceDetails.taxAmountUnit?.toFixed(2)} tax
                                </Text>
                              )}
                            </VStack>
                          </Box>

                          {/* Line Total */}
                          <VStack align="end" spacing={0}>
                            <Text fontWeight="800" fontSize="lg" color={priceColor} className="tabular-nums">
                              {formatCurrency(lineTotal)}
                            </Text>
                            <Text fontSize="xs" color={mutedColor} className="tabular-nums">×{item.quantity}</Text>
                          </VStack>
                        </Flex>

                        {/* Controls */}
                        <Flex mt={3} justify="space-between" align="center">
                          <HStack
                            spacing={0}
                            borderWidth="1px"
                            borderColor={borderColor}
                            borderRadius="8px"
                            overflow="hidden"
                          >
                            <IconButton
                              icon={<FiMinus size="14px" />}
                              size="sm"
                              aria-label="Decrease"
                              variant="ghost"
                              color={textColor}
                              _hover={{ bg: hoverBg }}
                              onClick={() => updateQuantity(item.cartId, item.quantity - 1)}
                              isDisabled={item.quantity <= 1 && item.productData?.minOrderQty <= 1}
                              h="32px"
                              w="32px"
                            />
                            <Input
                              type="number"
                              key={`qty-${item.cartId}-${item.quantity}`}
                              defaultValue={item.quantity}
                              onBlur={(e) => {
                                let val = parseInt(e.target.value, 10);
                                const minQty = item.productData?.minOrderQty || 1;
                                if (isNaN(val) || val < minQty) {
                                  val = minQty;
                                  toast({
                                    title: `Minimum Order Quantity is ${minQty}`,
                                    status: 'info',
                                    duration: 3000,
                                    isClosable: true,
                                    position: 'top-right'
                                  });
                                }
                                updateQuantity(item.cartId, val);
                              }}
                              onKeyDown={(e) => {
                                if (e.key === 'Enter') {
                                  e.target.blur();
                                }
                              }}
                              w="46px"
                              h="32px"
                              textAlign="center"
                              fontSize="sm"
                              fontWeight="700"
                              color={textColor}
                              bg="transparent"
                              border="none"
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
                              icon={<FiPlus size="14px" />}
                              size="sm"
                              aria-label="Increase"
                              variant="ghost"
                              color={textColor}
                              _hover={{ bg: hoverBg }}
                              onClick={() => updateQuantity(item.cartId, item.quantity + 1)}
                              isDisabled={(() => {
                                if (storeConfig?.inventoryTracking === false) return false;
                                const maxStock = item.productData?.availableQuantity;
                                if (maxStock > 0 && maxStock !== -1 && !item.productData?.allowBackorders) {
                                  return item.quantity >= maxStock;
                                }
                                return false;
                              })()}
                              h="32px"
                              w="32px"
                            />
                          </HStack>
                          <IconButton
                            icon={<FiTrash2 size="15px" />}
                            variant="ghost"
                            color="red.400"
                            size="sm"
                            aria-label="Remove item"
                            _hover={{ bg: trashHoverBg, color: 'red.500' }}
                            onClick={() => handleRemove(item.cartId, item.title)}
                          />
                        </Flex>
                      </Box>
                    </Flex>
                  </Box>
                );
              })}
            </VStack>
          </Box>

          {/* ====== RIGHT: Order Summary ====== */}
          <Box>
            <VStack
              p={6}
              borderWidth="1px"
              borderColor={borderColor}
              borderRadius="12px"
              bg={cardBg}
              spacing={5}
              align="stretch"
              position="sticky"
              top="80px"
              boxShadow="card"
            >
              <Heading size="sm" color={textColor} fontWeight="700">Order Summary</Heading>
              <Divider borderColor={borderColor} />

              {cartTotalTax > 0 && (
                <>
              {/* Billing Toggle */}
              <Box>
                <Text fontSize="xs" fontWeight="700" mb={2.5} color={mutedColor} textTransform="uppercase" letterSpacing="0.06em">
                  Billing Preference
                </Text>
                <RadioGroup onChange={setBillingMode} value={billingMode}>
                  <Stack direction="column" spacing={2}>
                    <Radio
                      value="withBill"
                      colorScheme="blue"
                      size="sm"
                    >
                      <HStack spacing={2}>
                        <Text fontSize="sm" color={textColor} fontWeight="500">With Bill</Text>
                        <Badge colorScheme="green" fontSize="0.65rem" borderRadius="6px">Tax Incl.</Badge>
                      </HStack>
                    </Radio>
                    <Radio
                      value="withoutBill"
                      colorScheme="blue"
                      size="sm"
                    >
                      <HStack spacing={2}>
                        <Text fontSize="sm" color={textColor} fontWeight="500">Without Bill</Text>
                        <Badge colorScheme="gray" fontSize="0.65rem" borderRadius="6px">Tax Excl.</Badge>
                      </HStack>
                    </Radio>
                  </Stack>
                </RadioGroup>
              </Box>

              <Divider borderColor={borderColor} />
              </>
              )}

              {/* Totals */}
              <VStack spacing={2.5} align="stretch">
                {rewardsEnabled && (
                  <Box bg={cardBg} borderWidth="1px" borderColor={borderColor} borderRadius="10px" p={4}>
                    <HStack justify="space-between" mb={1.5}>
                      <HStack spacing={2}>
                        <Icon as={FiGift} color={stepActiveColor} />
                        <Text fontSize="sm" fontWeight="700" color={textColor}>Rewards & Discounts</Text>
                      </HStack>
                      <Badge colorScheme="gray" borderRadius="6px" fontSize="xs" px={2} py={0.5} className="tabular-nums">{currentPoints} pts</Badge>
                    </HStack>
                    <Text fontSize="xs" color={mutedColor} mb={3}>Choose one reward to apply</Text>
                    {rewardsLoading && (
                      <Text fontSize="xs" color={mutedColor}>Loading rewards...</Text>
                    )}
                    {!rewardsLoading && availableRewards.length === 0 && (
                      <VStack align="stretch" spacing={2}>
                        <Text fontSize="xs" color={mutedColor}>No discount rewards are currently available.</Text>
                        <Button size="sm" variant="outline" onClick={() => navigate('/rewards')}>Browse Rewards</Button>
                      </VStack>
                    )}
                    <VStack align="stretch" spacing={2}>
                      <Button
                        size="sm"
                        variant="outline"
                        colorScheme="gray"
                        borderRadius="8px"
                        onClick={clearRedeemReward}
                      >
                        Do Not Use Reward Points
                      </Button>
                      {availableRewards.map((reward) => {
                        const canAfford = currentPoints >= Number(reward.pointsCost || 0);
                        const isSelected = selectedRedeemReward?.id === reward.id;
                        const suggestedSavings = suggestedRewardById.get(reward.id);
                        return (
                          <Box
                            key={reward.id}
                            p={2.5}
                            borderRadius="8px"
                            borderWidth="1px"
                            bg={isSelected ? stepBg : 'transparent'}
                            borderColor={isSelected ? stepActiveColor : inputBorder}
                            color={textColor}
                            opacity={canAfford ? 1 : 0.6}
                            cursor={canAfford ? 'pointer' : 'not-allowed'}
                            onClick={() => {
                              if (!canAfford) return;
                              if (isSelected) {
                                clearRedeemReward();
                              } else {
                                selectRedeemReward(reward);
                              }
                            }}
                            transition="all 0.2s"
                            _hover={canAfford ? { borderColor: stepActiveColor, bg: isSelected ? stepBg : hoverBg } : {}}
                          >
                            <Flex justify="space-between" align="center">
                              <VStack align="start" spacing={0.5}>
                                <HStack spacing={2}>
                                  <Text fontSize="sm" fontWeight="600" color={textColor}>{reward.title}</Text>
                                  {topSuggestedRewardId === reward.id && (
                                    <Badge colorScheme="green" variant="subtle" borderRadius="full" fontSize="0.65rem">Best value</Badge>
                                  )}
                                </HStack>
                                <Text fontSize="xs" color={mutedColor}>
                                  {formatRewardLabel(reward)}
                                  {suggestedSavings ? ` • Save ${formatCurrency(suggestedSavings)}` : ''}
                                </Text>
                              </VStack>
                              <Badge ml={2} colorScheme="purple" borderRadius="full" fontSize="xs" px={2.5} py={1}>{reward.pointsCost} pts</Badge>
                            </Flex>
                          </Box>
                        );
                      })}
                    </VStack>
                  </Box>
                )}

                <Flex justify="space-between">
                  <Text fontSize="sm" color={mutedColor}>Subtotal</Text>
                  <Text fontSize="sm" fontWeight="600" color={textColor} className="tabular-nums">{formatCurrency(cartSubtotal)}</Text>
                </Flex>
                {rewardDiscountPreview > 0 && (
                  <Flex justify="space-between">
                    <HStack spacing={1}>
                      <Text fontSize="sm" color="green.600">Reward Discount</Text>
                    </HStack>
                    <Text fontSize="sm" fontWeight="600" color="green.600" className="tabular-nums">-{formatCurrency(rewardDiscountPreview)}</Text>
                  </Flex>
                )}
                {cartTotalTax > 0 && (
                <Flex justify="space-between">
                  <HStack spacing={1}>
                    <Text fontSize="sm" color={billingMode === "withBill" ? mutedColor : "gray.400"}>Tax</Text>
                    {billingMode === "withoutBill" && (
                      <Badge colorScheme="gray" variant="outline" fontSize="0.65rem" borderRadius="6px">Excl.</Badge>
                    )}
                  </HStack>
                  <Text
                    fontSize="sm"
                    fontWeight="600"
                    color={billingMode === "withBill" ? textColor : "gray.400"}
                    textDecoration={billingMode === "withoutBill" ? "line-through" : "none"}
                    className="tabular-nums"
                  >
                    {formatCurrency(cartTotalTax)}
                  </Text>
                </Flex>
                )}

                <Divider borderColor={borderColor} />

                <Flex justify="space-between" align="center" pt={1}>
                  <Text fontSize="md" fontWeight="700" color={textColor}>Total</Text>
                  <Text fontSize="xl" fontWeight="800" color={priceColor} className="tabular-nums">
                    {formatCurrency(Math.max(0, displayGrandTotal - rewardDiscountPreview))}
                  </Text>
                </Flex>
              </VStack>

              <Button
                variant="solid"
                size="lg"
                w="full"
                borderRadius="8px"
                rightIcon={<FiArrowRight />}
                onClick={handleCheckout}
                fontWeight="700"
                h="46px"
                className="tabular-nums"
              >
                Checkout · {formatCurrency(Math.max(0, displayGrandTotal - rewardDiscountPreview))}
              </Button>

              {/* Trust */}
              <HStack justify="center" spacing={2} pt={1}>
                <Icon as={FiShield} color="green.400" boxSize={3.5} />
                <Text fontSize="xs" color={mutedColor}>Secure Checkout · Easy Returns</Text>
              </HStack>
            </VStack>
          </Box>
        </SimpleGrid>
      </Container>
    </Box>
  );
};

export default CartPage;