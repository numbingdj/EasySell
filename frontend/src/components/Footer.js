import React from 'react';
import {
  Box,
  Container,
  Text,
  Link,
  Flex,
  HStack,
  useColorModeValue,
} from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { resolveStoreContext } from '../utils/storeResolver';
import StoreLogoBadge from './StoreLogoBadge';

const formatStoreLabel = (value = 'Store') => (
  value
    .replace(/\..*$/, '')
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
    .join(' ')
);

export default function Footer({ storeContext }) {
  const { storeConfig, storeConfigLoaded } = useAuth();
  const context = storeContext || resolveStoreContext();
  const isStorefront = context.type === 'subdomain' || context.type === 'customDomain';
  const storeLogo = storeConfig?.logoUrl || storeConfig?.profileImageUrl || '';
  const storeLabel = isStorefront
    ? (storeConfig?.businessName || storeConfig?.storeName || formatStoreLabel(context.handle || context.domain || 'Store'))
    : 'EasySell';

  const bg = useColorModeValue('#FFFFFF', '#14171D');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#4B5563', '#9CA3AF');
  const titleColor = useColorModeValue('#111827', '#F3F4F6');
  const linkColor = useColorModeValue('#374151', '#D1D5DB');
  const linkHoverColor = useColorModeValue('accent.600', 'accent.400');

  return (
    <Box as="footer" bg={bg} borderTopWidth="1px" borderColor={borderColor} mt="auto">
      <Container maxW="container.xl" py={7} px={{ base: 4, md: 6 }}>
        <Flex
          direction={{ base: 'column', sm: 'row' }}
          justify="space-between"
          align={{ base: 'flex-start', sm: 'center' }}
          gap={4}
        >
          <HStack spacing={2.5} align="center" flexWrap="wrap">
            <StoreLogoBadge
              isStorefront={isStorefront}
              storeLogo={storeLogo}
              storeLabel={storeLabel}
              storeConfigLoaded={storeConfigLoaded}
              boxSize="22px"
              borderColor={borderColor}
            />
            <Text fontSize="sm" color={titleColor} fontWeight="700">
              {storeLabel}
            </Text>
            <Text fontSize="xs" color={textColor}>
              © {new Date().getFullYear()}
            </Text>
          </HStack>

          <HStack spacing={{ base: 4, md: 6 }} fontSize="xs" fontWeight="600" color={linkColor} flexWrap="wrap">
            <Link as={RouterLink} to={isStorefront ? '/#store-collections' : '/#browse-stores'} _hover={{ color: linkHoverColor }}>
              {isStorefront ? 'Collections' : 'Stores'}
            </Link>
            <Link as={RouterLink} to="/about-us" _hover={{ color: linkHoverColor }}>
              About
            </Link>
            <Link as={RouterLink} to="/contact" _hover={{ color: linkHoverColor }}>
              Contact
            </Link>
            {isStorefront && storeConfig?.rewardsEnabled && (
              <Link as={RouterLink} to="/rewards" _hover={{ color: linkHoverColor }}>
                Rewards
              </Link>
            )}
            <Link as={RouterLink} to="/privacy-policy" _hover={{ color: linkHoverColor }}>
              Privacy
            </Link>
            <Link as={RouterLink} to="/terms" _hover={{ color: linkHoverColor }}>
              Terms
            </Link>
            <Link as={RouterLink} to="/shipping-refund-policy" _hover={{ color: linkHoverColor }}>
              Shipping &amp; Refunds
            </Link>
          </HStack>
        </Flex>
      </Container>
    </Box>
  );
}
