import React, { useMemo, useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import { db } from '../firebase';
import { collectionGroup, query, where, getDocs, orderBy } from 'firebase/firestore';
import {
  Container, Heading, VStack, Box, Text, Center, Flex,
  Button, useColorModeValue, Icon, HStack, Badge, Input, InputGroup, InputLeftElement
} from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { FiPackage, FiTruck, FiCheckCircle, FiClock, FiShoppingBag, FiChevronRight, FiAlertCircle, FiSearch } from 'react-icons/fi';
import SpinnerComponent from '../components/Spinner';
import SeoHead from '../components/SeoHead';

const formatCurrency = (amount) => `₹${(amount || 0).toFixed(2)}`;

const STATUS_FILTERS = ['All', 'Placed', 'Processing', 'Shipped', 'Delivered', 'Cancelled'];

const isCancelledStatus = (status) => ['Cancelled', 'CANCELLED_BY_BUYER', 'cancelled'].includes(String(status || ''));

const getStatusConfig = (status) => {
  switch (status) {
    case 'Placed': return { icon: FiPackage, color: 'blue' };
    case 'Processing': return { icon: FiClock, color: 'purple' };
    case 'Shipped': return { icon: FiTruck, color: 'orange' };
    case 'Delivered': return { icon: FiCheckCircle, color: 'green' };
    case 'Cancelled':
    case 'cancelled': return { icon: FiAlertCircle, color: 'red' };
    case 'CANCELLED_BY_BUYER': return { icon: FiAlertCircle, color: 'gray' };
    default: return { icon: FiShoppingBag, color: 'gray' };
  }
};

const OrderHistoryPage = () => {
  const { currentUser } = useAuth();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [statusFilter, setStatusFilter] = useState('All');
  const [searchQuery, setSearchQuery] = useState('');

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const mutedBg = useColorModeValue('#EEF2F6', '#222731');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const priceColor = useColorModeValue('#111827', '#F9FAFB');
  const accentColor = useColorModeValue('accent.600', 'accent.400');
  const emptyIconBg = useColorModeValue('#EEF2F6', '#222731');
  const chipActiveBg = useColorModeValue('#111827', '#F3F4F6');
  const chipActiveColor = useColorModeValue('#FFFFFF', '#111827');

  useEffect(() => {
    if (!currentUser) { setLoading(false); setOrders([]); return; }

    const fetchOrders = async () => {
      setLoading(true);
      setError(null);
      try {
        const ordersQuery = query(
          collectionGroup(db, 'orders'),
          where('userId', '==', currentUser.uid),
          orderBy('orderDate', 'desc')
        );
        const querySnapshot = await getDocs(ordersQuery);
        const userOrders = querySnapshot.docs.map(doc => {
          const catalogueId = doc.ref.parent.parent?.id;
          return { id: doc.id, catalogueId: catalogueId || 'unknown', ...doc.data() };
        });

        // Keep cancelled orders visible but pushed below active orders.
        userOrders.sort((a, b) => {
          const aCancelled = isCancelledStatus(a.status);
          const bCancelled = isCancelledStatus(b.status);
          if (aCancelled === bCancelled) {
            const aMs = a.orderDate?.toMillis ? a.orderDate.toMillis() : 0;
            const bMs = b.orderDate?.toMillis ? b.orderDate.toMillis() : 0;
            return bMs - aMs;
          }
          return aCancelled ? 1 : -1;
        });

        setOrders(userOrders);
      } catch (err) {
        console.error("Error fetching orders:", err);
        if (err.code === 'failed-precondition') setError("Database index missing. Please notify admin.");
        else setError("Could not load orders. Please try again.");
      } finally {
        setLoading(false);
      }
    };
    fetchOrders();
  }, [currentUser]);

  const filteredOrders = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return orders.filter((order) => {
      const normalizedStatus = String(order.status || '');
      const matchesStatus =
        statusFilter === 'All' ||
        (statusFilter === 'Cancelled'
          ? isCancelledStatus(normalizedStatus)
          : normalizedStatus === statusFilter);
      const matchesQuery =
        !q ||
        order.id.toLowerCase().includes(q) ||
        (Array.isArray(order.items) && order.items.some((item) => item.title?.toLowerCase().includes(q)));
      return matchesStatus && matchesQuery;
    });
  }, [orders, statusFilter, searchQuery]);

  if (loading) {
    return (
      <>
        <SeoHead title="Your Orders" siteName="EasySell" noindex />
        <SpinnerComponent />
      </>
    );
  }

  if (error) {
    return (
      <Box bg={pageBg} minH="80vh">
        <SeoHead title="Your Orders" siteName="EasySell" noindex />
        <Container maxW="container.lg" py={20} centerContent>
          <VStack spacing={4} p={8} bg={cardBg} borderRadius="12px" borderWidth="1px" borderColor={borderColor} boxShadow="card">
            <Icon as={FiAlertCircle} boxSize={10} color="red.400" />
            <Heading size="md" color={textColor}>Something went wrong</Heading>
            <Text color={mutedColor} textAlign="center" fontSize="sm">{error}</Text>
          </VStack>
        </Container>
      </Box>
    );
  }

  if (!currentUser) {
    return (
      <Box bg={pageBg} minH="80vh">
        <SeoHead title="Your Orders" siteName="EasySell" noindex />
        <Container maxW="container.lg" py={20} centerContent>
          <VStack spacing={4} p={8} bg={cardBg} borderRadius="12px" borderWidth="1px" borderColor={borderColor}>
            <Heading size="md" color={textColor}>Sign in to view orders</Heading>
            <Text color={mutedColor} fontSize="sm">View order status, payment receipts, and delivery details.</Text>
            <Button variant="solid" as={RouterLink} to="/login">Sign in</Button>
          </VStack>
        </Container>
      </Box>
    );
  }

  return (
    <Box minH="100vh" bg={pageBg} py={{ base: 6, md: 10 }}>
      <SeoHead title="Your Orders" siteName="EasySell" noindex />
      <Container maxW="container.lg" px={{ base: 4, md: 6 }}>
        <Flex justify="space-between" align={{ base: 'flex-start', sm: 'center' }} direction={{ base: 'column', sm: 'row' }} gap={3} mb={6}>
          <VStack align="start" spacing={0.5}>
            <Heading fontSize={{ base: 'xl', md: '2xl' }} fontWeight="800" color={textColor} letterSpacing="-0.02em">
              Your Orders
            </Heading>
            <Text color={mutedColor} fontSize="sm">Track purchases, invoices, and payment status</Text>
          </VStack>
          <Button variant="outline" size="sm" as={RouterLink} to="/">
            Browse catalog
          </Button>
        </Flex>

        {orders.length > 0 && (
          <Flex direction={{ base: 'column', md: 'row' }} gap={3} justify="space-between" align={{ base: 'stretch', md: 'center' }} mb={5}>
            <Flex overflowX="auto" gap={2} py={0.5} css={{ '&::-webkit-scrollbar': { display: 'none' }, msOverflowStyle: 'none', scrollbarWidth: 'none' }}>
              {STATUS_FILTERS.map((statusOption) => {
                const active = statusFilter === statusOption;
                return (
                  <Button
                    key={statusOption}
                    size="xs"
                    h="32px"
                    px={3}
                    borderRadius="8px"
                    bg={active ? chipActiveBg : cardBg}
                    color={active ? chipActiveColor : mutedColor}
                    borderWidth="1px"
                    borderColor={active ? chipActiveBg : borderColor}
                    _hover={{ bg: active ? chipActiveBg : mutedBg }}
                    onClick={() => setStatusFilter(statusOption)}
                    fontWeight="600"
                    whiteSpace="nowrap"
                  >
                    {statusOption}
                  </Button>
                );
              })}
            </Flex>

            <InputGroup maxW={{ base: 'full', md: '260px' }}>
              <InputLeftElement pointerEvents="none" h="full">
                <Icon as={FiSearch} color={mutedColor} />
              </InputLeftElement>
              <Input
                aria-label="Search orders"
                placeholder="Order # or item name"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                bg={cardBg}
                borderColor={borderColor}
                borderRadius="8px"
                h="36px"
                fontSize="sm"
              />
            </InputGroup>
          </Flex>
        )}

        {orders.length === 0 ? (
          <Center py={16} px={6} flexDirection="column" bg={cardBg} borderRadius="12px" borderWidth="1px" borderColor={borderColor} boxShadow="card" textAlign="center">
            <Flex w={14} h={14} bg={emptyIconBg} borderRadius="12px" align="center" justify="center" mb={4}>
              <Icon as={FiShoppingBag} w={6} h={6} color={mutedColor} />
            </Flex>
            <Text fontSize="lg" fontWeight="700" color={textColor} mb={1}>No orders yet</Text>
            <Text color={mutedColor} fontSize="sm" mb={5}>You have not placed any orders yet.</Text>
            <Button variant="solid" as={RouterLink} to="/">Browse catalog</Button>
          </Center>
        ) : filteredOrders.length === 0 ? (
          <Center py={14} px={6} flexDirection="column" bg={cardBg} borderRadius="12px" borderWidth="1px" borderColor={borderColor} textAlign="center">
            <Text fontSize="md" fontWeight="700" color={textColor} mb={1}>No matching orders</Text>
            <Text color={mutedColor} fontSize="sm" mb={4}>No orders match your current status filter or search.</Text>
            <Button variant="outline" size="sm" onClick={() => { setStatusFilter('All'); setSearchQuery(''); }}>
              Reset filters
            </Button>
          </Center>
        ) : (
          <VStack spacing={3} align="stretch">
            {filteredOrders.map(order => {
              const { icon: StatusIcon, color: statusColor } = getStatusConfig(order.status);
              const cancelled = isCancelledStatus(order.status);
              const paymentStatus = String(order.paymentStatus || '').toUpperCase();
              const hasPaymentSetupFailure = Boolean(order.paymentIntegrationError);
              const hasPendingPayment = Boolean(order.paymentOrderId) && !['RECONCILED'].includes(paymentStatus);
              const paymentActionRequired = hasPaymentSetupFailure || hasPendingPayment;
              const orderTarget = paymentActionRequired
                ? `/order-payment/${order.catalogueId}/${order.id}`
                : `/order-details/${order.catalogueId}/${order.id}`;
              return (
                <Box
                  key={order.id}
                  p={{ base: 4, md: 5 }}
                  borderRadius="12px"
                  bg={cardBg}
                  borderWidth="1px"
                  borderColor={borderColor}
                  boxShadow="card"
                  opacity={cancelled ? 0.72 : 1}
                  _hover={{ borderColor: cancelled ? borderColor : accentColor, boxShadow: cancelled ? 'card' : 'cardHover' }}
                  transition="border-color 0.16s ease, box-shadow 0.16s ease"
                  as={RouterLink}
                  to={orderTarget}
                >
                  <Flex justify="space-between" align="center" wrap="wrap" gap={3}>
                    <HStack spacing={3}>
                      <Flex w={10} h={10} borderRadius="10px" bg={mutedBg} color={`${statusColor}.500`} align="center" justify="center" flexShrink={0}>
                        <StatusIcon />
                      </Flex>
                      <Box>
                        <Text fontWeight="700" fontSize="sm" color={textColor} className="tabular-nums">
                          #{order.id.slice(0, 8).toUpperCase()}
                        </Text>
                        <Text fontSize="xs" color={mutedColor} className="tabular-nums">
                          {order.items?.length || 0} {order.items?.length === 1 ? 'item' : 'items'} · {order.orderDate?.toDate ? order.orderDate.toDate().toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : 'N/A'}
                        </Text>
                        {cancelled && (
                          <Text fontSize="xs" color={mutedColor} className="tabular-nums">
                            Cancelled {order.cancelledAt?.toDate ? order.cancelledAt.toDate().toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : ''}
                          </Text>
                        )}
                      </Box>
                    </HStack>

                    <HStack spacing={3} flexWrap="wrap">
                      {paymentActionRequired && (
                        <Badge borderRadius="6px" colorScheme="orange" px={2.5} py={0.5} fontSize="xs" fontWeight="700">
                          {hasPaymentSetupFailure ? 'Payment Setup Pending' : 'Payment Due'}
                        </Badge>
                      )}
                      <Badge borderRadius="6px" colorScheme={statusColor} px={2.5} py={0.5} fontSize="xs" fontWeight="600">
                        {order.status || 'Pending'}
                      </Badge>
                      <Text fontSize="md" fontWeight="800" color={priceColor} className="tabular-nums">
                        {formatCurrency(order.totalAmount)}
                      </Text>
                      <Icon as={FiChevronRight} color={mutedColor} />
                    </HStack>
                  </Flex>
                </Box>
              );
            })}
          </VStack>
        )}
      </Container>
    </Box>
  );
};

export default OrderHistoryPage;