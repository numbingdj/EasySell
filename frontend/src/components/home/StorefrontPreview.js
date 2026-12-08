import React, { useState } from 'react';
import {
  Badge,
  Box,
  Button,
  Flex,
  HStack,
  Icon,
  Text,
  VStack,
  useColorModeValue,
} from '@chakra-ui/react';
import { FiCheckCircle, FiLock, FiPackage, FiShield } from 'react-icons/fi';
import { ROOT_DOMAIN } from '../../config';

const QTY_TIERS = [
  { qty: 1, unitPrice: 480, discountLabel: null },
  { qty: 10, unitPrice: 410, discountLabel: '15% off' },
  { qty: 25, unitPrice: 380, discountLabel: '21% off' },
];

const StorefrontPreview = () => {
  const [mode, setMode] = useState('public');
  const [selectedQty, setSelectedQty] = useState(10);
  const [buyerApproved, setBuyerApproved] = useState(false);

  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const subtleBg = useColorModeValue('#F8FAFC', '#14171D');
  const mutedBg = useColorModeValue('#EEF2F6', '#222731');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const accentColor = useColorModeValue('accent.600', 'accent.400');
  const accentBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const publicBadgeBg = useColorModeValue('#ECFDF5', 'rgba(16, 185, 129, 0.16)');
  const publicBadgeColor = useColorModeValue('#065F46', '#6EE7B7');
  const privateBadgeBg = useColorModeValue('#FEF3C7', 'rgba(245, 158, 11, 0.16)');
  const privateBadgeColor = useColorModeValue('#92400E', '#FCD34D');

  const isPublic = mode === 'public';
  const showPrice = isPublic || buyerApproved;
  const activeTier = QTY_TIERS.find((tier) => tier.qty === selectedQty) || QTY_TIERS[0];
  const lineTotal = activeTier.unitPrice * activeTier.qty;

  return (
    <Box
      bg={surfaceBg}
      borderWidth="1px"
      borderColor={borderColor}
      borderRadius="12px"
      boxShadow="elevated"
      overflow="hidden"
      w="full"
      minW={0}
    >
      {/* Browser address bar */}
      <Flex
        px={{ base: 3, sm: 4 }}
        py={3}
        bg={subtleBg}
        borderBottomWidth="1px"
        borderColor={borderColor}
        align="center"
        justify="space-between"
        gap={2}
        minW={0}
      >
        <HStack spacing={1.5} flexShrink={0} display={{ base: 'none', sm: 'flex' }}>
          <Box w="9px" h="9px" borderRadius="full" bg={borderColor} />
          <Box w="9px" h="9px" borderRadius="full" bg={borderColor} />
          <Box w="9px" h="9px" borderRadius="full" bg={borderColor} />
        </HStack>

        <Box
          px={2.5}
          py={1}
          bg={surfaceBg}
          borderWidth="1px"
          borderColor={borderColor}
          borderRadius="6px"
          minW={0}
          flex="1"
          maxW={{ base: 'full', sm: '300px' }}
          textAlign={{ base: 'left', sm: 'center' }}
        >
          <Text fontSize="xs" fontWeight="600" color={mutedColor} whiteSpace="nowrap" overflow="hidden" textOverflow="ellipsis">
            {`acme.${ROOT_DOMAIN}`}
          </Text>
        </Box>

        <Badge
          bg={isPublic ? publicBadgeBg : privateBadgeBg}
          color={isPublic ? publicBadgeColor : privateBadgeColor}
          fontSize="11px"
          fontWeight="700"
          px={2}
          py={0.5}
          borderRadius="6px"
          textTransform="none"
          flexShrink={0}
        >
          {isPublic ? 'Public retail' : 'Private B2B'}
        </Badge>
      </Flex>

      {/* Interactive mode switcher */}
      <Flex
        px={{ base: 4, sm: 5 }}
        py={3}
        borderBottomWidth="1px"
        borderColor={borderColor}
        align="center"
        justify="space-between"
        flexWrap="wrap"
        gap={2}
      >
        <HStack spacing={1.5} bg={mutedBg} p={1} borderRadius="8px">
          <Button
            type="button"
            size="xs"
            borderRadius="6px"
            bg={isPublic ? surfaceBg : 'transparent'}
            color={isPublic ? textColor : mutedColor}
            boxShadow={isPublic ? 'card' : 'none'}
            _hover={{ color: textColor }}
            onClick={() => setMode('public')}
            aria-pressed={isPublic}
          >
            Public retail
          </Button>
          <Button
            type="button"
            size="xs"
            borderRadius="6px"
            bg={!isPublic ? surfaceBg : 'transparent'}
            color={!isPublic ? textColor : mutedColor}
            boxShadow={!isPublic ? 'card' : 'none'}
            _hover={{ color: textColor }}
            onClick={() => setMode('private')}
            aria-pressed={!isPublic}
          >
            Private B2B
          </Button>
        </HStack>

        {!isPublic && (
          <Button
            type="button"
            size="xs"
            variant="outline"
            onClick={() => setBuyerApproved((prev) => !prev)}
            leftIcon={<Icon as={buyerApproved ? FiCheckCircle : FiLock} boxSize={3} />}
          >
            {buyerApproved ? 'Buyer approved' : 'Simulate approval'}
          </Button>
        )}
      </Flex>

      {/* Product & pricing preview */}
      <Box p={{ base: 4, sm: 5 }}>
        <Flex gap={4} align="flex-start">
          <Flex
            w={{ base: '64px', sm: '76px' }}
            h={{ base: '64px', sm: '76px' }}
            bg={accentBg}
            borderRadius="10px"
            borderWidth="1px"
            borderColor={borderColor}
            align="center"
            justify="center"
            color={accentColor}
            flexShrink={0}
          >
            <Icon as={FiPackage} boxSize={7} />
          </Flex>

          <Box flex="1" minW={0}>
            <HStack justify="space-between" align="baseline" gap={2}>
              <Text fontSize="xs" fontWeight="600" color={mutedColor}>
                Textiles · Sample preview
              </Text>
              <Text fontSize="xs" fontWeight="600" color={publicBadgeColor}>
                In stock
              </Text>
            </HStack>

            <Text fontSize="md" fontWeight="700" color={textColor} mt={0.5} noOfLines={1}>
              Combed Cotton Twill (40 GSM)
            </Text>
            <Text fontSize="xs" color={mutedColor} mt={0.5}>
              SKU: CTW-40 · MOQ 1 unit
            </Text>

            <Box mt={3.5} pt={3} borderTopWidth="1px" borderColor={borderColor}>
              {showPrice ? (
                <VStack align="stretch" spacing={2}>
                  <Flex align="baseline" justify="space-between" flexWrap="wrap" gap={2} className="tabular-nums">
                    <HStack spacing={2} align="baseline">
                      <Text fontSize="2xl" fontWeight="800" color={textColor} lineHeight="1">
                        ₹{activeTier.unitPrice}
                      </Text>
                      <Text fontSize="xs" color={mutedColor}>
                        / unit
                      </Text>
                      {activeTier.discountLabel && (
                        <>
                          <Text as="s" fontSize="xs" color={mutedColor}>
                            ₹480
                          </Text>
                          <Badge bg={accentBg} color={accentColor} fontSize="11px" borderRadius="6px">
                            {activeTier.discountLabel}
                          </Badge>
                        </>
                      )}
                    </HStack>

                    <Text fontSize="xs" fontWeight="700" color={textColor}>
                      Total: ₹{lineTotal.toLocaleString('en-IN')}
                    </Text>
                  </Flex>

                  <HStack spacing={2} pt={1} flexWrap="wrap">
                    <Text fontSize="xs" color={mutedColor} fontWeight="600">
                      Order qty:
                    </Text>
                    {QTY_TIERS.map((tier) => {
                      const active = selectedQty === tier.qty;
                      return (
                        <Button
                          key={tier.qty}
                          type="button"
                          size="xs"
                          variant={active ? 'solid' : 'outline'}
                          onClick={() => setSelectedQty(tier.qty)}
                          className="tabular-nums"
                        >
                          {tier.qty === 1 ? '1 unit' : `${tier.qty}+ units`}
                        </Button>
                      );
                    })}
                  </HStack>
                </VStack>
              ) : (
                <HStack
                  spacing={2.5}
                  p={3}
                  bg={subtleBg}
                  borderWidth="1px"
                  borderColor={borderColor}
                  borderRadius="8px"
                  color={mutedColor}
                >
                  <Icon as={FiLock} boxSize={4} flexShrink={0} />
                  <Text fontSize="xs" fontWeight="600" lineHeight="1.5">
                    Wholesale pricing hidden. Sign in and get approved by the seller to view bulk slabs and place orders.
                  </Text>
                </HStack>
              )}
            </Box>
          </Box>
        </Flex>
      </Box>

      {/* Settlement footer */}
      <Flex
        px={{ base: 4, sm: 5 }}
        py={3}
        bg={subtleBg}
        borderTopWidth="1px"
        borderColor={borderColor}
        align="center"
        justify="space-between"
        flexWrap="wrap"
        gap={2}
      >
        <HStack spacing={1.5} color={mutedColor}>
          <Icon as={FiShield} boxSize={3.5} color={accentColor} />
          <Text fontSize="xs" fontWeight="600">
            Direct UPI settlement &amp; UTR verification
          </Text>
        </HStack>
        <Text fontSize="xs" color={mutedColor}>
          Synced with EasySell Android
        </Text>
      </Flex>
    </Box>
  );
};

export default StorefrontPreview;
