import React, { useState, useEffect } from 'react';
import {
  Container, Heading, VStack, FormControl, FormLabel, Input, Button,
  Box, Text, useToast, SimpleGrid, Alert, AlertIcon,
  AlertTitle, AlertDescription, HStack, Radio, RadioGroup, Stack, useColorModeValue, Icon, Flex, Link
} from '@chakra-ui/react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useNavigate, useLocation, Link as RouterLink } from 'react-router-dom';
import { collection, getDocs } from 'firebase/firestore';
import { db } from '../firebase';
import SpinnerComponent from '../components/Spinner';
import axios from 'axios';
import { API_BASE_URL } from '../config';
import { checkPaymentReadiness, getPaymentApiErrorDetails } from '../services/paymentApi';
import { placeStorefrontOrder } from '../services/orderApi';
import { canViewStorePricing } from '../utils/storeAccess';
import { isDiscountReward, getRewardSavings } from '../utils/rewardDiscount';
import { FiShield, FiArrowRight, FiMapPin, FiCreditCard } from 'react-icons/fi';
import SeoHead from '../components/SeoHead';
import CheckoutOrderSummary from '../components/checkout/CheckoutOrderSummary';

const formatCurrency = (amount) => `₹${(amount || 0).toFixed(2)}`;

const CheckoutPage = () => {
  const { currentUser, userData, storeConfig, storeConfigLoaded, effectiveStoreHandle, buyerPoints, fetchBuyerPoints, selectedRedeemReward, selectRedeemReward, clearRedeemReward } = useAuth();
  const { cartItems, cartSubtotal, cartTotalTax, cartGrandTotal, clearCart, itemCount, loadingProductData, updateQuantity } = useCart();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();

  const [shippingInfo, setShippingInfo] = useState({
    name: '', address: '', city: '', pincode: '', phone: '', transportName: '',
  });
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState(null);
  const [billingMode, setBillingMode] = useState(location.state?.billingMode || 'withBill');
  const [paymentReadiness, setPaymentReadiness] = useState(null);
  const [paymentReadinessLoading, setPaymentReadinessLoading] = useState(false);

  const resolveStoreHandleForPayment = React.useCallback(() => {
    return String(storeConfig?.storeHandle || effectiveStoreHandle || '').trim().toLowerCase();
  }, [storeConfig?.storeHandle, effectiveStoreHandle]);

  // --- REWARDS STATE ---
  const [availableRewards, setAvailableRewards] = useState([]);
  const [rewardsLoading, setRewardsLoading] = useState(false);
  const rewardsEnabled = storeConfig?.rewardsEnabled && (storeConfig?.rewardsAllowCheckoutRedeem !== false);
  const rewardOwnerUid = storeConfig?.uid || selectedRedeemReward?.sellerUid || null;
  const currentPoints = buyerPoints?.points || 0;
  const selectedReward = selectedRedeemReward;
  const preselectionAppliedRef = React.useRef(false);

  const rewardBaseTotal = billingMode === 'withBill' ? cartGrandTotal : cartSubtotal;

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
          .map(d => ({ id: d.id, ...d.data() }))
          .filter(item => item.active !== false && isDiscountReward(item));
        setAvailableRewards(items);
      } catch (err) { console.error('Failed to fetch rewards:', err); }
      finally {
        setRewardsLoading(false);
      }
    };
    fetchRewards();
  }, [rewardsEnabled, rewardOwnerUid, selectedRedeemReward?.sellerUid]);

  useEffect(() => {
    if (preselectionAppliedRef.current || !availableRewards.length) return;

    preselectionAppliedRef.current = true;
    const preselectedRewardId = location.state?.preselectedRewardId;
    if (!preselectedRewardId) return;

    const match = availableRewards.find(r => r.id === preselectedRewardId);
    if (match && isDiscountReward(match)) {
      selectRedeemReward(match);
    }
  }, [availableRewards, location.state?.preselectedRewardId, selectRedeemReward]);

  useEffect(() => {
    if (rewardsLoading || !selectedReward?.id) return;
    const liveReward = availableRewards.find((reward) => reward.id === selectedReward.id);
    if (liveReward && liveReward.active !== false) {
      const changed =
        liveReward.title !== selectedReward.title ||
        liveReward.type !== selectedReward.type ||
        Number(liveReward.value || 0) !== Number(selectedReward.value || 0) ||
        Number(liveReward.pointsCost || 0) !== Number(selectedReward.pointsCost || 0);
      if (changed) {
        selectRedeemReward(liveReward);
      }
    }
  }, [availableRewards, rewardsLoading, selectedReward, selectRedeemReward]);

  // Calculate reward discount
  const rewardDiscount = getRewardSavings(selectedReward, rewardBaseTotal);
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

  // Analytics
  const orderPlacedRef = React.useRef(false);
  const cartStateRef = React.useRef({ count: 0, value: 0, tracked: false });

  useEffect(() => {
    cartStateRef.current.count = cartItems.length;
    cartStateRef.current.value = billingMode === 'withBill' ? cartGrandTotal : cartSubtotal;
  }, [cartItems, cartGrandTotal, cartSubtotal, billingMode]);

  useEffect(() => {
    const trackAbandonment = () => {
      const state = cartStateRef.current;
      const storeHandle = resolveStoreHandleForPayment();
      if (!orderPlacedRef.current && state.count > 0 && !state.tracked && storeHandle) {
        state.tracked = true;
        axios.post(`${API_BASE_URL}/api/analytics/abandoned`, {
          storeHandle,
          cartValue: state.value
        }).catch(() => {});
      }
    };
    window.addEventListener('beforeunload', trackAbandonment);
    return () => {
      window.removeEventListener('beforeunload', trackAbandonment);
    };
  }, [resolveStoreHandleForPayment]);

  // Theme
  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const textColor = useColorModeValue('gray.800', 'white');
  const mutedColor = useColorModeValue('gray.500', 'gray.400');
  const borderColor = useColorModeValue('gray.100', 'whiteAlpha.100');
  const hoverBg = useColorModeValue('gray.50', 'whiteAlpha.100');
  const inputBorder = useColorModeValue('gray.200', 'whiteAlpha.200');
  const priceColor = useColorModeValue('brand.600', 'brand.300');
  const stepBg = useColorModeValue('brand.50', 'whiteAlpha.100');
  const stepActiveColor = useColorModeValue('brand.600', 'brand.300');
  const selectedBillingBg = useColorModeValue('brand.50', 'whiteAlpha.50');
  const quantityInputBgActive = useColorModeValue('blackAlpha.50', 'whiteAlpha.100');

  useEffect(() => {
    if (currentUser) {
      try {
        const savedInfo = localStorage.getItem(`shipping_${currentUser.uid}`);
        if (savedInfo) {
          const parsed = JSON.parse(savedInfo);
          setShippingInfo({ transportName: '', ...parsed });
        }
      } catch (e) { console.error("Error loading saved shipping info", e); }
    }
  }, [currentUser]);

  const preRewardTotal = billingMode === 'withBill' ? cartGrandTotal : cartSubtotal;
  const displayGrandTotal = Math.max(0, preRewardTotal - rewardDiscount);

  useEffect(() => {
    let cancelled = false;

    const runReadiness = async () => {
      const storeHandle = resolveStoreHandleForPayment();
      const orderAmount = Number(displayGrandTotal || 0);

      if (!currentUser || orderAmount <= 0 || !storeHandle) {
        setPaymentReadiness(null);
        return;
      }

      setPaymentReadinessLoading(true);
      try {
        const readiness = await checkPaymentReadiness(currentUser, {
          orderAmount,
          storeHandle,
        });
        if (!cancelled) setPaymentReadiness(readiness);
      } catch (readinessError) {
        const { code, message } = getPaymentApiErrorDetails(readinessError);
        if (!cancelled) {
          setPaymentReadiness({
            ready: false,
            retryable: true,
            code,
            message,
          });
        }
      } finally {
        if (!cancelled) setPaymentReadinessLoading(false);
      }
    };

    const timer = setTimeout(runReadiness, 350);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [currentUser, displayGrandTotal, resolveStoreHandleForPayment]);

  const handleInputChange = (e) => {
    const { name, value } = e.target;
    let newValue = value;
    if (name === 'phone') {
      newValue = value.replace(/\D/g, '');
      if (newValue.length > 10) newValue = newValue.slice(0, 10);
    }
    const newInfo = { ...shippingInfo, [name]: newValue };
    setShippingInfo(newInfo);
    if (currentUser) {
      localStorage.setItem(`shipping_${currentUser.uid}`, JSON.stringify(newInfo));
    }
  };

  const handlePlaceOrder = async (e) => {
    e.preventDefault();
    setError(null);

    if (!currentUser) {
      toast({ title: "You must be logged in.", status: "error", duration: 3000, isClosable: true });
      return;
    }

    const hasAccess = canViewStorePricing({
      storeConfig,
      storeConfigLoaded,
      currentUser,
      userData,
    });

    if (!hasAccess) {
      toast({ title: "Account Not Approved", description: "Your account is under review or rejected.", status: "error", duration: 5000, isClosable: true });
      return;
    }

    if (shippingInfo.phone.length !== 10) {
      toast({ title: "Invalid Phone Number", description: "Please enter a valid 10-digit phone number.", status: "warning", duration: 3000, isClosable: true });
      return;
    }

    if (cartItems.length === 0 || !cartItems[0]?.productData?.catalogueId || !cartItems[0]?.productData?.sellerId) {
      toast({ title: "Invalid Cart", description: "Cart is empty or missing catalogue data.", status: "warning", duration: 3000, isClosable: true });
      return;
    }

    const activeReward = selectedReward
      ? availableRewards.find(r => r.id === selectedReward.id && r.active !== false)
      : null;
    if (selectedReward && !activeReward) {
      if (rewardsLoading || availableRewards.length === 0) {
        toast({ title: 'Loading reward details, please try again in a moment.', status: 'info', duration: 2500, isClosable: true });
        return;
      }
      toast({ title: 'Selected reward is no longer available.', status: 'warning', duration: 3000, isClosable: true });
      clearRedeemReward();
      return;
    }
    if (activeReward && !isDiscountReward(activeReward)) {
      toast({ title: 'Custom rewards require seller approval and cannot be redeemed at checkout.', status: 'info', duration: 3500, isClosable: true });
      clearRedeemReward();
      return;
    }
    if (activeReward && currentPoints < Number(activeReward.pointsCost || 0)) {
      toast({ title: 'Not enough points for selected reward.', status: 'warning', duration: 3000, isClosable: true });
      return;
    }

    setIsSubmitting(true);

    const catalogueId = cartItems[0].productData.catalogueId;
    const sellerId = cartItems[0].productData.sellerId;
    const scopedStoreHandle = resolveStoreHandleForPayment();

    try {
      const readiness = await checkPaymentReadiness(currentUser, {
        orderAmount: Number(displayGrandTotal || 0),
        storeHandle: scopedStoreHandle,
      });
      setPaymentReadiness(readiness);

      if (readiness && readiness.ready === false) {
        toast({
          title: 'Payment may be delayed',
          description: readiness.message || 'Payment route is currently unavailable. You can still place the order and retry payment setup.',
          status: readiness.retryable ? 'warning' : 'info',
          duration: 5000,
          isClosable: true,
        });
      }
    } catch (readinessError) {
      const { message } = getPaymentApiErrorDetails(readinessError);
      toast({
        title: 'Could not verify payment readiness',
        description: message,
        status: 'warning',
        duration: 4000,
        isClosable: true,
      });
    }

    if (!catalogueId || !sellerId || !scopedStoreHandle) {
      setError("Critical Error: Catalogue, Seller ID, or Store context is missing.");
      setIsSubmitting(false);
      return;
    }

    try {
      const placed = await placeStorefrontOrder(currentUser, {
        catalogueId,
        storeHandle: scopedStoreHandle,
        paymentMethod: 'UPI',
        billingType: billingMode,
        items: cartItems.map((item) => ({
          productId: item.productId,
          quantity: item.quantity,
          selectedVariant: item.variant?.options || null,
        })),
        shippingAddress: shippingInfo,
        customerName: shippingInfo.name,
        customerPhone: shippingInfo.phone,
        customerEmail: currentUser.email || '',
        redeemRewardId: activeReward ? activeReward.id : null,
      });

      const newOrderId = placed?.nestedOrderId;
      if (!newOrderId) {
        throw new Error('Server did not return an order ID.');
      }

      orderPlacedRef.current = true;
      if (fetchBuyerPoints) fetchBuyerPoints(currentUser.uid);

      toast({
        title: "Order placed successfully!",
        description: placed?.payment?.orderId
          ? `Order ID: ${newOrderId}. Redirecting to payment.`
          : `Order ID: ${newOrderId}.`,
        status: "success",
        duration: 5000,
        isClosable: true,
        position: "top",
      });
      clearCart();
      clearRedeemReward();
      navigate(`/order-payment/${catalogueId}/${newOrderId}`);
    } catch (error) {
      const { message } = getPaymentApiErrorDetails(error);
      console.error("Order placement failed:", error);
      setError(`Order failed: ${message}`);
      toast({ title: "Error", description: message, status: "error", position: "top", duration: 5000, isClosable: true });
    } finally {
      setIsSubmitting(false);
    }
  };

  if (loadingProductData) return <SpinnerComponent />;
  if (cartItems.length === 0 && !isSubmitting) {
    return (
      <Box bg={pageBg} minH="80vh">
        <SeoHead title="Checkout" siteName="EasySell" noindex />
        <Container centerContent py={20}>
          <VStack spacing={4}>
            <Heading size="md" color={textColor}>Your cart is empty.</Heading>
            <Button colorScheme="brand" onClick={() => navigate('/')}>Continue Shopping</Button>
          </VStack>
        </Container>
      </Box>
    );
  }

  return (
    <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 10 }}>
      <SeoHead title="Checkout" siteName="EasySell" noindex />
      <Container maxW="container.xl">
        {/* Header */}
        <Heading fontSize={{ base: 'xl', md: '2xl' }} color={textColor} fontWeight="800" letterSpacing="-0.02em" mb={8}>
          Checkout
        </Heading>

        {error && (
          <Alert status="error" mb={6} borderRadius="12px">
            <AlertIcon />
            <AlertTitle mr={2}>Order Error!</AlertTitle>
            <AlertDescription>{error}</AlertDescription>
          </Alert>
        )}

        <SimpleGrid columns={{ base: 1, lg: 5 }} spacing={{ base: 6, lg: 8 }}>
          {/* ====== LEFT: Form (3 cols) ====== */}
          <Box gridColumn={{ lg: "span 3" }}>
            {/* Step 1: Billing */}
            {cartTotalTax > 0 && (
              <Box
                mb={6}
                p={6}
                borderWidth="1px"
                borderRadius="16px"
                borderColor={borderColor}
                bg={cardBg}
                boxShadow="card"
              >
                <HStack spacing={3} mb={4}>
                  <Flex w={8} h={8} bg={stepBg} borderRadius="10px" align="center" justify="center">
                    <Icon as={FiCreditCard} color={stepActiveColor} boxSize={4} />
                  </Flex>
                  <Text fontSize="sm" fontWeight="700" color={textColor} textTransform="uppercase" letterSpacing="0.06em">
                    Billing Type
                  </Text>
                </HStack>
                <RadioGroup onChange={setBillingMode} value={billingMode}>
                  <Stack direction={{ base: 'column', sm: 'row' }} spacing={3}>
                    <Box
                      flex="1"
                      p={4}
                      borderWidth="1.5px"
                      borderRadius="12px"
                      borderColor={billingMode === 'withBill' ? 'brand.500' : borderColor}
                      bg={billingMode === 'withBill' ? selectedBillingBg : 'transparent'}
                      cursor="pointer"
                      onClick={() => setBillingMode('withBill')}
                      transition="all 0.2s"
                    >
                      <Radio value='withBill' colorScheme='brand' size="sm">
                        <VStack align="start" spacing={0} ml={1}>
                          <Text fontWeight="600" fontSize="sm" color={textColor}>With Bill</Text>
                          <Text fontSize="xs" color={mutedColor}>Tax included in total</Text>
                        </VStack>
                      </Radio>
                    </Box>
                    <Box
                      flex="1"
                      p={4}
                      borderWidth="1.5px"
                      borderRadius="12px"
                      borderColor={billingMode === 'withoutBill' ? 'brand.500' : borderColor}
                      bg={billingMode === 'withoutBill' ? selectedBillingBg : 'transparent'}
                      cursor="pointer"
                      onClick={() => setBillingMode('withoutBill')}
                      transition="all 0.2s"
                    >
                      <Radio value='withoutBill' colorScheme='brand' size="sm">
                        <VStack align="start" spacing={0} ml={1}>
                          <Text fontWeight="600" fontSize="sm" color={textColor}>Without Bill</Text>
                          <Text fontSize="xs" color={mutedColor}>Tax excluded from total</Text>
                        </VStack>
                      </Radio>
                    </Box>
                  </Stack>
                </RadioGroup>
              </Box>
            )}

            {/* Step 2: Shipping */}
            <Box
              p={6}
              borderWidth="1px"
              borderRadius="16px"
              borderColor={borderColor}
              bg={cardBg}
              boxShadow="card"
            >
              <HStack spacing={3} mb={5}>
                <Flex w={8} h={8} bg={stepBg} borderRadius="10px" align="center" justify="center">
                  <Icon as={FiMapPin} color={stepActiveColor} boxSize={4} />
                </Flex>
                <Text fontSize="sm" fontWeight="700" color={textColor} textTransform="uppercase" letterSpacing="0.06em">
                  Shipping Address
                </Text>
              </HStack>

              <form onSubmit={handlePlaceOrder}>
                <VStack spacing={4}>
                  <FormControl isRequired id="name">
                    <FormLabel fontSize="sm" fontWeight="600" color={mutedColor}>Full Name</FormLabel>
                    <Input
                      name="name"
                      borderColor={inputBorder}
                      borderRadius="12px"
                      color={textColor}
                      h="44px"
                      _focus={{ borderColor: 'brand.400', boxShadow: '0 0 0 1px var(--chakra-colors-brand-400)' }}
                      _hover={{ borderColor: 'gray.300' }}
                      onChange={handleInputChange}
                      value={shippingInfo.name}
                      placeholder="John Doe"
                    />
                  </FormControl>

                  <FormControl isRequired id="phone">
                    <FormLabel fontSize="sm" fontWeight="600" color={mutedColor}>
                      Phone Number
                    </FormLabel>
                    <Input
                      name="phone"
                      type="tel"
                      borderColor={inputBorder}
                      borderRadius="12px"
                      color={textColor}
                      h="44px"
                      _focus={{ borderColor: 'brand.400', boxShadow: '0 0 0 1px var(--chakra-colors-brand-400)' }}
                      _hover={{ borderColor: 'gray.300' }}
                      onChange={handleInputChange}
                      value={shippingInfo.phone}
                      placeholder="9876543210"
                      maxLength={10}
                    />
                  </FormControl>

                  <FormControl isRequired id="address">
                    <FormLabel fontSize="sm" fontWeight="600" color={mutedColor}>Address</FormLabel>
                    <Input
                      name="address"
                      borderColor={inputBorder}
                      borderRadius="12px"
                      color={textColor}
                      h="44px"
                      _focus={{ borderColor: 'brand.400', boxShadow: '0 0 0 1px var(--chakra-colors-brand-400)' }}
                      _hover={{ borderColor: 'gray.300' }}
                      onChange={handleInputChange}
                      value={shippingInfo.address}
                      placeholder="123 Main Street, Apt 4B"
                    />
                  </FormControl>

                  <HStack w="full" spacing={4}>
                    <FormControl isRequired id="city">
                      <FormLabel fontSize="sm" fontWeight="600" color={mutedColor}>City</FormLabel>
                      <Input
                        name="city"
                        borderColor={inputBorder}
                        borderRadius="12px"
                        color={textColor}
                        h="44px"
                        _focus={{ borderColor: 'brand.400', boxShadow: '0 0 0 1px var(--chakra-colors-brand-400)' }}
                        _hover={{ borderColor: 'gray.300' }}
                        onChange={handleInputChange}
                        value={shippingInfo.city}
                        placeholder="Mumbai"
                      />
                    </FormControl>
                    <FormControl isRequired id="pincode">
                      <FormLabel fontSize="sm" fontWeight="600" color={mutedColor}>Pincode</FormLabel>
                      <Input
                        name="pincode"
                        borderColor={inputBorder}
                        borderRadius="12px"
                        color={textColor}
                        h="44px"
                        _focus={{ borderColor: 'brand.400', boxShadow: '0 0 0 1px var(--chakra-colors-brand-400)' }}
                        _hover={{ borderColor: 'gray.300' }}
                        onChange={handleInputChange}
                        value={shippingInfo.pincode}
                        placeholder="400001"
                      />
                    </FormControl>
                  </HStack>

                  <FormControl id="transportName">
                    <FormLabel fontSize="sm" fontWeight="600" color={mutedColor}>
                      Preferred Transport Name (Optional)
                    </FormLabel>
                    <Input
                      name="transportName"
                      borderColor={inputBorder}
                      borderRadius="12px"
                      color={textColor}
                      h="44px"
                      _focus={{ borderColor: 'brand.400', boxShadow: '0 0 0 1px var(--chakra-colors-brand-400)' }}
                      _hover={{ borderColor: 'gray.300' }}
                      onChange={handleInputChange}
                      value={shippingInfo.transportName}
                      placeholder="e.g., VRL Logistics, XYZ Cargo"
                    />
                  </FormControl>

                  <Button
                    type="submit"
                    colorScheme="brand"
                    size="lg"
                    w="full"
                    mt={4}
                    h="52px"
                    borderRadius="12px"
                    isLoading={isSubmitting}
                    loadingText="Processing Order..."
                    disabled={isSubmitting || cartItems.length === 0 || loadingProductData}
                    rightIcon={<FiArrowRight />}
                    fontWeight="700"
                    variant="solid"
                  >
                    Place Order · {formatCurrency(displayGrandTotal)}
                  </Button>

                  <Text fontSize="xs" color={mutedColor} textAlign="center" lineHeight="1.6">
                    By placing an order, you agree to the{' '}
                    <Link as={RouterLink} to="/terms" textDecoration="underline" fontWeight="600">
                      Terms of Service
                    </Link>
                    {' '}and{' '}
                    <Link as={RouterLink} to="/shipping-refund-policy" textDecoration="underline" fontWeight="600">
                      Shipping &amp; Refund Policy
                    </Link>
                    .
                  </Text>

                  <HStack justify="center" spacing={2} pt={1}>
                    <Icon as={FiShield} color="green.400" boxSize={3.5} />
                    <Text fontSize="xs" color={mutedColor}>Your information is secure and encrypted</Text>
                  </HStack>
                </VStack>
              </form>
            </Box>
          </Box>

          <CheckoutOrderSummary
            itemCount={itemCount}
            paymentReadinessLoading={paymentReadinessLoading}
            paymentReadiness={paymentReadiness}
            cartItems={cartItems}
            billingMode={billingMode}
            updateQuantity={updateQuantity}
            toast={toast}
            storeConfig={storeConfig}
            rewardsEnabled={rewardsEnabled}
            currentPoints={currentPoints}
            rewardsLoading={rewardsLoading}
            availableRewards={availableRewards}
            selectedReward={selectedReward}
            suggestedRewardById={suggestedRewardById}
            topSuggestedRewardId={topSuggestedRewardId}
            clearRedeemReward={clearRedeemReward}
            selectRedeemReward={selectRedeemReward}
            rewardDiscount={rewardDiscount}
            displayGrandTotal={displayGrandTotal}
            cartSubtotal={cartSubtotal}
            cartTotalTax={cartTotalTax}
            onBrowseRewards={() => navigate('/rewards')}
            formatCurrency={formatCurrency}
            colors={{
              cardBg,
              textColor,
              mutedColor,
              borderColor,
              hoverBg,
              inputBorder,
              priceColor,
              stepBg,
              stepActiveColor,
              quantityInputBgActive,
            }}
          />
        </SimpleGrid>
      </Container>
    </Box>
  );
};

export default CheckoutPage;