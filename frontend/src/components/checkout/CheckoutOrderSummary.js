import React from 'react';
import {
  Alert,
  AlertDescription,
  AlertIcon,
  AlertTitle,
  Badge,
  Box,
  Button,
  Divider,
  Flex,
  HStack,
  Icon,
  IconButton,
  Input,
  Text,
  VStack,
} from '@chakra-ui/react';
import { FiGift, FiMinus, FiPlus, FiShoppingBag, FiStar } from 'react-icons/fi';
import { isDiscountReward } from '../../utils/rewardDiscount';

const CheckoutOrderSummary = ({
  itemCount,
  paymentReadinessLoading,
  paymentReadiness,
  cartItems,
  billingMode,
  updateQuantity,
  toast,
  storeConfig,
  rewardsEnabled,
  currentPoints,
  rewardsLoading,
  availableRewards,
  selectedReward,
  suggestedRewardById,
  topSuggestedRewardId,
  clearRedeemReward,
  selectRedeemReward,
  rewardDiscount,
  displayGrandTotal,
  cartSubtotal,
  cartTotalTax,
  onBrowseRewards,
  formatCurrency,
  colors,
}) => {
  const {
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
    rewardBannerBg,
    rewardBannerText,
  } = colors;

  return (
    <Box gridColumn={{ lg: 'span 2' }}>
      <VStack
        spacing={4}
        align="stretch"
        p={6}
        borderWidth="1px"
        borderColor={borderColor}
        borderRadius="12px"
        bg={cardBg}
        boxShadow="card"
        position="sticky"
        top="80px"
      >
        <HStack spacing={3}>
          <Flex w={8} h={8} bg={stepBg} borderRadius="8px" align="center" justify="center">
            <Icon as={FiShoppingBag} color={stepActiveColor} boxSize={4} />
          </Flex>
          <Text fontSize="sm" fontWeight="700" color={textColor} textTransform="uppercase" letterSpacing="0.06em">
            Order Summary
          </Text>
          <Badge borderRadius="6px" colorScheme="gray" ml="auto" className="tabular-nums">{itemCount} {itemCount === 1 ? 'item' : 'items'}</Badge>
        </HStack>

        <Divider borderColor={borderColor} />

        <Box>
          {paymentReadinessLoading && (
            <Alert status="info" borderRadius="10px" mb={2}>
              <AlertIcon />
              <AlertDescription fontSize="sm">Checking payment route availability...</AlertDescription>
            </Alert>
          )}

          {!paymentReadinessLoading && paymentReadiness?.ready === true && (
            <Alert status="success" borderRadius="10px" mb={2}>
              <AlertIcon />
              <AlertDescription fontSize="sm">Instant payment route is available for this order amount.</AlertDescription>
            </Alert>
          )}

          {!paymentReadinessLoading && paymentReadiness?.ready === false && (
            <Alert status={paymentReadiness.retryable ? 'warning' : 'info'} borderRadius="10px" mb={2}>
              <AlertIcon />
              <Box>
                <AlertTitle fontSize="sm">Payment route currently limited</AlertTitle>
                <AlertDescription fontSize="sm">
                  {paymentReadiness.message || 'Payment setup may need retry after order placement.'}
                  {paymentReadiness.code ? ` (${paymentReadiness.code})` : ''}
                </AlertDescription>
              </Box>
            </Alert>
          )}
        </Box>

        <VStack spacing={3} align="stretch">
          {cartItems.map((item) => {
            const lineTotal = billingMode === 'withBill'
              ? item.priceDetails.lineItemTotal
              : item.priceDetails.lineItemSubtotal;
            return (
              <HStack key={item.cartId} justify="space-between" fontSize="sm" align="start">
                <Box flex={1}>
                  <Text fontWeight="600" noOfLines={1} color={textColor} fontSize="sm">{item.title}</Text>
                  <Text fontSize="xs" color={mutedColor} mb={1}>
                    {item.variant ? Object.values(item.variant.options).join('/') : ''}
                  </Text>
                  <HStack
                    spacing={0}
                    borderWidth="1px"
                    borderColor={borderColor}
                    borderRadius="8px"
                    overflow="hidden"
                    w="fit-content"
                    mt={1}
                  >
                    <IconButton
                      icon={<FiMinus size="12px" />}
                      size="xs"
                      aria-label="Decrease"
                      variant="ghost"
                      color={textColor}
                      onClick={() => updateQuantity(item.cartId, item.quantity - 1)}
                      isDisabled={item.quantity <= 1 && item.productData?.minOrderQty <= 1}
                      h="24px"
                      w="28px"
                    />
                    <Input
                      type="number"
                      key={`qty-${item.cartId}-${item.quantity}`}
                      defaultValue={item.quantity}
                      onBlur={(e) => {
                        let val = parseInt(e.target.value, 10);
                        const minQty = item.productData?.minOrderQty || 1;
                        if (Number.isNaN(val) || val < minQty) {
                          val = minQty;
                          toast({
                            title: `Minimum Order Quantity is ${minQty}`,
                            status: 'info',
                            duration: 3000,
                            isClosable: true,
                            position: 'top-right',
                          });
                        }
                        updateQuantity(item.cartId, val);
                      }}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') e.target.blur();
                      }}
                      w="40px"
                      h="24px"
                      textAlign="center"
                      fontSize="xs"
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
                      icon={<FiPlus size="12px" />}
                      size="xs"
                      aria-label="Increase"
                      variant="ghost"
                      color={textColor}
                      onClick={() => updateQuantity(item.cartId, item.quantity + 1)}
                      isDisabled={(() => {
                        if (storeConfig?.inventoryTracking === false) return false;
                        const maxStock = item.productData?.availableQuantity;
                        if (maxStock > 0 && maxStock !== -1 && !item.productData?.allowBackorders) {
                          return item.quantity >= maxStock;
                        }
                        return false;
                      })()}
                      h="24px"
                      w="28px"
                    />
                  </HStack>
                </Box>
                <Text fontWeight="700" whiteSpace="nowrap" color={priceColor} fontSize="sm" mt={1}>
                  {formatCurrency(lineTotal)}
                </Text>
              </HStack>
            );
          })}
        </VStack>

        <Divider borderColor={borderColor} />

        {rewardsEnabled && (
          <Box bg={cardBg} borderRadius="12px" p={4} mb={2} borderWidth="1px" borderColor={borderColor}>
            <HStack mb={1.5} justify="space-between">
              <HStack spacing={2}>
                <Icon as={FiGift} color={stepActiveColor} />
                <Text fontSize="sm" fontWeight="700" color={textColor}>Rewards & Discounts</Text>
              </HStack>
              <Badge colorScheme="gray" borderRadius="full" fontSize="xs" px={2.5} py={1}>{currentPoints} pts</Badge>
            </HStack>
            <Text fontSize="xs" color={mutedColor} mb={3}>Choose one reward to apply</Text>
            {rewardsLoading && (
              <Text fontSize="xs" color={mutedColor} mb={2}>Loading rewards...</Text>
            )}
            {!rewardsLoading && availableRewards.length === 0 && (
              <VStack align="stretch" spacing={2} mb={3}>
                <Text fontSize="xs" color="gray.600">No discount rewards are currently available.</Text>
                <Button size="sm" variant="outline" colorScheme="brand" onClick={onBrowseRewards}>Browse Rewards</Button>
              </VStack>
            )}
            <VStack align="stretch" spacing={2}>
              <Button
                size="sm"
                variant="outline"
                colorScheme="gray"
                borderRadius="10px"
                onClick={clearRedeemReward}
              >
                Do Not Use Reward Points
              </Button>
              {availableRewards.map((reward) => {
                const canAfford = currentPoints >= (reward.pointsCost || 0);
                const isSelected = selectedReward?.id === reward.id;
                const suggestedSavings = suggestedRewardById.get(reward.id);
                return (
                  <Box
                    key={reward.id}
                    p={2.5}
                    borderRadius="10px"
                    bg={isSelected ? stepBg : 'transparent'}
                    borderWidth="1px"
                    borderColor={isSelected ? stepActiveColor : inputBorder}
                    cursor={canAfford ? 'pointer' : 'not-allowed'}
                    opacity={canAfford ? 1 : 0.6}
                    onClick={() => {
                      if (!canAfford) return;
                      if (!isDiscountReward(reward)) {
                        toast({ title: 'Custom rewards must be claimed from Rewards page.', status: 'info', duration: 2500, isClosable: true });
                        return;
                      }
                      selectRedeemReward(reward);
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
                        <Text fontSize="xs" color="gray.500">
                          {reward.type === 'percent_off' ? `${reward.value}% off` :
                            reward.type === 'flat_off' ? `₹${reward.value} off` :
                              reward.type === 'free_shipping' ? 'Free shipping' : 'Custom reward (approval needed)'}
                          {suggestedSavings ? ` • Save ${formatCurrency(suggestedSavings)}` : ''}
                        </Text>
                        {!canAfford && (
                          <Text fontSize="xs" color="red.400" mt={1}>Need {reward.pointsCost - currentPoints} more pts</Text>
                        )}
                      </VStack>
                      <Badge colorScheme="purple" variant="subtle" borderRadius="full" fontSize="xs" px={2.5} py={1}>{reward.pointsCost} pts</Badge>
                    </Flex>
                  </Box>
                );
              })}
            </VStack>
            {selectedReward && rewardDiscount > 0 && (
              <Text fontSize="xs" color="green.600" fontWeight="600" mt={2}>
                Savings applied: {formatCurrency(rewardDiscount)}
              </Text>
            )}
          </Box>
        )}

        {storeConfig?.rewardsEnabled && (
          <Box bg={rewardBannerBg || 'green.50'} borderRadius="8px" px={4} py={2.5} mb={1}>
            <HStack>
              <Icon as={FiStar} color={rewardBannerText || 'green.500'} boxSize={3.5} />
              <Text fontSize="xs" color={rewardBannerText || 'green.700'} fontWeight="600" className="tabular-nums">
                You'll earn ~{Math.floor(displayGrandTotal * (storeConfig.rewardsPointsPerRupee || 1))} points from this order
              </Text>
            </HStack>
          </Box>
        )}

        <VStack spacing={2} align="stretch">
          <Flex justify="space-between">
            <Text fontSize="sm" color={mutedColor}>Subtotal</Text>
            <Text fontSize="sm" fontWeight="600" color={textColor} className="tabular-nums">{formatCurrency(cartSubtotal)}</Text>
          </Flex>
          {cartTotalTax > 0 && (
            <Flex justify="space-between">
              <HStack spacing={1}>
                <Text fontSize="sm" color={billingMode === 'withBill' ? mutedColor : 'gray.400'}>Tax</Text>
                {billingMode === 'withoutBill' && (
                  <Badge colorScheme="gray" variant="outline" fontSize="0.65rem" borderRadius="6px">Excl.</Badge>
                )}
              </HStack>
              <Text
                fontSize="sm"
                fontWeight="600"
                color={billingMode === 'withBill' ? textColor : 'gray.400'}
                textDecoration={billingMode === 'withoutBill' ? 'line-through' : 'none'}
                className="tabular-nums"
              >
                {formatCurrency(cartTotalTax)}
              </Text>
            </Flex>
          )}
          {rewardDiscount > 0 && (
            <Flex justify="space-between">
              <HStack spacing={1}>
                <Text fontSize="sm" color="green.600">Reward Discount</Text>
              </HStack>
              <Text fontSize="sm" fontWeight="600" color="green.600" className="tabular-nums">-{formatCurrency(rewardDiscount)}</Text>
            </Flex>
          )}

          <Divider borderColor={borderColor} />

          <Flex justify="space-between" align="center" pt={1}>
            <Text fontSize="md" fontWeight="700" color={textColor}>Total</Text>
            <Text fontSize="xl" fontWeight="800" color={priceColor} className="tabular-nums">
              {formatCurrency(displayGrandTotal)}
            </Text>
          </Flex>
        </VStack>
      </VStack>
    </Box>
  );
};

export default CheckoutOrderSummary;
