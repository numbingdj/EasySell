import React, { useState, useEffect, useCallback } from 'react';
import { useNavigate, useParams, Link as RouterLink } from 'react-router-dom';
import { doc, getDoc, Timestamp } from 'firebase/firestore';
import { db } from '../firebase';
import { useAuth } from '../context/AuthContext';
import {
  Container, Heading, Text, VStack, Box, Center, Divider,
  SimpleGrid, Image, Flex, Alert, AlertIcon, AlertTitle,
  AlertDescription, HStack, Tooltip, useColorModeValue, Icon, Badge,
  Button, FormControl, FormLabel, Input, Link, useToast
} from '@chakra-ui/react';
import { FiArrowLeft, FiCheck, FiPackage, FiClock, FiTruck, FiCheckCircle, FiMapPin, FiMessageCircle, FiPhone, FiAlertTriangle, FiUpload, FiX } from 'react-icons/fi';
import SpinnerComponent from '../components/Spinner';
import {
  getPaymentStatus,
  submitPaymentUtr,
  correctPaymentUtr,
} from '../services/paymentApi';
import { cancelStorefrontOrder } from '../services/orderApi';
import { uploadImageToCloudinary } from '../utils/cloudinaryUpload';
import SeoHead from '../components/SeoHead';
import { PRODUCT_FALLBACK_IMAGE } from '../utils/mediaFallback';
import {
  formatCurrency,
  getOrderPaymentFlags,
  isValidUtrNumber,
} from '../utils/orderPaymentHelpers';

const OrderTrackingPage = () => {
  const { catalogueId, orderId } = useParams();
  const navigate = useNavigate();
  const { currentUser, storeConfig } = useAuth();
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [paymentInfo, setPaymentInfo] = useState(null);
  const [utrInput, setUtrInput] = useState('');
  const [paymentActionLoading, setPaymentActionLoading] = useState(false);
  const [paymentProofFile, setPaymentProofFile] = useState(null);
  const [paymentProofPreview, setPaymentProofPreview] = useState('');
  const [paymentProofUrl, setPaymentProofUrl] = useState('');
  const [paymentProofUploading, setPaymentProofUploading] = useState(false);
  const [cancelOrderLoading, setCancelOrderLoading] = useState(false);
  const toast = useToast();

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const priceColor = useColorModeValue('#111827', '#F9FAFB');
  const accentColor = useColorModeValue('accent.600', 'accent.400');
  const altBg = useColorModeValue('#EEF2F6', '#222731');
  const successColor = useColorModeValue('green.600', 'green.300');

  const {
    paymentOrderId,
    effectivePaymentStatus,
    canSubmitUtr,
    canCorrectUtr,
    paymentInProgress,
  } = getOrderPaymentFlags(order, paymentInfo);
  const hasPaymentSetupFailure = Boolean(order?.paymentIntegrationError);
  const hasPendingPayment = Boolean(paymentOrderId) && effectivePaymentStatus !== 'RECONCILED';
  const showCompletePaymentCta = hasPaymentSetupFailure || hasPendingPayment;

  // Order can be cancelled if status is Placed AND no payment has been made (PENDING or no paymentOrderId)
  const orderStatus = order?.status || '';
  const canCancelOrder = orderStatus === 'Placed' && (
    !paymentOrderId || effectivePaymentStatus === 'PENDING' || effectivePaymentStatus === ''
  );

  // Support contact info from store config
  const supportWhatsapp = storeConfig?.contactWhatsapp || storeConfig?.contactPhone || storeConfig?.phone || '';

  const syncPaymentStatus = useCallback(async (paymentOrderIdValue) => {
    if (!paymentOrderIdValue || !currentUser) return;
    try {
      const statusData = await getPaymentStatus(currentUser, paymentOrderIdValue);
      setPaymentInfo(statusData);
      setOrder((prev) => prev ? {
        ...prev,
        paymentStatus: statusData?.paymentStatus || prev.paymentStatus || null,
        paymentUtrNumber: statusData?.utrNumber || prev.paymentUtrNumber || null,
        paymentProofUrl: statusData?.paymentProofUrl || prev.paymentProofUrl || null,
        paymentCancelledAtMs: statusData?.cancelledAt || prev.paymentCancelledAtMs || null,
        paymentExpiresAtMs: statusData?.expiresAt || prev.paymentExpiresAtMs || null,
      } : prev);
      setPaymentProofUrl((prev) => String(statusData?.paymentProofUrl || prev || '').trim());
    } catch (statusError) {
      console.error('Payment status sync failed:', statusError?.response?.data || statusError.message || statusError);
    }
  }, [currentUser]);

  useEffect(() => {
    return () => {
      if (paymentProofPreview && paymentProofPreview.startsWith('blob:')) {
        URL.revokeObjectURL(paymentProofPreview);
      }
    };
  }, [paymentProofPreview]);

  useEffect(() => {
    if (!currentUser) { setLoading(false); setError("Please log in to view orders."); return; }
    if (!orderId || !catalogueId) { setLoading(false); setError("Order ID or Catalogue ID is missing."); return; }

    const fetchOrder = async () => {
      setLoading(true);
      setError(null);
      try {
        const orderRef = doc(db, 'catalogues', catalogueId, 'orders', orderId);
        const orderSnap = await getDoc(orderRef);
        if (orderSnap.exists()) {
          const orderData = orderSnap.data();
          if (orderData.userId === currentUser.uid) {
            setOrder({ id: orderSnap.id, ...orderData });
            setPaymentProofUrl(String(orderData?.paymentProofUrl || '').trim());
            setPaymentProofPreview(String(orderData?.paymentProofUrl || '').trim());
            if (orderData.paymentOrderId) {
              await syncPaymentStatus(orderData.paymentOrderId, orderSnap.id, catalogueId);
            }
          } else {
            setError("Access Denied: You don't have permission to view this order.");
          }
        } else {
          setError(`Order "${orderId}" not found.`);
        }
      } catch (err) {
        setError("Failed to fetch order details.");
        console.error("Fetch Order Error:", err);
      } finally {
        setLoading(false);
      }
    };
    fetchOrder();
  }, [orderId, catalogueId, currentUser, syncPaymentStatus]);

  if (loading) return <SpinnerComponent />;

  if (error) {
    return (
      <Box bg={pageBg} minH="80vh">
        <Container maxW="container.lg" py={12}>
          <Alert status="error" borderRadius="12px">
            <AlertIcon />
            <AlertTitle>Error!</AlertTitle>
            <AlertDescription>{error}</AlertDescription>
          </Alert>
        </Container>
      </Box>
    );
  }

  if (!order) return <Center h="50vh" bg={pageBg}><Text color={mutedColor}>Order not found.</Text></Center>;

  const handlePaymentProofSelect = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      toast({ title: 'File too large', description: 'Screenshot must be under 5MB.', status: 'error', duration: 3000, isClosable: true });
      return;
    }
    const preview = URL.createObjectURL(file);
    setPaymentProofFile(file);
    setPaymentProofPreview(preview);
    setPaymentProofUrl('');
  };

  const handleRemovePaymentProof = () => {
    if (paymentProofPreview && paymentProofPreview.startsWith('blob:')) {
      URL.revokeObjectURL(paymentProofPreview);
    }
    setPaymentProofFile(null);
    setPaymentProofPreview('');
    setPaymentProofUrl('');
  };

  const handlePaymentAction = async (mode) => {
    if (!paymentOrderId || !currentUser) return;
    const normalizedUtr = utrInput.trim();

    if ((mode === 'correct' || mode === 'submit') && !isValidUtrNumber(normalizedUtr)) {
      toast({ title: 'UTR must be exactly 12 digits.', status: 'warning', duration: 3000, isClosable: true });
      return;
    }

    setPaymentActionLoading(true);
    try {
      if (mode === 'submit') {
        let proofUrlToSend = String(paymentProofUrl || '').trim();
        if (!proofUrlToSend && paymentProofFile) {
          setPaymentProofUploading(true);
          proofUrlToSend = await uploadImageToCloudinary(paymentProofFile, { currentUser, folder: 'vyparsetu/proofs' });
          setPaymentProofUrl(proofUrlToSend);
          setPaymentProofPreview(proofUrlToSend);
        }
        if (!proofUrlToSend) {
          throw new Error('Payment screenshot is required.');
        }
        await submitPaymentUtr(currentUser, paymentOrderId, normalizedUtr, proofUrlToSend);
        toast({ title: 'Payment proof submitted successfully.', status: 'success', duration: 3000, isClosable: true });
      } else if (mode === 'correct') {
        await correctPaymentUtr(currentUser, paymentOrderId, normalizedUtr);
        toast({ title: 'UTR corrected successfully.', status: 'success', duration: 3000, isClosable: true });
      }

      await syncPaymentStatus(paymentOrderId);
      setUtrInput('');
    } catch (actionErr) {
      const msg = actionErr?.response?.data?.message || actionErr.message || 'Payment action failed.';
      toast({ title: msg, status: 'error', duration: 4000, isClosable: true });
    } finally {
      setPaymentProofUploading(false);
      setPaymentActionLoading(false);
    }
  };

  const handleCancelOrder = async () => {
    if (!order || !currentUser || !catalogueId) return;

    setCancelOrderLoading(true);
    try {
      await cancelStorefrontOrder(currentUser, order.id, catalogueId);
      setOrder((prev) => prev ? { ...prev, status: 'cancelled', cancelledAt: Timestamp.fromDate(new Date()) } : prev);
      toast({ title: 'Order cancelled successfully.', description: 'Inventory has been restored.', status: 'success', duration: 4000, isClosable: true });
    } catch (err) {
      const msg = err?.response?.data?.message || err?.message || 'Failed to cancel order.';
      toast({ title: msg, status: 'error', duration: 4000, isClosable: true });
    } finally {
      setCancelOrderLoading(false);
    }
  };

  const {
    shippingAddress = {},
    items = [],
    orderSubtotal = 0,
    orderTax = 0,
    rewardDiscount = 0,
    rewardRedeemed = null,
    totalAmount = 0,
    status = 'Unknown',
    orderDate
  } = order;
  const steps = ['Placed', 'Processing', 'Shipped', 'Delivered'];
  const currentIdx = steps.indexOf(status);
  const isCancelled = status === 'Cancelled';

  return (
    <Box minH="100vh" bg={pageBg} py={{ base: 6, md: 10 }}>
      <SeoHead title="Order Details" siteName="EasySell" noindex />
      <Container maxW="container.lg" px={{ base: 4, md: 6 }}>
        <VStack spacing={5} align="stretch">
          <Link
            as={RouterLink}
            to="/orders"
            display="inline-flex"
            alignItems="center"
            gap={1.5}
            fontSize="xs"
            fontWeight="600"
            color={mutedColor}
            _hover={{ color: textColor }}
            w="fit-content"
          >
            <FiArrowLeft />
            Back to orders
          </Link>

          {/* Header */}
          <Box p={6} borderWidth="1px" borderColor={borderColor} borderRadius="12px" bg={cardBg} boxShadow="card">
            <Flex justify="space-between" align="center" wrap="wrap" gap={3}>
              <Box>
                <Heading fontSize={{ base: 'lg', md: 'xl' }} color={textColor} fontWeight="800" letterSpacing="-0.02em">
                  Order Details
                </Heading>
                <Text fontSize="xs" color={mutedColor} mt={1} className="tabular-nums">ID: {order.id}</Text>
                <Text fontSize="xs" color={mutedColor} className="tabular-nums">
                  {orderDate?.toDate ? orderDate.toDate().toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' }) : 'N/A'}
                </Text>
              </Box>
              <HStack spacing={2.5} flexWrap="wrap">
                <Badge
                  borderRadius="6px"
                  px={3}
                  py={1}
                  fontSize="xs"
                  fontWeight="700"
                  colorScheme={status === 'Placed' ? 'blue' : status === 'Processing' ? 'purple' : status === 'Shipped' ? 'orange' : status === 'Delivered' ? 'green' : status === 'Cancelled' ? 'red' : 'gray'}
                >
                  {status}
                </Badge>
                {showCompletePaymentCta && (
                  <Button size="sm" variant="solid" onClick={() => navigate(`/order-payment/${catalogueId}/${orderId}`)}>
                    Complete Payment
                  </Button>
                )}
                {canCancelOrder && (
                  <Button size="sm" variant="outline" colorScheme="red" onClick={handleCancelOrder} isLoading={cancelOrderLoading}>
                    Cancel Order
                  </Button>
                )}
              </HStack>
            </Flex>
          </Box>

          {/* Progress Stepper */}
          <Box p={6} borderWidth="1px" borderColor={borderColor} borderRadius="12px" bg={cardBg} boxShadow="card">
            <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.08em" mb={5}>
              Order Progress
            </Text>

            <Box position="relative">
              {/* Track BG */}
              <Box position="absolute" top="16px" left="0" w="full" h="3px" bg={altBg} borderRadius="full" zIndex={0} />
              {/* Active */}
              <Box
                position="absolute"
                top="16px"
                left="0"
                w={isCancelled ? '0%' : currentIdx === 0 ? '10%' : currentIdx === 1 ? '40%' : currentIdx === 2 ? '70%' : currentIdx === 3 ? '100%' : '0%'}
                h="3px"
                bg={isCancelled ? 'red.400' : accentColor}
                borderRadius="full"
                transition="width 0.8s ease"
              />

              <Flex justify="space-between" position="relative" zIndex={1}>
                {steps.map((step, index) => {
                  const isCompleted = currentIdx >= index;
                  const isCurrent = currentIdx === index;
                  const stepIcons = [FiPackage, FiClock, FiTruck, FiCheckCircle];

                  return (
                    <VStack key={step} spacing={2} align="center" w="24%">
                      <Flex
                        w={8} h={8}
                        borderRadius="full"
                        bg={isCancelled ? (index === 0 ? 'red.500' : altBg) : (isCompleted ? accentColor : altBg)}
                        color={isCompleted || (isCancelled && index === 0) ? 'white' : mutedColor}
                        align="center" justify="center"
                        transition="all 0.2s"
                        boxShadow={isCurrent && !isCancelled ? '0 0 0 4px rgba(29,78,216,0.18)' : 'none'}
                      >
                        {isCompleted ? <Icon as={FiCheck} boxSize={3.5} /> : <Icon as={stepIcons[index]} boxSize={3.5} />}
                      </Flex>
                      <Text fontSize="xs" fontWeight={isCurrent ? "700" : "500"} color={isCurrent ? textColor : mutedColor} textAlign="center">
                        {step}
                      </Text>
                    </VStack>
                  );
                })}
              </Flex>

              {isCancelled && (
                <Center mt={5}>
                  <Badge colorScheme="red" borderRadius="6px" px={3} py={1} fontSize="xs" fontWeight="700">
                    ORDER CANCELLED
                  </Badge>
                </Center>
              )}
            </Box>
          </Box>

          {/* Items */}
          <Box>
            <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.08em" mb={3} className="tabular-nums">
              Items ({items.length})
            </Text>
            <VStack spacing={3} align="stretch">
              {items.map((item, index) => {
                const priceDetails = item.priceDetails || {};
                const variantOptions = item.variant?.options ? Object.entries(item.variant.options).map(([key, value]) => `${key}: ${value}`).join(', ') : '';

                return (
                  <Flex
                    key={`${item.productId}-${index}`}
                    p={4}
                    borderWidth="1px"
                    borderColor={borderColor}
                    borderRadius="12px"
                    bg={cardBg}
                    align="center"
                    gap={4}
                    direction={{ base: 'column', sm: 'row' }}
                  >
                    <Image
                      src={item.imageUrl || item.variant?.imageUrl}
                      alt={item.title || 'Order item'}
                      boxSize={{ base: "60px", md: "70px" }}
                      objectFit="cover"
                      borderRadius="8px"
                      fallbackSrc={PRODUCT_FALLBACK_IMAGE}
                      flexShrink={0}
                    />
                    <Box flex="1" w="full">
                      <Text fontWeight="600" fontSize="sm" color={textColor} noOfLines={1}>{item.title}</Text>
                      {variantOptions && <Text fontSize="xs" color={mutedColor}>{variantOptions}</Text>}
                      <Text fontSize="xs" color={mutedColor} className="tabular-nums">Qty: {item.quantity}</Text>
                      {priceDetails.taxAmountUnit > 0 ? (
                      <Tooltip
                        label={`Unit: ${formatCurrency(priceDetails.effectiveUnitPricePreTax)} + Tax: ${formatCurrency(priceDetails.taxAmountUnit)} = ${formatCurrency(priceDetails.finalUnitPriceWithTax)}`}
                        placement='bottom-start' hasArrow
                      >
                        <Text fontSize="xs" color={mutedColor} cursor="help" mt={0.5} className="tabular-nums">
                          {formatCurrency(priceDetails.finalUnitPriceWithTax)} / unit
                        </Text>
                      </Tooltip>
                      ) : (
                        <Text fontSize="xs" color={mutedColor} mt={0.5} className="tabular-nums">
                          {formatCurrency(priceDetails.finalUnitPriceWithTax)} / unit
                        </Text>
                      )}
                    </Box>
                    <VStack align="end" spacing={0} flexShrink={0}>
                      <Text fontWeight="700" fontSize="sm" color={priceColor} className="tabular-nums">{formatCurrency(priceDetails.lineItemTotal)}</Text>
                      {priceDetails.lineItemTax > 0 && (
                        <Text fontSize="xs" color={mutedColor} className="tabular-nums">Tax: {formatCurrency(priceDetails.lineItemTax)}</Text>
                      )}
                    </VStack>
                  </Flex>
                );
              })}
            </VStack>
          </Box>

          {/* Summary */}
          <SimpleGrid columns={{ base: 1, md: 2 }} spacing={4}>
            <Box p={5} borderWidth="1px" borderColor={borderColor} borderRadius="12px" bg={cardBg} boxShadow="card">
              <HStack spacing={2} mb={3}>
                <Icon as={FiMapPin} color={accentColor} boxSize={4} />
                <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.06em">Shipping Address</Text>
              </HStack>
              <VStack align="start" spacing={1} fontSize="sm" color={textColor}>
                <Text fontWeight="600">{shippingAddress.name}</Text>
                <Text color={mutedColor}>{shippingAddress.address}</Text>
                <Text color={mutedColor}>{shippingAddress.city}, {shippingAddress.pincode}</Text>
                <Text color={mutedColor} className="tabular-nums">Phone: {shippingAddress.phone}</Text>
                {order.transportName && (
                  <Text color={mutedColor} mt={2}>
                    <Text as="span" fontWeight="600" color={textColor}>Transport: </Text>
                    {order.transportName}
                  </Text>
                )}
              </VStack>
            </Box>
            <Box p={5} borderWidth="1px" borderColor={borderColor} borderRadius="12px" bg={cardBg} boxShadow="card">
              <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.06em" mb={3}>
                Order Totals
              </Text>
              <VStack align="stretch" spacing={2} fontSize="sm">
                <Flex justify="space-between"><Text color={mutedColor}>Subtotal</Text><Text fontWeight="600" color={textColor} className="tabular-nums">{formatCurrency(orderSubtotal)}</Text></Flex>
                {rewardDiscount > 0 && (
                  <Box>
                    <Flex justify="space-between" align="start">
                      <Text color={mutedColor}>Reward Discount</Text>
                      <Text fontWeight="700" color={successColor} className="tabular-nums">-{formatCurrency(rewardDiscount)}</Text>
                    </Flex>
                    {rewardRedeemed?.title && (
                      <Text fontSize="xs" color={mutedColor} mt={1} textAlign="right">
                        {rewardRedeemed.title}{rewardRedeemed.type ? ` • ${rewardRedeemed.type.replace('_', ' ')}` : ''}
                      </Text>
                    )}
                  </Box>
                )}
                {orderTax > 0 && (
                  <Flex justify="space-between"><Text color={mutedColor}>Tax</Text><Text fontWeight="600" color={textColor} className="tabular-nums">{formatCurrency(orderTax)}</Text></Flex>
                )}
                <Divider borderColor={borderColor} />
                <Flex justify="space-between" pt={1}>
                  <Text fontWeight="700" color={textColor}>Total</Text>
                  <Text fontWeight="800" fontSize="lg" color={priceColor} className="tabular-nums">{formatCurrency(totalAmount)}</Text>
                </Flex>
              </VStack>
            </Box>
          </SimpleGrid>

          {/* B2B Payment Panel */}
          {paymentOrderId && (
            <Box p={5} borderWidth="1px" borderColor={borderColor} borderRadius="12px" bg={cardBg} boxShadow="card">
              <VStack align="stretch" spacing={3}>
                <HStack justify="space-between" align="start">
                  <Box>
                    <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.06em">
                      Payment Tracking
                    </Text>
                    <Text fontSize="xs" color={mutedColor} mt={1} className="tabular-nums">Payment Order ID: {paymentOrderId}</Text>
                  </Box>
                  <Badge borderRadius="6px" colorScheme={paymentInfo?.paymentStatus === 'RECONCILED' ? 'green' : paymentInfo?.paymentStatus === 'DISPUTED' ? 'red' : 'blue'}>
                    {paymentInfo?.paymentStatus || order.paymentStatus || 'PENDING'}
                  </Badge>
                </HStack>

                {order.paymentUniquePayableAmount && (
                  <Text fontSize="sm" fontWeight="600" color={textColor} className="tabular-nums">Payable: {formatCurrency(Number(order.paymentUniquePayableAmount || 0))}</Text>
                )}

                {order.paymentUpiDeepLink && (
                  <Link href={order.paymentUpiDeepLink} color={accentColor} fontWeight="600" isExternal w="fit-content">
                    Open UPI App
                  </Link>
                )}

                <FormControl isRequired>
                  <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Payment Screenshot (Required)</FormLabel>
                  {paymentProofPreview ? (
                    <Box position="relative" w="fit-content" borderRadius="10px" overflow="hidden" borderWidth="1px" borderColor={borderColor}>
                      <Image src={paymentProofPreview} alt="Payment proof" maxW="280px" />
                      <Button
                        size="xs"
                        colorScheme="red"
                        borderRadius="full"
                        position="absolute"
                        top={2}
                        right={2}
                        aria-label="Remove payment proof"
                        onClick={handleRemovePaymentProof}
                      >
                        <FiX />
                      </Button>
                    </Box>
                  ) : (
                    <Button
                      variant="outline"
                      leftIcon={<FiUpload />}
                      onClick={() => document.getElementById('payment-proof-upload-track').click()}
                      isDisabled={paymentProofUploading}
                    >
                      Upload Screenshot
                    </Button>
                  )}
                  <Input
                    id="payment-proof-upload-track"
                    type="file"
                    accept="image/*"
                    onChange={handlePaymentProofSelect}
                    display="none"
                  />
                  <Text fontSize="xs" color={mutedColor} mt={1}>
                    Upload screenshot is mandatory. UTR is optional.
                  </Text>
                </FormControl>

                <FormControl>
                  <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>UTR Number (Optional, 12 digits)</FormLabel>
                  <Input
                    value={utrInput}
                    onChange={(e) => setUtrInput(e.target.value.replace(/\D/g, '').slice(0, 12))}
                    placeholder="Enter UTR (optional)"
                    maxLength={12}
                  />
                </FormControl>

                <HStack spacing={2} flexWrap="wrap">
                  <Button size="sm" variant="solid" onClick={() => handlePaymentAction('submit')} isDisabled={!canSubmitUtr || paymentProofUploading} isLoading={paymentActionLoading || paymentProofUploading}>
                    Submit Payment Proof
                  </Button>
                  <Button size="sm" variant="outline" colorScheme="orange" onClick={() => handlePaymentAction('correct')} isDisabled={!canCorrectUtr} isLoading={paymentActionLoading}>
                    Correct UTR
                  </Button>
                  <Button size="sm" variant="ghost" onClick={() => syncPaymentStatus(paymentOrderId, order.id, catalogueId)} isLoading={paymentActionLoading}>
                    Refresh Status
                  </Button>
                </HStack>
              </VStack>
            </Box>
          )}

          {!paymentOrderId && hasPaymentSetupFailure && (
            <Alert status="warning" borderRadius="10px">
              <AlertIcon />
              <Box>
                <AlertTitle>Payment setup pending</AlertTitle>
                <AlertDescription>
                  {order.paymentIntegrationError || 'Payment is not set up for this order yet.'}
                </AlertDescription>
                <Button mt={3} size="sm" variant="solid" onClick={() => navigate(`/order-payment/${catalogueId}/${orderId}`)}>
                  Open Payment Screen
                </Button>
              </Box>
            </Alert>
          )}

          {/* Contact Support — shown when payment has progressed beyond PENDING */}
          {paymentInProgress && (
            <Box p={5} borderWidth="1px" borderColor={borderColor} borderRadius="12px" bg={cardBg} boxShadow="card">
              <HStack spacing={2} mb={3}>
                <Icon as={FiAlertTriangle} color="orange.400" boxSize={4} />
                <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.06em">
                  Need Help?
                </Text>
              </HStack>
              <Text fontSize="sm" color={mutedColor} mb={4}>
                Payment has been initiated. If you need to cancel or have any issues, please contact the store directly.
              </Text>
              <Flex gap={3} flexWrap="wrap">
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => navigate('/contact')}
                  leftIcon={<Icon as={FiPhone} />}
                >
                  Contact Support
                </Button>
                {supportWhatsapp && (
                  <Button
                    size="sm"
                    as="a"
                    href={`https://wa.me/${supportWhatsapp.replace(/\D/g, '')}?text=${encodeURIComponent(`Hi! I need help with my order ${order.id}. Payment status: ${effectivePaymentStatus}.`)}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    bg="#25D366"
                    color="white"
                    _hover={{ bg: '#1DA851' }}
                    leftIcon={<Icon as={FiMessageCircle} />}
                  >
                    WhatsApp Support
                  </Button>
                )}
              </Flex>
            </Box>
          )}
        </VStack>
      </Container>
    </Box>
  );
};

export default OrderTrackingPage;