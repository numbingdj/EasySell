import React, { useState, useEffect } from 'react';
import {
  Container, Heading, VStack, Box, Text, useColorModeValue, Icon, Flex, Center,
  HStack, Badge, Skeleton, SimpleGrid, Button, Table, Thead, Tbody, Tr, Th, Td, useToast
} from '@chakra-ui/react';
import { collection, getDocs } from 'firebase/firestore';
import { db } from '../firebase';
import { useAuth } from '../context/AuthContext';
import { FiStar, FiGift, FiArrowLeft, FiTrendingUp } from 'react-icons/fi';
import { useNavigate } from 'react-router-dom';
import SeoHead from '../components/SeoHead';

const RewardsPage = () => {
  const navigate = useNavigate();
  const toast = useToast();
  const { currentUser, storeConfig, effectiveStoreHandle, buyerPoints, createCustomRewardClaim, cancelCustomRewardClaim, selectRedeemReward, fetchCustomRewardClaimStatusMap } = useAuth();
  const [rewardItems, setRewardItems] = useState([]);
  const [loading, setLoading] = useState(true);
  const [submittingRewardId, setSubmittingRewardId] = useState(null);
  const [cancellingRewardId, setCancellingRewardId] = useState(null);
  const [claimStatusMap, setClaimStatusMap] = useState({});


  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const cardBorder = useColorModeValue('#DCE2EA', '#2A303C');
  const mutedBg = useColorModeValue('#EEF2F6', '#222731');
  const accentSoftBg = useColorModeValue('#EFF6FF', 'rgba(59, 130, 246, 0.14)');
  const accentColor = useColorModeValue('accent.600', 'accent.400');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');

  useEffect(() => {
    const fetchRewards = async () => {
      const sellerUid = storeConfig?.uid;
      if (!sellerUid) { setLoading(false); return; }

      try {
        const itemsRef = collection(db, 'users', sellerUid, 'reward_items');
        const itemsSnap = await getDocs(itemsRef);
        const items = itemsSnap.docs
          .map(d => ({ id: d.id, sellerUid, ...d.data() }))
          .filter(item => item.active !== false);
        setRewardItems(items);
      } catch (err) {
        console.error("Error fetching rewards:", err);
      }
      setLoading(false);
    };
    fetchRewards();
  }, [storeConfig?.uid, effectiveStoreHandle]);

  useEffect(() => {
    const loadClaimStatuses = async () => {
      if (!currentUser) {
        setClaimStatusMap({});
        return;
      }
      try {
        const map = await fetchCustomRewardClaimStatusMap();
        setClaimStatusMap(map || {});
      } catch (err) {
        console.error('Error fetching claim statuses:', err);
      }
    };
    loadClaimStatuses();
  }, [currentUser, fetchCustomRewardClaimStatusMap]);

  const points = buyerPoints?.points || 0;
  const totalEarned = buyerPoints?.totalEarned || 0;
  const transactions = buyerPoints?.transactions || [];
  const rewardsEnabled = storeConfig?.rewardsEnabled;
  const ppr = storeConfig?.rewardsPointsPerRupee || 1;
  const storeTitle = storeConfig?.businessName || storeConfig?.storeName || effectiveStoreHandle || 'EasySell';

  const isDiscountType = (type) => type === 'percent_off' || type === 'flat_off';

  const handleRewardClaim = async (reward) => {
    if (!currentUser) {
      toast({ title: 'Please sign in first', status: 'warning', duration: 2500, isClosable: true });
      navigate('/login', { state: { from: { pathname: '/rewards' } } });
      return;
    }

    const pointsCost = Number(reward.pointsCost || 0);
    if (points < pointsCost) {
      toast({ title: `Need ${pointsCost - points} more points`, status: 'warning', duration: 2500, isClosable: true });
      return;
    }

    if (reward.type === 'custom') {
      setSubmittingRewardId(reward.id);
      try {
        await createCustomRewardClaim(reward);
        const map = await fetchCustomRewardClaimStatusMap();
        setClaimStatusMap(map || {});
        toast({
          title: 'Claim request submitted',
          description: 'Seller will review and approve this custom reward.',
          status: 'success',
          duration: 3500,
          isClosable: true,
        });
      } catch (err) {
        toast({ title: 'Claim failed', description: err.message, status: 'error', duration: 3500, isClosable: true });
      } finally {
        setSubmittingRewardId(null);
      }
      return;
    }

    if (!isDiscountType(reward.type)) {
      toast({ title: 'This reward can only be handled by seller review.', status: 'info', duration: 3000, isClosable: true });
      return;
    }

    selectRedeemReward(reward);
    toast({ title: 'Reward selected', description: 'You can redeem it in checkout.', status: 'success', duration: 2500, isClosable: true });
    navigate('/checkout', { state: { preselectedRewardId: reward.id } });
  };

  const handleCancelClaim = async (reward, claimInfo) => {
    if (!currentUser) {
      toast({ title: 'Please sign in first', status: 'warning', duration: 2500, isClosable: true });
      return;
    }
    if (!claimInfo?.docId) {
      toast({ title: 'Unable to cancel this request.', status: 'error', duration: 2500, isClosable: true });
      return;
    }

    setCancellingRewardId(reward.id);
    try {
      await cancelCustomRewardClaim(claimInfo.docId, reward.id);
      const map = await fetchCustomRewardClaimStatusMap();
      setClaimStatusMap(map || {});
      toast({
        title: 'Claim request cancelled',
        description: 'Points have been adjusted for this cancelled request.',
        status: 'success',
        duration: 3500,
        isClosable: true,
      });
    } catch (err) {
      toast({ title: 'Cancel failed', description: err.message, status: 'error', duration: 3500, isClosable: true });
    } finally {
      setCancellingRewardId(null);
    }
  };

  if (!rewardsEnabled) {
    return (
      <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 12 }}>
        <SeoHead
          title="Buyer Rewards"
          siteName={storeTitle}
          description={`Rewards program details for ${storeTitle}.`}
          canonicalPath="/rewards"
          noindex
        />
        <Container maxW="container.sm">
          <Button variant="ghost" leftIcon={<FiArrowLeft />} mb={6} onClick={() => navigate(-1)} color={mutedColor}>Back</Button>
          <Center py={20}>
            <VStack>
              <Icon as={FiGift} w={12} h={12} color={mutedColor} opacity={0.4} />
              <Text color={mutedColor} fontSize="sm">Rewards program is not available for this store.</Text>
            </VStack>
          </Center>
        </Container>
      </Box>
    );
  }

  return (
    <Box bg={pageBg} minH="100vh" py={{ base: 4, md: 8 }}>
      <SeoHead
        title="Buyer Rewards"
        siteName={storeTitle}
        description={`Earn and redeem loyalty rewards on purchases from ${storeTitle}.`}
        canonicalPath="/rewards"
      />
      <Container maxW="container.md" px={{ base: 4, md: 6 }}>
        <Button variant="ghost" leftIcon={<FiArrowLeft />} mb={4} onClick={() => navigate(-1)} color={mutedColor} _hover={{ color: textColor }}>
          Back
        </Button>

        {/* Points Balance Header */}
        <Box
          bg={cardBg}
          borderWidth="1px"
          borderColor={cardBorder}
          borderRadius="12px"
          boxShadow="card"
          p={{ base: 6, md: 8 }}
          mb={6}
        >
          <Flex
            direction={{ base: 'column', sm: 'row' }}
            justify="space-between"
            align={{ base: 'flex-start', sm: 'center' }}
            gap={4}
          >
            <Box>
              <HStack spacing={2.5} mb={2}>
                <Center boxSize={8} borderRadius="8px" bg={accentSoftBg} color={accentColor}>
                  <Icon as={FiStar} boxSize={4} />
                </Center>
                <Text fontSize="xs" color={mutedColor} textTransform="uppercase" letterSpacing="0.08em" fontWeight="700">
                  Points Balance
                </Text>
              </HStack>
              <Heading size={{ base: 'xl', md: '2xl' }} color={textColor} className="tabular-nums">
                {currentUser ? `${points.toLocaleString()} pts` : '0 pts'}
              </Heading>
              <Text mt={1.5} fontSize="xs" color={mutedColor} className="tabular-nums">
                Earn {ppr} point{ppr !== 1 ? 's' : ''} per ₹1 spent
              </Text>
            </Box>

            {currentUser ? (
              <Badge bg={mutedBg} color={textColor} px={3} py={1.5} borderRadius="8px" fontSize="xs" fontWeight="600" className="tabular-nums">
                <Icon as={FiTrendingUp} mr={1.5} />
                {totalEarned.toLocaleString()} earned all time
              </Badge>
            ) : (
              <VStack spacing={2.5} align={{ base: 'flex-start', sm: 'flex-end' }}>
                <Text fontSize="xs" color={mutedColor}>Sign in to earn points and claim rewards</Text>
                <HStack spacing={2}>
                  <Button size="sm" variant="solid" onClick={() => navigate('/login')}>Sign in</Button>
                  <Button size="sm" variant="outline" onClick={() => navigate('/signup')}>Create account</Button>
                </HStack>
              </VStack>
            )}
          </Flex>
        </Box>

        {loading ? (
          <SimpleGrid columns={{ base: 1, md: 2 }} spacing={4}>
            {[1, 2, 3].map(i => <Skeleton key={i} h="140px" borderRadius="12px" />)}
          </SimpleGrid>
        ) : (
          <>
            {/* Available Rewards */}
            {rewardItems.length > 0 && (
              <Box mb={8}>
                <Heading size="md" color={textColor} mb={4}>Available Rewards</Heading>
                <SimpleGrid columns={{ base: 1, md: 2 }} spacing={4}>
                  {rewardItems.map(item => {
                    const canAfford = points >= (item.pointsCost || 0);
                    const claimInfo = claimStatusMap[item.id];
                    const claimStatus = claimInfo?.status;
                    const isCustom = item.type === 'custom';
                    const customClaimLocked = isCustom && (claimStatus === 'pending' || claimStatus === 'approved');
                    const canCancelPending = isCustom && claimStatus === 'pending';
                    return (
                      <Box
                        key={item.id}
                        bg={cardBg}
                        borderWidth="1px"
                        borderColor={canAfford ? accentColor : cardBorder}
                        borderRadius="12px"
                        boxShadow="card"
                        p={5}
                        transition="border-color 0.16s ease, box-shadow 0.16s ease"
                        _hover={{ boxShadow: 'cardHover' }}
                      >
                        <Flex justify="space-between" align="center" mb={3}>
                          <Center boxSize={9} borderRadius="8px" bg={canAfford ? accentSoftBg : mutedBg} color={canAfford ? accentColor : mutedColor}>
                            <Icon as={FiGift} boxSize={4} />
                          </Center>
                          <Badge colorScheme={canAfford ? 'blue' : 'gray'} borderRadius="6px" px={2.5} py={0.5} className="tabular-nums">
                            {item.pointsCost} pts
                          </Badge>
                        </Flex>
                        <Text fontWeight="700" color={textColor} fontSize="md">{item.title}</Text>
                        {item.description && (
                          <Text fontSize="xs" color={mutedColor} mt={1}>{item.description}</Text>
                        )}
                        <HStack spacing={2} mt={2.5} flexWrap="wrap">
                          <Badge colorScheme={
                            item.type === 'percent_off' ? 'green' :
                            item.type === 'flat_off' ? 'blue' :
                            item.type === 'free_shipping' ? 'orange' : 'purple'
                          } variant="subtle" fontSize="xs" borderRadius="6px">
                            {item.type === 'percent_off' ? `${item.value}% Off` :
                             item.type === 'flat_off' ? `₹${item.value} Off` :
                             item.type === 'free_shipping' ? 'Free Shipping' : 'Custom Reward'}
                          </Badge>
                          {isCustom && claimStatus && (
                            <Badge colorScheme={
                              claimStatus === 'approved' ? 'green' :
                              claimStatus === 'fulfilled' ? 'blue' :
                              claimStatus === 'rejected' ? 'red' :
                              claimStatus === 'cancelled' ? 'gray' : 'orange'
                            } variant="subtle" fontSize="xs" borderRadius="6px">
                              Status: {claimStatus}
                            </Badge>
                          )}
                        </HStack>
                        {!canAfford && (
                          <Text fontSize="xs" color="orange.400" mt={2} className="tabular-nums">Need {(item.pointsCost || 0) - points} more points</Text>
                        )}
                        <Button
                          mt={3.5}
                          size="sm"
                          w="full"
                          variant={canAfford ? 'solid' : 'outline'}
                          isDisabled={!canAfford || customClaimLocked}
                          isLoading={submittingRewardId === item.id}
                          onClick={() => handleRewardClaim(item)}
                        >
                          {item.type === 'custom'
                            ? (customClaimLocked ? 'Claim In Progress' : 'Send Claim Request')
                            : 'Use in Checkout'}
                        </Button>
                        {canCancelPending && (
                          <Button
                            mt={2}
                            size="sm"
                            w="full"
                            variant="outline"
                            colorScheme="red"
                            isLoading={cancellingRewardId === item.id}
                            onClick={() => handleCancelClaim(item, claimInfo)}
                          >
                            Cancel Pending Request
                          </Button>
                        )}
                      </Box>
                    );
                  })}
                </SimpleGrid>
              </Box>
            )}

            {/* Transaction History */}
            {transactions.length > 0 && (
              <Box bg={cardBg} borderWidth="1px" borderColor={cardBorder} borderRadius="12px" boxShadow="card" p={5}>
                <Heading size="sm" color={textColor} mb={4}>Points History</Heading>
                <Table size="sm" variant="simple">
                  <Thead>
                    <Tr>
                      <Th>Date</Th>
                      <Th>Type</Th>
                      <Th isNumeric>Points</Th>
                    </Tr>
                  </Thead>
                  <Tbody>
                    {transactions.slice(-10).reverse().map((tx, i) => (
                      <Tr key={i}>
                        <Td fontSize="xs" color={mutedColor} className="tabular-nums">
                          {tx.date?.toDate ? tx.date.toDate().toLocaleDateString() : 'N/A'}
                        </Td>
                        <Td>
                          <Badge
                            colorScheme={tx.type === 'earn' || tx.type === 'refund_on_cancel' ? 'green' : 'red'}
                            variant="subtle"
                            fontSize="xs"
                            borderRadius="6px"
                          >
                            {tx.type === 'earn' ? 'Earned' : tx.type === 'refund_on_cancel' ? 'Refunded' : 'Redeemed'}
                          </Badge>
                        </Td>
                        <Td isNumeric fontWeight="600" className="tabular-nums" color={tx.type === 'earn' || tx.type === 'refund_on_cancel' ? 'green.500' : 'red.500'}>
                          {tx.type === 'earn' || tx.type === 'refund_on_cancel' ? '+' : ''}{tx.amount}
                        </Td>
                      </Tr>
                    ))}
                  </Tbody>
                </Table>
              </Box>
            )}

            {rewardItems.length === 0 && transactions.length === 0 && (
              <Center py={10}>
                <VStack>
                  <Icon as={FiGift} w={10} h={10} color={mutedColor} opacity={0.4} />
                  <Text color={mutedColor} fontSize="sm">No rewards available yet. Keep shopping to earn points!</Text>
                </VStack>
              </Center>
            )}
          </>
        )}
      </Container>
    </Box>
  );
};

export default RewardsPage;
