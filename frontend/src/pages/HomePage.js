import React, { useState, useEffect, useMemo } from 'react';
import {
  Badge,
  Container,
  Heading,
  Box,
  Text,
  Button,
  useColorModeValue,
  Icon,
  Flex,
  Grid,
  SimpleGrid,
  VStack,
  HStack,
  Center,
  Image,
  Skeleton,
  Input,
  InputGroup,
  InputLeftElement,
  Table,
  Thead,
  Tbody,
  Tr,
  Th,
  Td,
  TableContainer,
} from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { db } from '../firebase';
import { ROOT_DOMAIN } from '../config';
import { collection, getDocs, query, where } from 'firebase/firestore';
import {
  FiShoppingBag,
  FiBarChart2,
  FiBell,
  FiBox,
  FiLink,
  FiExternalLink,
  FiSearch,
  FiCheck,
  FiArrowRight,
} from 'react-icons/fi';
import SeoHead from '../components/SeoHead';
import StorefrontPreview from '../components/home/StorefrontPreview';
import { buildPlatformJsonLd } from '../utils/seo';

const CAPABILITIES = [
  {
    icon: FiShoppingBag,
    title: 'Public retail or buyer-verified B2B',
    description: 'Run open consumer catalogs or require seller verification before buyers see wholesale pricing.',
  },
  {
    icon: FiBox,
    title: 'Variants, MOQ & bulk discount slabs',
    description: 'Set option combinations, minimum order quantities, stock tracking, and quantity-based unit pricing.',
  },
  {
    icon: FiBell,
    title: 'Direct UPI checkout & UTR verification',
    description: 'Collect unique payable UPI transfers, buyer UTR proofs, and instant order notifications on Android.',
  },
  {
    icon: FiBarChart2,
    title: 'Built-in analytics & buyer rewards',
    description: 'Track storefront visits, order volume, and redeemable loyalty points without third-party plugins.',
  },
];

const WORKFLOW_STEPS = [
  {
    step: '01',
    title: 'Build your catalog in Android',
    description: 'Add collections, product variants, stock limits, and bulk pricing slabs from the EasySell seller app.',
  },
  {
    step: '02',
    title: 'Publish on your own web address',
    description: `Go live instantly on yourname.${ROOT_DOMAIN} or connect your custom domain with SSL included.`,
  },
  {
    step: '03',
    title: 'Approve buyers & settle orders',
    description: 'Verify wholesale buyer accounts, review uploaded UPI payment proofs, and update dispatch status live.',
  },
];

const COMPARISON_ROWS = [
  { feature: 'Catalog browsing', retail: 'Open to all', b2b: 'Open to all' },
  { feature: 'Pricing & bulk slabs', retail: 'Visible immediately', b2b: 'Approved buyers only' },
  { feature: 'Buyer verification', retail: 'Instant signup', b2b: 'GST / business check' },
  { feature: 'UPI & UTR settlement', retail: 'Supported', b2b: 'Supported' },
];

const StoreCard = ({ store }) => {
  const bg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const borderHover = useColorModeValue('#94A3B8', '#4B5563');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const descColor = useColorModeValue('#4B5563', '#9CA3AF');
  const handleColor = useColorModeValue('#1D4ED8', '#60A5FA');
  const avatarBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const publicBadgeBg = useColorModeValue('#ECFDF5', 'rgba(16, 185, 129, 0.16)');
  const publicBadgeColor = useColorModeValue('#065F46', '#6EE7B7');
  const privateBadgeBg = useColorModeValue('#FEF3C7', 'rgba(245, 158, 11, 0.16)');
  const privateBadgeColor = useColorModeValue('#92400E', '#FCD34D');

  const hostname = window.location.hostname;
  const port = window.location.port;
  const protocol = window.location.protocol;
  const storeUrl = hostname.includes('localhost')
    ? `${protocol}//${store.storeHandle}.localhost${port ? ':' + port : ''}`
    : (store.customDomain
      ? `${protocol}//${store.customDomain}`
      : `${protocol}//${store.storeHandle}.${ROOT_DOMAIN}`);
  const displayName = store.businessName || store.storeName || store.storeHandle;
  const logoSrc = store.logoUrl || store.profileImageUrl || '';
  const isPublicMode = String(store.storeMode || '').trim().toLowerCase() === 'public';

  return (
    <Box
      as="a"
      href={storeUrl}
      target="_blank"
      rel="noopener noreferrer"
      bg={bg}
      borderWidth="1px"
      borderColor={borderColor}
      borderRadius="12px"
      p={4}
      _hover={{ borderColor: borderHover, shadow: 'cardHover' }}
      _focusVisible={{ outline: '2px solid', outlineColor: 'accent.600', outlineOffset: '2px' }}
      transition="border-color 0.16s ease, box-shadow 0.16s ease"
      display="block"
    >
      <HStack spacing={3.5} align="center">
        {logoSrc ? (
          <Image
            src={logoSrc}
            alt={displayName}
            boxSize="48px"
            borderRadius="10px"
            objectFit="cover"
            borderWidth="1px"
            borderColor={borderColor}
            decoding="async"
            flexShrink={0}
          />
        ) : (
          <Flex
            w="48px"
            h="48px"
            bg={avatarBg}
            borderRadius="10px"
            align="center"
            justify="center"
            color={handleColor}
            fontWeight="800"
            fontSize="md"
            flexShrink={0}
          >
            {displayName.charAt(0).toUpperCase()}
          </Flex>
        )}
        <Box minW={0} flex="1">
          <HStack spacing={2} align="center" justify="space-between">
            <Text fontWeight="700" fontSize="sm" color={textColor} noOfLines={1}>
              {displayName}
            </Text>
            {store.storeMode && (
              <Badge
                bg={isPublicMode ? publicBadgeBg : privateBadgeBg}
                color={isPublicMode ? publicBadgeColor : privateBadgeColor}
                fontSize="10px"
                fontWeight="700"
                px={1.5}
                py={0.5}
                borderRadius="5px"
                textTransform="none"
                flexShrink={0}
              >
                {isPublicMode ? 'Public' : 'B2B'}
              </Badge>
            )}
          </HStack>
          <HStack spacing={1} mt={0.5}>
            <Icon as={FiLink} boxSize={3} color={handleColor} flexShrink={0} />
            <Text fontSize="xs" fontWeight="600" color={handleColor} noOfLines={1}>
              {store.customDomain || store.storeHandle}
            </Text>
          </HStack>
        </Box>
        <Icon as={FiExternalLink} boxSize={3.5} color={descColor} flexShrink={0} />
      </HStack>
    </Box>
  );
};

const HomePage = () => {
  const [stores, setStores] = useState([]);
  const [loadingStores, setLoadingStores] = useState(true);
  const [storeSearch, setStoreSearch] = useState('');

  useEffect(() => {
    const fetchStores = async () => {
      try {
        const storesRef = collection(db, 'stores');
        const q = query(storesRef, where('storeHandle', '!=', ''));
        const snapshot = await getDocs(q);
        const storeList = snapshot.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((u) => u.storeHandle);
        setStores(storeList);
      } catch (err) {
        console.error('Error fetching stores:', err);
      } finally {
        setLoadingStores(false);
      }
    };
    fetchStores();
  }, []);

  const scrollToStores = () => {
    document.getElementById('browse-stores')?.scrollIntoView({ behavior: 'smooth' });
  };

  const filteredStores = useMemo(() => {
    const term = storeSearch.trim().toLowerCase();
    if (!term) return stores;
    return stores.filter((store) => {
      const name = String(store.businessName || store.storeName || '').toLowerCase();
      const handle = String(store.storeHandle || '').toLowerCase();
      return name.includes(term) || handle.includes(term);
    });
  }, [stores, storeSearch]);

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const subtleBg = useColorModeValue('#F8FAFC', '#14171D');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const headingColor = useColorModeValue('#111827', '#F3F4F6');
  const subtitleColor = useColorModeValue('#4B5563', '#9CA3AF');
  const iconBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const iconColor = useColorModeValue('accent.600', 'accent.400');

  return (
    <Box bg={pageBg}>
      <SeoHead
        title="EasySell — B2B Wholesale Catalogs & Storefronts"
        siteName="EasySell"
        description="Launch retail storefronts or buyer-verified B2B wholesale catalogs with bulk pricing tiers, MOQ rules, and direct UPI orders."
        canonicalPath="/"
        keywords="EasySell, B2B wholesale catalog, digital storefront, bulk pricing, wholesale ordering, multi-tenant ecommerce"
        jsonLd={buildPlatformJsonLd({ stores })}
      />

      {/* Band 1: Split Hero + Interactive Storefront Preview */}
      <Box as="section" bg={surfaceBg} borderBottomWidth="1px" borderColor={borderColor}>
        <Container maxW="container.xl" py={{ base: 12, md: 16, lg: 20 }} px={{ base: 4, md: 6 }}>
          <Grid
            templateColumns={{ base: 'minmax(0, 1fr)', lg: 'minmax(0, 1.05fr) minmax(0, 0.95fr)' }}
            gap={{ base: 8, lg: 12 }}
            alignItems="center"
          >
            <VStack align="flex-start" spacing={5} minW={0}>
              <Heading
                as="h1"
                fontSize={{ base: '2xl', sm: '3xl', md: '4xl', xl: '44px' }}
                fontWeight="800"
                color={headingColor}
                lineHeight="1.1"
                letterSpacing="-0.03em"
              >
                Run your catalog, pricing rules, and orders from one place.
              </Heading>

              <Text fontSize={{ base: 'md', md: 'lg' }} color={subtitleColor} lineHeight="1.65" maxW="48ch">
                Publish an open retail storefront or a buyer-verified private wholesale catalog directly from the EasySell Android seller app.
              </Text>

              <HStack spacing={3} pt={1} flexWrap="wrap">
                <Button as={RouterLink} to="/signup" size="lg" variant="solid" rightIcon={<FiArrowRight />}>
                  Create store
                </Button>
                <Button size="lg" variant="outline" onClick={scrollToStores}>
                  Browse active stores
                </Button>
              </HStack>

              <HStack spacing={{ base: 4, sm: 6 }} pt={2} flexWrap="wrap" color={subtitleColor} fontSize="xs" fontWeight="600">
                <HStack spacing={1.5}>
                  <Icon as={FiCheck} color={iconColor} boxSize={3.5} />
                  <Text>Dedicated subdomain or custom domain</Text>
                </HStack>
                <HStack spacing={1.5}>
                  <Icon as={FiCheck} color={iconColor} boxSize={3.5} />
                  <Text>Bulk slabs &amp; MOQ</Text>
                </HStack>
                <HStack spacing={1.5}>
                  <Icon as={FiCheck} color={iconColor} boxSize={3.5} />
                  <Text>Direct UPI settlement</Text>
                </HStack>
              </HStack>
            </VStack>

            <Box w="full" minW={0}>
              <StorefrontPreview />
            </Box>
          </Grid>
        </Container>
      </Box>

      {/* Band 2: Asymmetric Capability Ledger & Retail vs. B2B Comparison */}
      <Box as="section" bg={pageBg}>
        <Container maxW="container.xl" py={{ base: 12, md: 16 }} px={{ base: 4, md: 6 }}>
          <Grid
            templateColumns={{ base: 'minmax(0, 1fr)', lg: 'minmax(0, 5fr) minmax(0, 7fr)' }}
            gap={{ base: 8, lg: 14 }}
            alignItems="start"
          >
            <VStack align="stretch" spacing={5} minW={0}>
              <Box>
                <Heading as="h2" size="lg" color={headingColor} mb={3}>
                  Built for direct and B2B selling
                </Heading>
                <Text color={subtitleColor} fontSize="sm" lineHeight="1.7" maxW="46ch">
                  Switch a storefront between open retail and private wholesale anytime without rebuilding your catalog or changing links.
                </Text>
              </Box>

              <TableContainer
                bg={surfaceBg}
                borderWidth="1px"
                borderColor={borderColor}
                borderRadius="12px"
                w="full"
                maxW="full"
                overflowX="auto"
              >
                <Table size="sm" variant="simple">
                  <Thead bg={subtleBg}>
                    <Tr>
                      <Th fontSize="xs" py={3} px={{ base: 3, sm: 4 }}>Capability</Th>
                      <Th fontSize="xs" py={3} px={{ base: 3, sm: 4 }}>Public</Th>
                      <Th fontSize="xs" py={3} px={{ base: 3, sm: 4 }}>Private B2B</Th>
                    </Tr>
                  </Thead>
                  <Tbody>
                    {COMPARISON_ROWS.map((row) => (
                      <Tr key={row.feature}>
                        <Td fontSize="xs" fontWeight="600" color={headingColor} py={2.5} px={{ base: 3, sm: 4 }} whiteSpace="normal">{row.feature}</Td>
                        <Td fontSize="xs" color={subtitleColor} py={2.5} px={{ base: 3, sm: 4 }} whiteSpace="normal">{row.retail}</Td>
                        <Td fontSize="xs" color={subtitleColor} py={2.5} px={{ base: 3, sm: 4 }} whiteSpace="normal">{row.b2b}</Td>
                      </Tr>
                    ))}
                  </Tbody>
                </Table>
              </TableContainer>
            </VStack>

            <Box
              bg={surfaceBg}
              borderWidth="1px"
              borderColor={borderColor}
              borderRadius="12px"
              px={{ base: 5, md: 7 }}
              minW={0}
            >
              {CAPABILITIES.map((item, idx) => (
                <HStack
                  key={item.title}
                  align="flex-start"
                  spacing={4}
                  py={5}
                  borderBottomWidth={idx < CAPABILITIES.length - 1 ? '1px' : '0'}
                  borderColor={borderColor}
                >
                  <Flex
                    w={10}
                    h={10}
                    bg={iconBg}
                    borderRadius="8px"
                    align="center"
                    justify="center"
                    color={iconColor}
                    flexShrink={0}
                  >
                    <Icon as={item.icon} boxSize={5} />
                  </Flex>
                  <Box>
                    <Heading as="h3" size="sm" color={headingColor} fontWeight="700" mb={1}>
                      {item.title}
                    </Heading>
                    <Text color={subtitleColor} fontSize="sm" lineHeight="1.65" maxW="56ch">
                      {item.description}
                    </Text>
                  </Box>
                </HStack>
              ))}
            </Box>
          </Grid>
        </Container>
      </Box>

      {/* Band 3: Searchable Live Storefronts Directory */}
      <Box as="section" id="browse-stores" bg={surfaceBg} borderTopWidth="1px" borderColor={borderColor} py={{ base: 12, md: 16 }}>
        <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
          <Flex justify="space-between" align={{ base: 'stretch', md: 'center' }} mb={6} flexWrap="wrap" gap={4}>
            <Box>
              <HStack spacing={3} align="baseline">
                <Heading as="h2" size="lg" color={headingColor}>
                  Active storefronts
                </Heading>
                {!loadingStores && stores.length > 0 && (
                  <Text fontSize="xs" fontWeight="600" color={subtitleColor} className="tabular-nums">
                    {filteredStores.length} {filteredStores.length === 1 ? 'store' : 'stores'}
                  </Text>
                )}
              </HStack>
              <Text color={subtitleColor} fontSize="sm" mt={1}>
                Open any live storefront below to browse its published collections.
              </Text>
            </Box>

            {stores.length > 0 && (
              <InputGroup maxW={{ base: 'full', md: '320px' }}>
                <InputLeftElement pointerEvents="none" h="full">
                  <Icon as={FiSearch} color={subtitleColor} />
                </InputLeftElement>
                <Input
                  aria-label="Search active storefronts"
                  placeholder="Search stores by name or handle"
                  value={storeSearch}
                  onChange={(e) => setStoreSearch(e.target.value)}
                  size="md"
                  fontSize="sm"
                />
              </InputGroup>
            )}
          </Flex>

          {loadingStores ? (
            <SimpleGrid columns={{ base: 1, sm: 2, md: 3, lg: 4 }} spacing={4}>
              {[1, 2, 3, 4].map((i) => (
                <Skeleton key={i} h="82px" borderRadius="12px" />
              ))}
            </SimpleGrid>
          ) : stores.length === 0 ? (
            <Center py={10}>
              <Text color={subtitleColor} fontSize="sm">No storefronts published yet.</Text>
            </Center>
          ) : filteredStores.length === 0 ? (
            <Center py={10}>
              <VStack spacing={3}>
                <Text color={subtitleColor} fontSize="sm">
                  No storefronts match &ldquo;{storeSearch.trim()}&rdquo;.
                </Text>
                <Button size="sm" variant="outline" onClick={() => setStoreSearch('')}>
                  Clear search
                </Button>
              </VStack>
            </Center>
          ) : (
            <SimpleGrid columns={{ base: 1, sm: 2, md: 3, lg: 4 }} spacing={4}>
              {filteredStores.map((store) => (
                <StoreCard key={store.id} store={store} />
              ))}
            </SimpleGrid>
          )}
        </Container>
      </Box>

      {/* Band 4: 3-Step Launch Sequence + High-Contrast Closing CTA */}
      <Box as="section" bg={pageBg} borderTopWidth="1px" borderColor={borderColor} py={{ base: 12, md: 16 }}>
        <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
          <Heading as="h2" size="lg" color={headingColor} mb={8}>
            From Android catalog to live storefront
          </Heading>

          <SimpleGrid columns={{ base: 1, md: 3 }} spacing={{ base: 6, md: 8 }} mb={{ base: 12, md: 14 }}>
            {WORKFLOW_STEPS.map((item) => (
              <Box
                key={item.step}
                pt={4}
                borderTopWidth="2px"
                borderColor={borderColor}
              >
                <Text fontSize="xs" fontWeight="800" color={iconColor} mb={2} className="tabular-nums">
                  {item.step}
                </Text>
                <Heading as="h3" size="sm" color={headingColor} mb={2}>
                  {item.title}
                </Heading>
                <Text color={subtitleColor} fontSize="sm" lineHeight="1.65">
                  {item.description}
                </Text>
              </Box>
            ))}
          </SimpleGrid>

          <Box
            bg="#111827"
            color="#FFFFFF"
            borderRadius="12px"
            p={{ base: 7, md: 10 }}
          >
            <Flex
              direction={{ base: 'column', md: 'row' }}
              justify="space-between"
              align={{ base: 'flex-start', md: 'center' }}
              gap={6}
            >
              <Box maxW="540px">
                <Heading as="h2" size="lg" color="#FFFFFF" mb={2}>
                  Ready to open your digital storefront?
                </Heading>
                <Text color="#CBD5E1" fontSize="sm" lineHeight="1.7">
                  Create your account or review how EasySell handles buyer verification, UPI payments, and storefront domains.
                </Text>
              </Box>

              <HStack spacing={3} flexWrap="wrap" flexShrink={0}>
                <Button as={RouterLink} to="/signup" size="lg" variant="solid" rightIcon={<FiArrowRight />}>
                  Create store
                </Button>
                <Button
                  as={RouterLink}
                  to="/about-us"
                  size="lg"
                  variant="outline"
                  bg="transparent"
                  color="#FFFFFF"
                  borderColor="#4B5563"
                  _hover={{ bg: '#1F2937', borderColor: '#94A3B8' }}
                >
                  Learn more
                </Button>
              </HStack>
            </Flex>
          </Box>
        </Container>
      </Box>
    </Box>
  );
};

export default HomePage;
