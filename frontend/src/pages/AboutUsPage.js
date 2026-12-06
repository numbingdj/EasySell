import React, { useEffect, useMemo, useState } from 'react';
import {
  Box,
  Button,
  Center,
  Container,
  Divider,
  Flex,
  Grid,
  Heading,
  HStack,
  Icon,
  SimpleGrid,
  Stack,
  Skeleton,
  Text,
  VStack,
  useColorModeValue,
} from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { collection, getDocs, query, where } from 'firebase/firestore';
import {
  FiArrowLeft,
  FiCheckCircle,
  FiMail,
  FiPackage,
  FiShield,
  FiShoppingBag,
  FiTruck,
  FiUser,
} from 'react-icons/fi';
import { db } from '../firebase';
import { useAuth } from '../context/AuthContext';
import { resolveStoreContext } from '../utils/storeResolver';
import SeoHead from '../components/SeoHead';
import { buildBreadcrumbList, buildCanonicalUrl } from '../utils/seo';

const formatStoreHandle = (value = 'store') => (
  value
    .replace(/\..*$/, '')
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
    .join(' ')
);

const getStoreDescription = (storeOwner, isStorefront) => {
  if (!isStorefront) {
    return 'EasySell lets independent sellers and wholesalers launch public retail storefronts or buyer-verified private catalogs managed directly from Android and web.';
  }
  return (
    storeOwner?.storeDescription
    || storeOwner?.businessDescription
    || storeOwner?.description
    || 'We focus on reliable products, clear communication, and a smooth buying experience.'
  );
};

const servicePillars = [
  {
    title: 'Clear product guidance',
    description: 'Collections stay organized so buyers can compare variants, quantities, and pricing quickly.',
    icon: FiShoppingBag,
  },
  {
    title: 'Reliable order handling',
    description: 'Orders, verification, and dispatch updates are managed directly by the seller team.',
    icon: FiTruck,
  },
  {
    title: 'Transparent checkout',
    description: 'Every step—from cart review to payment confirmation—stays clear and trackable.',
    icon: FiShield,
  },
];

const supportPromises = [
  'Direct answers from the store team',
  'Live order status and payment verification',
  'Requests and support stay tied to the storefront',
];

const AboutUsPage = () => {
  const { storeConfig, effectiveStoreHandle } = useAuth();
  const context = resolveStoreContext();
  const isStorefront = context.type === 'subdomain' || context.type === 'customDomain';
  const subdomain = effectiveStoreHandle || context.handle || '';

  const [storeOwner, setStoreOwner] = useState(null);
  const [catalogueCount, setCatalogueCount] = useState(0);
  const [loading, setLoading] = useState(isStorefront);

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const descColor = useColorModeValue('#4B5563', '#9CA3AF');
  const mutedBg = useColorModeValue('#EEF2F6', '#222731');
  const accentColor = useColorModeValue('accent.600', 'accent.400');
  const accentSoft = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');

  useEffect(() => {
    if (!isStorefront) {
      setLoading(false);
      return;
    }

    const fetchStoreInfo = async () => {
      if (storeConfig?.uid) {
        setStoreOwner(storeConfig);
        try {
          const catQuery = query(collection(db, 'catalogues'), where('userId', '==', storeConfig.uid));
          const catSnapshot = await getDocs(catQuery);
          setCatalogueCount(catSnapshot.docs.length);
        } catch (error) {
          console.error('Failed to fetch store catalogues:', error);
        } finally {
          setLoading(false);
        }
        return;
      }

      if (!subdomain) {
        setLoading(false);
        return;
      }

      try {
        const storesRef = collection(db, 'stores');
        const ownerQuery = query(storesRef, where('storeHandle', '==', subdomain));
        const storeSnapshot = await getDocs(ownerQuery);

        if (storeSnapshot.empty) {
          setLoading(false);
          return;
        }

        const ownerData = storeSnapshot.docs[0].data();
        const ownerId = ownerData.ownerUid || storeSnapshot.docs[0].id;
        setStoreOwner({ id: ownerId, ...ownerData });

        const catRef = collection(db, 'catalogues');
        const catQuery = query(catRef, where('userId', '==', ownerId));
        const catSnapshot = await getDocs(catQuery);
        setCatalogueCount(catSnapshot.docs.length);
      } catch (error) {
        console.error('Failed to fetch store about info:', error);
      } finally {
        setLoading(false);
      }
    };

    fetchStoreInfo();
  }, [isStorefront, subdomain, storeConfig]);

  const storeName = useMemo(() => {
    if (!isStorefront) return 'EasySell';
    if (storeOwner?.businessName || storeOwner?.storeName) {
      return storeOwner.businessName || storeOwner.storeName;
    }
    return formatStoreHandle(subdomain || context.domain || 'Store');
  }, [isStorefront, storeOwner, subdomain, context.domain]);

  const storeDescription = getStoreDescription(storeOwner, isStorefront);

  const aboutJsonLd = useMemo(() => {
    const breadcrumbs = buildBreadcrumbList([
      { name: storeName, path: '/' },
      { name: 'About', path: '/about-us' },
    ]);
    const graph = [
      {
        '@type': 'AboutPage',
        name: `About ${storeName}`,
        description: storeDescription,
        url: buildCanonicalUrl('/about-us'),
      },
    ];
    if (breadcrumbs) graph.push(breadcrumbs);
    return { '@context': 'https://schema.org', '@graph': graph };
  }, [storeName, storeDescription]);

  if (loading) {
    return (
      <Box bg={pageBg} minH="100vh">
        <SeoHead
          title={`About ${storeName}`}
          siteName={storeName}
          description={storeDescription}
          canonicalPath="/about-us"
        />
        <Container maxW="container.xl" py={{ base: 8, md: 10 }} px={{ base: 4, md: 6 }}>
          <Skeleton height="240px" borderRadius="12px" mb={5} />
          <Skeleton height="160px" borderRadius="12px" />
        </Container>
      </Box>
    );
  }

  return (
    <Box bg={pageBg} minH="100vh" pb={16}>
      <SeoHead
        title={`About ${storeName}`}
        siteName={storeName}
        description={storeDescription}
        canonicalPath="/about-us"
        ogImage={storeOwner?.logoUrl || storeOwner?.profileImageUrl || undefined}
        jsonLd={aboutJsonLd}
      />

      <Container maxW="container.xl" py={{ base: 6, md: 10 }} px={{ base: 4, md: 6 }}>
        <Button
          as={RouterLink}
          to="/"
          variant="ghost"
          size="sm"
          leftIcon={<FiArrowLeft />}
          mb={5}
          color={descColor}
          _hover={{ color: textColor, bg: mutedBg }}
        >
          {isStorefront ? 'Back to storefront' : 'Back to home'}
        </Button>

        <Box
          bg={surfaceBg}
          borderWidth="1px"
          borderColor={borderColor}
          borderRadius="12px"
          p={{ base: 6, md: 10 }}
        >
          <Grid templateColumns={{ base: '1fr', xl: '1.15fr 0.85fr' }} gap={{ base: 8, xl: 10 }} alignItems="stretch">
            <Flex direction="column" justify="space-between">
              <Box>
                <Heading as="h1" color={textColor} fontSize={{ base: '2xl', md: '4xl' }} lineHeight="1.12" fontWeight="800">
                  {isStorefront ? `About ${storeName}` : 'About EasySell'}
                </Heading>

                <Text color={descColor} fontSize={{ base: 'md', md: 'lg' }} lineHeight="1.7" mt={4} maxW="64ch">
                  {storeDescription}
                </Text>
              </Box>

              {isStorefront ? (
                <SimpleGrid columns={{ base: 1, sm: 3 }} spacing={4} w="full" mt={7}>
                  <Box bg={mutedBg} borderWidth="1px" borderColor={borderColor} borderRadius="10px" px={4} py={3.5}>
                    <HStack spacing={2} color={textColor} mb={1}>
                      <Icon as={FiUser} boxSize={4} color={accentColor} />
                      <Text fontWeight="700" fontSize="xs">Managed by</Text>
                    </HStack>
                    <Text color={descColor} fontSize="sm" fontWeight="500" noOfLines={1}>
                      {storeOwner?.ownerName || storeName}
                    </Text>
                  </Box>

                  <Box bg={mutedBg} borderWidth="1px" borderColor={borderColor} borderRadius="10px" px={4} py={3.5}>
                    <HStack spacing={2} color={textColor} mb={1}>
                      <Icon as={FiPackage} boxSize={4} color={accentColor} />
                      <Text fontWeight="700" fontSize="xs">Collections</Text>
                    </HStack>
                    <Text color={descColor} fontSize="sm" fontWeight="600" className="tabular-nums">
                      {catalogueCount}
                    </Text>
                  </Box>

                  <Box bg={mutedBg} borderWidth="1px" borderColor={borderColor} borderRadius="10px" px={4} py={3.5}>
                    <HStack spacing={2} color={textColor} mb={1}>
                      <Icon as={FiShield} boxSize={4} color={accentColor} />
                      <Text fontWeight="700" fontSize="xs">Store handle</Text>
                    </HStack>
                    <Text color={descColor} fontSize="sm" fontWeight="500" noOfLines={1}>
                      {subdomain || context.domain || 'Storefront'}
                    </Text>
                  </Box>
                </SimpleGrid>
              ) : (
                <HStack spacing={3} mt={7} flexWrap="wrap">
                  <Button as={RouterLink} to="/signup" variant="solid" size="md">
                    Create store
                  </Button>
                  <Button as={RouterLink} to="/" variant="outline" size="md">
                    Browse storefronts
                  </Button>
                </HStack>
              )}
            </Flex>

            <Box
              bg={mutedBg}
              borderWidth="1px"
              borderColor={borderColor}
              borderRadius="12px"
              p={5}
            >
              <VStack align="stretch" spacing={4}>
                <Heading as="h2" size="md" color={textColor}>
                  Built for direct buying
                </Heading>

                <Divider borderColor={borderColor} />

                {servicePillars.map((pillar) => (
                  <HStack
                    key={pillar.title}
                    align="start"
                    spacing={3}
                    p={3.5}
                    borderRadius="10px"
                    bg={surfaceBg}
                    borderWidth="1px"
                    borderColor={borderColor}
                  >
                    <Center w="38px" h="38px" borderRadius="8px" bg={accentSoft} color={accentColor} flexShrink={0}>
                      <Icon as={pillar.icon} boxSize={4} />
                    </Center>
                    <Box>
                      <Text color={textColor} fontWeight="700" fontSize="sm">{pillar.title}</Text>
                      <Text color={descColor} fontSize="xs" lineHeight="1.6" mt={0.5}>
                        {pillar.description}
                      </Text>
                    </Box>
                  </HStack>
                ))}
              </VStack>
            </Box>
          </Grid>
        </Box>

        <SimpleGrid columns={{ base: 1, md: 3 }} spacing={5} mt={6}>
          <Box bg={surfaceBg} borderWidth="1px" borderColor={borderColor} borderRadius="12px" p={5}>
            <Center w="40px" h="40px" borderRadius="8px" bg={accentSoft} color={accentColor} mb={3.5}>
              <Icon as={FiTruck} boxSize={4.5} />
            </Center>
            <Heading as="h3" size="sm" color={textColor} mb={1.5}>Live order updates</Heading>
            <Text color={descColor} fontSize="sm" lineHeight="1.65">
              Orders are packed and dispatched with practical timelines and visible status tracking.
            </Text>
          </Box>

          <Box bg={surfaceBg} borderWidth="1px" borderColor={borderColor} borderRadius="12px" p={5}>
            <Center w="40px" h="40px" borderRadius="8px" bg={accentSoft} color={accentColor} mb={3.5}>
              <Icon as={FiMail} boxSize={4.5} />
            </Center>
            <Heading as="h3" size="sm" color={textColor} mb={1.5}>Direct store support</Heading>
            <Text color={descColor} fontSize="sm" lineHeight="1.65">
              Questions and product requests go directly to the store team for fast follow-up.
            </Text>
          </Box>

          <Box bg={surfaceBg} borderWidth="1px" borderColor={borderColor} borderRadius="12px" p={5}>
            <Center w="40px" h="40px" borderRadius="8px" bg={accentSoft} color={accentColor} mb={3.5}>
              <Icon as={FiCheckCircle} boxSize={4.5} />
            </Center>
            <Heading as="h3" size="sm" color={textColor} mb={1.5}>Focused buying flow</Heading>
            <Text color={descColor} fontSize="sm" lineHeight="1.65">
              Key actions stay visible so customers move from catalog browsing to checkout cleanly.
            </Text>
          </Box>
        </SimpleGrid>

        <Box
          mt={6}
          bg={surfaceBg}
          borderWidth="1px"
          borderColor={borderColor}
          borderRadius="12px"
          p={{ base: 6, md: 8 }}
        >
          <Grid templateColumns={{ base: '1fr', md: '1.1fr 0.9fr' }} gap={6} alignItems="center">
            <Box>
              <Heading as="h2" size="md" color={textColor}>
                Direct, simple communication
              </Heading>
              <Text color={descColor} fontSize="sm" mt={2.5} lineHeight="1.7" maxW="58ch">
                {isStorefront
                  ? 'This store keeps service practical: the team responds directly, order progress stays visible, and buyers never navigate unnecessary layers.'
                  : 'EasySell keeps B2B and retail storefronts focused: fast catalogs, verified pricing when needed, and direct seller-to-buyer communication.'}
              </Text>
              <Button as={RouterLink} to="/contact" variant="solid" size="md" mt={5}>
                {isStorefront ? 'Contact store' : 'Contact & support'}
              </Button>
            </Box>

            <Stack spacing={3}>
              {supportPromises.map((item) => (
                <HStack
                  key={item}
                  spacing={3}
                  px={4}
                  py={3}
                  bg={mutedBg}
                  borderRadius="10px"
                  borderWidth="1px"
                  borderColor={borderColor}
                >
                  <Center w="32px" h="32px" borderRadius="8px" bg={accentSoft} color={accentColor} flexShrink={0}>
                    <Icon as={FiCheckCircle} boxSize={4} />
                  </Center>
                  <Text color={textColor} fontWeight="600" fontSize="sm">{item}</Text>
                </HStack>
              ))}
            </Stack>
          </Grid>
        </Box>
      </Container>
    </Box>
  );
};

export default AboutUsPage;
