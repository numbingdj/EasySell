import React, { useState, useEffect, useMemo } from 'react';
import {
  AspectRatio,
  Box,
  Button,
  Center,
  Container,
  Flex,
  Heading,
  HStack,
  Icon,
  Image,
  Input,
  InputGroup,
  InputLeftElement,
  SimpleGrid,
  Skeleton,
  Stack,
  Text,
  VStack,
  useColorModeValue,
} from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { collection, query, where, getDocs } from 'firebase/firestore';
import { db } from '../firebase';
import { useAuth } from '../context/AuthContext';
import { resolveStoreContext } from '../utils/storeResolver';
import { canViewStorePricing, isStorePublic } from '../utils/storeAccess';
import { FiChevronRight, FiLock, FiSearch, FiShoppingBag } from 'react-icons/fi';
import SeoHead from '../components/SeoHead';
import { buildStorefrontJsonLd } from '../utils/seo';
import { COLLECTION_FALLBACK_IMAGE } from '../utils/mediaFallback';

const formatStoreHandle = (value = 'store') => (
  value
    .replace(/\..*$/, '')
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
    .join(' ')
);

const StorefrontPage = ({ subdomain, storeContext }) => {
  const { currentUser, userData, storeConfig, storeConfigLoaded, effectiveStoreHandle } = useAuth();
  const [storeOwner, setStoreOwner] = useState(null);
  const [catalogues, setCatalogues] = useState([]);
  const [collectionQuery, setCollectionQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const resolvedContext = storeContext || resolveStoreContext();
  const resolvedSubdomain = effectiveStoreHandle || subdomain || resolvedContext.handle || null;
  const resolvedCustomDomain = resolvedContext.type === 'customDomain' ? resolvedContext.domain : null;
  const storeHandleLabel = useMemo(() => {
    if (resolvedSubdomain) return formatStoreHandle(resolvedSubdomain);
    if (resolvedCustomDomain) return formatStoreHandle(resolvedCustomDomain.replace(/^www\./i, ''));
    return 'Store';
  }, [resolvedSubdomain, resolvedCustomDomain]);

  useEffect(() => {
    const fetchStorefrontData = async () => {
      try {
        setLoading(true);
        setError(null);

        if (storeConfig?.uid) {
          setStoreOwner(storeConfig);
          const catRef = collection(db, 'catalogues');
          const catQuery = query(catRef, where('userId', '==', storeConfig.uid));
          const catSnapshot = await getDocs(catQuery);
          setCatalogues(catSnapshot.docs.map((d) => ({ id: d.id, ...d.data() })));
          return;
        }

        const storesRef = collection(db, 'stores');
        const storeHandle = (resolvedSubdomain || '').toLowerCase();
        const customDomain = (resolvedCustomDomain || '').toLowerCase();
        let storeSnapshot = null;

        if (customDomain) {
          storeSnapshot = await getDocs(query(storesRef, where('customDomain', '==', customDomain)));
        }

        if ((!storeSnapshot || storeSnapshot.empty) && storeHandle) {
          storeSnapshot = await getDocs(query(storesRef, where('storeHandle', '==', storeHandle)));
        }

        if (!storeSnapshot || storeSnapshot.empty) {
          setError('Store not found');
          return;
        }

        const ownerData = storeSnapshot.docs[0].data();
        const ownerId = ownerData.ownerUid || storeSnapshot.docs[0].id;
        setStoreOwner({ id: ownerId, ...ownerData });

        const catRef = collection(db, 'catalogues');
        const catQuery = query(catRef, where('userId', '==', ownerId));
        const catSnapshot = await getDocs(catQuery);
        setCatalogues(catSnapshot.docs.map((d) => ({ id: d.id, ...d.data() })));
      } catch (err) {
        console.error('Error fetching storefront:', err);
        setError('Unable to load this storefront right now.');
      } finally {
        setLoading(false);
      }
    };

    if (resolvedSubdomain || resolvedCustomDomain || storeConfig?.uid) {
      fetchStorefrontData();
    } else {
      setError('Store not found');
      setLoading(false);
    }
  }, [resolvedSubdomain, resolvedCustomDomain, storeConfig]);

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const mutedSurface = useColorModeValue('#EEF2F6', '#222731');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const borderHover = useColorModeValue('#94A3B8', '#4B5563');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const descColor = useColorModeValue('#4B5563', '#9CA3AF');
  const accentColor = useColorModeValue('var(--store-accent)', '#60A5FA');
  const noticeBg = useColorModeValue('#FFFBEB', 'rgba(245, 158, 11, 0.12)');
  const noticeBorder = useColorModeValue('#FDE68A', 'rgba(245, 158, 11, 0.3)');
  const noticeText = useColorModeValue('#92400E', '#FCD34D');

  const activeConfig = storeOwner || storeConfig;
  const storeTitle = activeConfig?.businessName || activeConfig?.storeName || `${storeHandleLabel}`;
  const storeDescription =
    activeConfig?.storeDescription
    || activeConfig?.businessDescription
    || activeConfig?.description
    || null;
  const storeLogo = activeConfig?.logoUrl || activeConfig?.profileImageUrl || null;
  const isPublicStore = isStorePublic(activeConfig);
  const hasAccess = canViewStorePricing({
    storeConfig: activeConfig,
    storeConfigLoaded,
    currentUser,
    userData,
  });

  const filteredCatalogues = useMemo(() => {
    const q = collectionQuery.trim().toLowerCase();
    if (!q) return catalogues;
    return catalogues.filter(
      (cat) =>
        cat.name?.toLowerCase().includes(q) ||
        cat.description?.toLowerCase().includes(q)
    );
  }, [catalogues, collectionQuery]);

  if (loading) {
    return (
      <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 10 }}>
        <SeoHead
          title={storeTitle}
          siteName={storeTitle}
          description={storeDescription || `Browse product collections from ${storeTitle}.`}
          canonicalPath="/"
          ogImage={storeLogo || undefined}
        />
        <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
          <Skeleton height="160px" borderRadius="12px" mb={8} />
          <SimpleGrid columns={{ base: 1, sm: 2, lg: 4 }} spacing={5}>
            {[1, 2, 3, 4].map((idx) => (
              <Skeleton key={idx} height="280px" borderRadius="12px" />
            ))}
          </SimpleGrid>
        </Container>
      </Box>
    );
  }

  if (error || !storeOwner) {
    return (
      <Box bg={pageBg} minH="100vh">
        <SeoHead
          title="Store Not Found"
          siteName="EasySell"
          description="This storefront could not be found."
          noindex
        />
        <Center py={28}>
          <VStack spacing={5} textAlign="center" px={4}>
            <Flex w={16} h={16} bg={mutedSurface} borderRadius="12px" align="center" justify="center">
              <Icon as={FiShoppingBag} w={7} h={7} color={descColor} />
            </Flex>
            <Heading color={textColor} size="lg">{error || 'Store not found'}</Heading>
            <Text color={descColor} maxW="420px" fontSize="sm">
              Check the store address or contact the seller for an updated link.
            </Text>
            <Button as={RouterLink} to="/contact" variant="outline">
              Contact support
            </Button>
          </VStack>
        </Center>
      </Box>
    );
  }

  return (
    <Box bg={pageBg} minH="100vh" pb={16}>
      <SeoHead
        title={storeTitle}
        siteName={storeTitle}
        description={
          storeDescription
          || (isPublicStore
            ? `Shop ${catalogues.length || ''} product collections online from ${storeTitle}.`
            : `Browse ${storeTitle} catalog collections. Sign in with an approved buyer account for wholesale pricing and ordering.`)
        }
        canonicalPath="/"
        ogImage={storeLogo || catalogues[0]?.imageUrl || undefined}
        jsonLd={buildStorefrontJsonLd({
          storeName: storeTitle,
          storeDescription,
          storeLogo,
          catalogues,
          contact: {
            email: activeConfig?.contactEmail,
            phone: activeConfig?.contactPhone || activeConfig?.phone,
            address: activeConfig?.contactAddress || activeConfig?.address,
          },
        })}
      />
      <Box bg={surfaceBg} borderBottomWidth="1px" borderColor={borderColor}>
        <Container maxW="container.xl" py={{ base: 8, md: 12 }} px={{ base: 4, md: 6 }}>
          <Flex
            direction={{ base: 'column', md: 'row' }}
            justify="space-between"
            align={{ base: 'flex-start', md: 'flex-end' }}
            gap={6}
          >
            <HStack spacing={5} align="flex-start" maxW="720px">
              {storeLogo && (
                <Image
                  src={storeLogo}
                  alt={storeTitle}
                  boxSize={{ base: '56px', md: '72px' }}
                  loading="eager"
                  fetchpriority="high"
                  borderRadius="12px"
                  objectFit="cover"
                  borderWidth="1px"
                  borderColor={borderColor}
                  flexShrink={0}
                />
              )}
              <Box>
                <Heading
                  as="h1"
                  color={textColor}
                  fontSize={{ base: '2xl', md: '4xl' }}
                  lineHeight="1.12"
                  fontWeight="800"
                >
                  {storeTitle}
                </Heading>
                {storeDescription && (
                  <Text color={descColor} fontSize={{ base: 'sm', md: 'md' }} lineHeight="1.65" mt={2.5} maxW="62ch">
                    {storeDescription}
                  </Text>
                )}
              </Box>
            </HStack>

            <HStack spacing={3} flexWrap="wrap">
              {storeOwner.requestProductEnabled && (
                <Button as={RouterLink} to="/request-product" variant="outline" size="md">
                  Request a product
                </Button>
              )}
              {!currentUser && (
                <Button as={RouterLink} to="/login" variant="solid" size="md">
                  {isPublicStore ? 'Sign in' : 'Sign in for pricing'}
                </Button>
              )}
            </HStack>
          </Flex>

          {!isPublicStore && !hasAccess && (
            <Flex
              mt={6}
              px={4}
              py={3}
              bg={noticeBg}
              borderWidth="1px"
              borderColor={noticeBorder}
              borderRadius="10px"
              align={{ base: 'flex-start', sm: 'center' }}
              justify="space-between"
              direction={{ base: 'column', sm: 'row' }}
              gap={3}
            >
              <HStack spacing={2.5} color={noticeText}>
                <Icon as={FiLock} boxSize={4} flexShrink={0} />
                <Text fontSize="sm" fontWeight="500">
                  {currentUser
                    ? (userData?.status === 'pending'
                        ? 'Your buyer access request is pending seller approval. Product pricing will appear once approved.'
                        : userData?.status === 'rejected'
                          ? 'Your buyer access request was declined. Contact the store to request re-verification.'
                          : 'Complete buyer verification to unlock wholesale pricing and ordering.')
                    : 'This is a private catalog. Browse collections freely; sign in and get approved to view pricing and place orders.'}
                </Text>
              </HStack>
              {(!currentUser || userData?.status === undefined) && (
                <Button as={RouterLink} to="/login" size="xs" variant="outline" bg={surfaceBg} flexShrink={0}>
                  {currentUser ? 'Complete verification' : 'Sign in'}
                </Button>
              )}
            </Flex>
          )}
        </Container>
      </Box>

      <Container id="store-collections" maxW="container.xl" pt={{ base: 8, md: 10 }} px={{ base: 4, md: 6 }}>
        <Flex
          direction={{ base: 'column', sm: 'row' }}
          justify="space-between"
          align={{ base: 'stretch', sm: 'center' }}
          gap={4}
          mb={5}
        >
          <HStack spacing={3} align="baseline">
            <Heading as="h2" color={textColor} fontSize={{ base: 'lg', md: 'xl' }} fontWeight="700">
              Collections
            </Heading>
            {catalogues.length > 0 && (
              <Text fontSize="xs" color={descColor} fontWeight="600" className="tabular-nums">
                {collectionQuery.trim()
                  ? `${filteredCatalogues.length} of ${catalogues.length}`
                  : `${catalogues.length} ${catalogues.length === 1 ? 'collection' : 'collections'}`}
              </Text>
            )}
          </HStack>

          {catalogues.length > 3 && (
            <InputGroup maxW={{ base: 'full', sm: '280px' }} size="sm">
              <InputLeftElement pointerEvents="none" h="full">
                <Icon as={FiSearch} color={descColor} />
              </InputLeftElement>
              <Input
                aria-label="Filter collections"
                placeholder="Find a collection"
                value={collectionQuery}
                onChange={(e) => setCollectionQuery(e.target.value)}
                bg={surfaceBg}
                borderColor={borderColor}
                borderRadius="8px"
                h="38px"
                fontSize="sm"
              />
            </InputGroup>
          )}
        </Flex>

        {filteredCatalogues.length > 0 ? (
          <SimpleGrid columns={{ base: 1, sm: 2, lg: 4 }} spacing={5}>
            {filteredCatalogues.map((catalogue) => (
              <Box
                key={catalogue.id}
                as={RouterLink}
                to={`/catalogue/${catalogue.id}`}
                display="flex"
                flexDirection="column"
                bg={surfaceBg}
                borderWidth="1px"
                borderColor={borderColor}
                borderRadius="12px"
                overflow="hidden"
                _hover={{ borderColor: borderHover, shadow: 'cardHover' }}
                _focusVisible={{ boxShadow: `0 0 0 2px ${accentColor}` }}
                transition="border-color 0.16s ease, box-shadow 0.16s ease"
                role="group"
              >
                <Box position="relative" overflow="hidden" bg={mutedSurface}>
                  <AspectRatio ratio={4 / 3}>
                    <Image
                      src={catalogue.imageUrl}
                      alt={catalogue.name}
                      objectFit="cover"
                      loading="lazy"
                      decoding="async"
                      fallbackSrc={COLLECTION_FALLBACK_IMAGE}
                      transition="transform 0.35s ease"
                      _groupHover={{ transform: 'scale(1.03)' }}
                    />
                  </AspectRatio>
                </Box>

                <Stack spacing={1.5} p={4} flex="1" justify="space-between">
                  <Box>
                    <Heading as="h3" color={textColor} noOfLines={2} fontSize="md" fontWeight="700">
                      {catalogue.name}
                    </Heading>
                    {catalogue.description && (
                      <Text color={descColor} fontSize="xs" noOfLines={2} lineHeight="1.5" mt={1}>
                        {catalogue.description}
                      </Text>
                    )}
                  </Box>

                  <HStack justify="space-between" pt={2} color={accentColor} fontSize="xs" fontWeight="600">
                    <Text>View items</Text>
                    <Icon as={FiChevronRight} boxSize={3.5} />
                  </HStack>
                </Stack>
              </Box>
            ))}
          </SimpleGrid>
        ) : catalogues.length > 0 ? (
          <Box
            bg={surfaceBg}
            borderWidth="1px"
            borderColor={borderColor}
            borderRadius="12px"
            py={12}
            px={6}
            textAlign="center"
          >
            <Center w={12} h={12} bg={mutedSurface} borderRadius="10px" mx="auto" mb={4}>
              <Icon as={FiSearch} w={5} h={5} color={descColor} />
            </Center>
            <Heading size="md" color={textColor} mb={2}>
              No matching collections
            </Heading>
            <Text color={descColor} mb={5} maxW="420px" mx="auto" fontSize="sm">
              No collections matched "{collectionQuery.trim()}".
            </Text>
            <Button variant="outline" size="sm" onClick={() => setCollectionQuery('')}>
              Clear search
            </Button>
          </Box>
        ) : (
          <Box
            bg={surfaceBg}
            borderWidth="1px"
            borderColor={borderColor}
            borderRadius="12px"
            py={12}
            px={6}
            textAlign="center"
          >
            <Center w={12} h={12} bg={mutedSurface} borderRadius="10px" mx="auto" mb={4}>
              <Icon as={FiShoppingBag} w={5} h={5} color={descColor} />
            </Center>
            <Heading size="md" color={textColor} mb={2}>
              No collections published yet
            </Heading>
            <Text color={descColor} mb={6} maxW="460px" mx="auto" fontSize="sm">
              Check back soon or reach out to the store for current availability.
            </Text>
            <HStack justify="center" spacing={3} flexWrap="wrap">
              <Button as={RouterLink} to="/contact" variant="solid" size="sm">
                Contact store
              </Button>
              {storeOwner.requestProductEnabled && (
                <Button as={RouterLink} to="/request-product" variant="outline" size="sm">
                  Request a product
                </Button>
              )}
            </HStack>
          </Box>
        )}
      </Container>
    </Box>
  );
};

export default StorefrontPage;
