import React, { useState, useEffect } from 'react';
import {
  Container,
  Heading,
  Box,
  Text,
  Button,
  useColorModeValue,
  Icon,
  Flex,
  SimpleGrid,
  VStack,
  HStack,
  Center,
  Image,
  Skeleton,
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
} from 'react-icons/fi';
import SeoHead from '../components/SeoHead';
import { buildPlatformJsonLd } from '../utils/seo';

const CapabilityItem = ({ icon, title, description }) => {
  const bg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const iconBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const iconColor = useColorModeValue('accent.600', 'accent.400');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const descColor = useColorModeValue('#4B5563', '#9CA3AF');

  return (
    <Box p={6} bg={bg} borderWidth="1px" borderColor={borderColor} borderRadius="12px">
      <Flex w={10} h={10} bg={iconBg} borderRadius="8px" align="center" justify="center" mb={4} color={iconColor}>
        <Icon as={icon} boxSize={5} />
      </Flex>
      <Heading size="sm" mb={2} color={textColor} fontWeight="700">
        {title}
      </Heading>
      <Text color={descColor} fontSize="sm" lineHeight="1.65">
        {description}
      </Text>
    </Box>
  );
};

const StoreCard = ({ store }) => {
  const bg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const borderHover = useColorModeValue('#94A3B8', '#4B5563');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const descColor = useColorModeValue('#4B5563', '#9CA3AF');
  const handleColor = useColorModeValue('#1D4ED8', '#60A5FA');
  const avatarBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');

  const hostname = window.location.hostname;
  const port = window.location.port;
  const protocol = window.location.protocol;
  const storeUrl = hostname.includes('localhost')
    ? `${protocol}//${store.storeHandle}.localhost${port ? ':' + port : ''}`
    : `${protocol}//${store.storeHandle}.${ROOT_DOMAIN}`;
  const displayName = store.businessName || store.storeName || store.storeHandle;
  const logoSrc = store.logoUrl || store.profileImageUrl || '';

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
      p={5}
      _hover={{ borderColor: borderHover, shadow: 'cardHover' }}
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
          <Text fontWeight="700" fontSize="sm" color={textColor} noOfLines={1}>
            {displayName}
          </Text>
          <HStack spacing={1} mt={0.5}>
            <Icon as={FiLink} boxSize={3} color={handleColor} />
            <Text fontSize="xs" fontWeight="600" color={handleColor} noOfLines={1}>
              {store.storeHandle}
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

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const headingColor = useColorModeValue('#111827', '#F3F4F6');
  const subtitleColor = useColorModeValue('#4B5563', '#9CA3AF');

  return (
    <Box bg={pageBg}>
      <SeoHead
        title="EasySell — Multi-Tenant Storefronts & B2B Wholesale Catalogs"
        siteName="EasySell"
        description="Publish a public retail storefront or buyer-verified private wholesale catalog with bulk pricing tiers, MOQ rules, and direct UPI ordering."
        canonicalPath="/"
        keywords="EasySell, B2B wholesale catalog, digital storefront, bulk pricing, wholesale ordering, multi-tenant ecommerce"
        jsonLd={buildPlatformJsonLd({ stores })}
      />
      <Box as="section" bg={surfaceBg} borderBottomWidth="1px" borderColor={borderColor}>
        <Container maxW="container.xl" py={{ base: 14, md: 20 }} px={{ base: 4, md: 6 }}>
          <VStack align="flex-start" spacing={5} maxW="680px">
            <Heading
              as="h1"
              fontSize={{ base: '3xl', md: '5xl' }}
              fontWeight="800"
              color={headingColor}
              lineHeight="1.1"
            >
              Run your catalog, pricing rules, and orders from one place.
            </Heading>
            <Text fontSize={{ base: 'md', md: 'lg' }} color={subtitleColor} lineHeight="1.65" maxW="58ch">
              Publish a public storefront or a buyer-verified private wholesale catalog from the EasySell Android seller app.
            </Text>
            <HStack spacing={3} pt={1} flexWrap="wrap">
              <Button as={RouterLink} to="/signup" size="lg" variant="solid">
                Create store
              </Button>
              <Button size="lg" variant="outline" onClick={scrollToStores}>
                Browse stores
              </Button>
            </HStack>
          </VStack>
        </Container>
      </Box>

      <Container maxW="container.xl" py={{ base: 12, md: 16 }} px={{ base: 4, md: 6 }}>
        <Heading size="lg" color={headingColor} mb={6}>
          Built for direct and B2B selling
        </Heading>
        <SimpleGrid columns={{ base: 1, md: 2, lg: 4 }} spacing={5}>
          <CapabilityItem
            icon={FiShoppingBag}
            title="Public or private storefronts"
            description={`Serve open retail catalogs or require buyer approval before showing prices at yourname.${ROOT_DOMAIN}.`}
          />
          <CapabilityItem
            icon={FiBox}
            title="Variants and bulk tiers"
            description="Configure product options, minimum order quantities, stock tracking, and volume discount slabs."
          />
          <CapabilityItem
            icon={FiBell}
            title="Direct order notifications"
            description="Receive instant order alerts, approve buyer requests, and verify UPI payment proofs from Android."
          />
          <CapabilityItem
            icon={FiBarChart2}
            title="Store analytics and rewards"
            description="Track storefront visits, order volume, and buyer loyalty points without external plugins."
          />
        </SimpleGrid>
      </Container>

      <Box as="section" id="browse-stores" bg={surfaceBg} borderTopWidth="1px" borderColor={borderColor} py={{ base: 12, md: 16 }}>
        <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
          <Flex justify="space-between" align="baseline" mb={6} flexWrap="wrap" gap={2}>
            <Box>
              <Heading size="lg" color={headingColor}>
                Active storefronts
              </Heading>
              <Text color={subtitleColor} fontSize="sm" mt={1}>
                Open any store below to browse its published collections.
              </Text>
            </Box>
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
          ) : (
            <SimpleGrid columns={{ base: 1, sm: 2, md: 3, lg: 4 }} spacing={4}>
              {stores.map((store) => (
                <StoreCard key={store.id} store={store} />
              ))}
            </SimpleGrid>
          )}
        </Container>
      </Box>
    </Box>
  );
};

export default HomePage;
