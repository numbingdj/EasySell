import React, { useState, useEffect, useMemo } from 'react';
import { Link as RouterLink, useParams } from 'react-router-dom';
import { doc, getDoc, collection, getDocs, query, where } from 'firebase/firestore';
import { db } from '../firebase';
import {
  Container,
  Heading,
  SimpleGrid,
  Box,
  Text,
  Button,
  VStack,
  HStack,
  Input,
  Select,
  useToast,
  Flex,
  Icon,
  InputGroup,
  InputLeftElement,
  useColorModeValue,
  Skeleton,
  Center,
  Link,
} from '@chakra-ui/react';
import { FiArrowLeft, FiLock, FiSearch } from 'react-icons/fi';
import ProductCard from '../components/ProductCard';
import { useAuth } from '../context/AuthContext';
import { canViewStorePricing, isStorePublic } from '../utils/storeAccess';
import { getAvailableSortOptions, sortCatalogueProducts } from '../utils/catalogueSort';
import SeoHead from '../components/SeoHead';
import { buildCatalogueJsonLd } from '../utils/seo';

const CataloguePage = () => {
  const { catalogueId } = useParams();
  const toast = useToast();
  const { storeConfig, storeConfigLoaded, currentUser, userData, effectiveStoreHandle } = useAuth();
  const storeTitle = storeConfig?.businessName || storeConfig?.storeName || effectiveStoreHandle || 'EasySell';

  const [catalogue, setCatalogue] = useState(null);
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('All');
  const [sortBy, setSortBy] = useState('featured');

  const isPublicStore = isStorePublic(storeConfig);
  const hasAccess = canViewStorePricing({
    storeConfig,
    storeConfigLoaded,
    currentUser,
    userData,
  });

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const descColor = useColorModeValue('#4B5563', '#9CA3AF');
  const mutedBg = useColorModeValue('#EEF2F6', '#222731');
  const chipActiveBg = useColorModeValue('#111827', '#F3F4F6');
  const chipActiveColor = useColorModeValue('#FFFFFF', '#111827');
  const noticeBg = useColorModeValue('#FFFBEB', 'rgba(245, 158, 11, 0.12)');
  const noticeBorder = useColorModeValue('#FDE68A', 'rgba(245, 158, 11, 0.3)');
  const noticeText = useColorModeValue('#92400E', '#FCD34D');

  useEffect(() => {
    const fetchData = async () => {
      setLoading(true);
      try {
        const catalogueRef = doc(db, 'catalogues', catalogueId);
        const catalogueSnap = await getDoc(catalogueRef);

        if (catalogueSnap.exists()) {
          setCatalogue({ id: catalogueSnap.id, ...catalogueSnap.data() });
        } else {
          toast({
            title: 'Collection not found',
            description: 'The requested collection does not exist.',
            status: 'error',
            duration: 5000,
            isClosable: true,
          });
          setLoading(false);
          return;
        }

        const productsRef = collection(db, 'products');
        const productsQuery = query(productsRef, where('catalogueId', '==', catalogueId));
        const productsSnap = await getDocs(productsQuery);

        const fetchedProducts = productsSnap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((p) => p.isVisibleInCatalogue !== false);

        setProducts(fetchedProducts);
      } catch (error) {
        console.error('Error fetching catalogue:', error);
        toast({
          title: 'Unable to load collection',
          description: 'Please refresh and try again.',
          status: 'error',
          duration: 5000,
          isClosable: true,
        });
      } finally {
        setLoading(false);
      }
    };

    fetchData();
  }, [catalogueId, toast]);

  const sortOptions = useMemo(() => getAvailableSortOptions(hasAccess), [hasAccess]);
  const activeSortBy = !hasAccess && sortBy.startsWith('price-') ? 'featured' : sortBy;

  const filteredProducts = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const matched = products.filter((product) => {
      const matchesSearch = !q || product.title?.toLowerCase().includes(q) || product.sku?.toLowerCase().includes(q);
      const matchesCategory = categoryFilter === 'All' || product.category === categoryFilter;
      return matchesSearch && matchesCategory;
    });
    return sortCatalogueProducts(matched, activeSortBy, hasAccess);
  }, [products, searchQuery, categoryFilter, activeSortBy, hasAccess]);

  const categories = ['All', ...new Set(products.map((p) => p.category).filter(Boolean))];

  if (loading) {
    return (
      <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 10 }}>
        <SeoHead
          title="Collection"
          siteName={storeTitle}
          description={`Browse products in this collection from ${storeTitle}.`}
          canonicalPath={`/catalogue/${catalogueId}`}
        />
        <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
          <Skeleton height="120px" borderRadius="12px" mb={6} />
          <Skeleton height="44px" maxW="420px" borderRadius="8px" mb={6} />
          <SimpleGrid columns={{ base: 2, md: 3, lg: 4 }} spacing={5}>
            {[1, 2, 3, 4, 5, 6, 7, 8].map((i) => (
              <Skeleton key={i} height="290px" borderRadius="12px" />
            ))}
          </SimpleGrid>
        </Container>
      </Box>
    );
  }

  if (!catalogue) {
    return (
      <Box bg={pageBg} minH="100vh">
        <SeoHead
          title="Collection Not Found"
          siteName={storeTitle}
          description="The requested collection does not exist."
          noindex
        />
        <Center py={28}>
          <VStack spacing={4}>
            <Heading color={textColor} size="lg">Collection not found</Heading>
            <Button as={RouterLink} to="/" variant="outline">
              Back to store
            </Button>
          </VStack>
        </Center>
      </Box>
    );
  }

  return (
    <Box minH="100vh" pb={16} bg={pageBg}>
      <SeoHead
        title={catalogue.name}
        siteName={storeTitle}
        description={
          catalogue.description
          || `Browse ${products.length} products in ${catalogue.name} from ${storeTitle}.`
        }
        canonicalPath={`/catalogue/${catalogueId}`}
        ogImage={catalogue.imageUrl || storeConfig?.logoUrl || storeConfig?.profileImageUrl || undefined}
        jsonLd={buildCatalogueJsonLd({
          storeName: storeTitle,
          catalogue,
          products,
        })}
      />
      <Box bg={surfaceBg} borderBottomWidth="1px" borderColor={borderColor}>
        <Container maxW="container.xl" py={{ base: 6, md: 9 }} px={{ base: 4, md: 6 }}>
          <Link
            as={RouterLink}
            to="/"
            display="inline-flex"
            alignItems="center"
            gap={1.5}
            fontSize="xs"
            fontWeight="600"
            color={descColor}
            _hover={{ color: textColor }}
            mb={3}
          >
            <FiArrowLeft />
            All collections
          </Link>

          <Flex
            direction={{ base: 'column', md: 'row' }}
            justify="space-between"
            align={{ base: 'flex-start', md: 'flex-end' }}
            gap={4}
          >
            <Box maxW="680px">
              <Heading fontSize={{ base: '2xl', md: '3xl' }} color={textColor} fontWeight="800">
                {catalogue.name}
              </Heading>
              {catalogue.description && (
                <Text color={descColor} fontSize="sm" mt={1.5} lineHeight="1.6">
                  {catalogue.description}
                </Text>
              )}
            </Box>

            <Text fontSize="xs" fontWeight="600" color={descColor} className="tabular-nums">
              {filteredProducts.length} {filteredProducts.length === 1 ? 'item' : 'items'}
            </Text>
          </Flex>

          {storeConfigLoaded && storeConfig && !isPublicStore && !hasAccess && (
            <Flex
              mt={5}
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
                        ? 'Your buyer verification is pending approval. Prices remain hidden until approved.'
                        : userData?.status === 'rejected'
                          ? 'Your buyer verification was declined. Contact the seller for access.'
                          : 'Complete buyer verification to unlock pricing and ordering.')
                    : 'Private catalog: prices are hidden until you sign in and are approved by the seller.'}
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

      <Container maxW="container.xl" pt={6} px={{ base: 4, md: 6 }}>
        <Flex
          direction={{ base: 'column', md: 'row' }}
          justify="space-between"
          align={{ base: 'stretch', md: 'center' }}
          gap={3}
        >
          <Flex gap={3} direction={{ base: 'column', sm: 'row' }} flex={{ md: '1' }} maxW={{ md: '560px' }}>
            <InputGroup flex="1">
              <InputLeftElement pointerEvents="none" h="full">
                <Icon as={FiSearch} color={descColor} />
              </InputLeftElement>
              <Input
                aria-label="Search products in collection"
                placeholder="Search by item name or SKU"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                bg={surfaceBg}
                borderColor={borderColor}
                borderRadius="8px"
                h="40px"
                fontSize="sm"
              />
            </InputGroup>

            <Select
              aria-label="Sort products"
              value={activeSortBy}
              onChange={(e) => setSortBy(e.target.value)}
              bg={surfaceBg}
              borderColor={borderColor}
              borderRadius="8px"
              h="40px"
              fontSize="sm"
              w={{ base: 'full', sm: '190px' }}
              flexShrink={0}
            >
              {sortOptions.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </Select>
          </Flex>

          {categories.length > 1 && (
            <Flex
              overflowX="auto"
              gap={2}
              py={1}
              css={{
                '&::-webkit-scrollbar': { display: 'none' },
                msOverflowStyle: 'none',
                scrollbarWidth: 'none',
              }}
            >
              {categories.map((cat) => {
                const active = categoryFilter === cat;
                return (
                  <Button
                    key={cat}
                    onClick={() => setCategoryFilter(cat)}
                    borderRadius="8px"
                    size="sm"
                    px={3.5}
                    h="34px"
                    bg={active ? chipActiveBg : surfaceBg}
                    color={active ? chipActiveColor : descColor}
                    borderWidth="1px"
                    borderColor={active ? chipActiveBg : borderColor}
                    _hover={{ bg: active ? chipActiveBg : mutedBg }}
                    whiteSpace="nowrap"
                    fontWeight="600"
                    fontSize="xs"
                  >
                    {cat}
                  </Button>
                );
              })}
            </Flex>
          )}
        </Flex>

        {filteredProducts.length > 0 ? (
          <SimpleGrid columns={{ base: 2, md: 3, lg: 4 }} spacing={{ base: 3.5, md: 5 }} mt={6}>
            {filteredProducts.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </SimpleGrid>
        ) : (
          <Center py={16}>
            <VStack spacing={3}>
              <Flex w={12} h={12} bg={mutedBg} borderRadius="10px" align="center" justify="center">
                <Icon as={FiSearch} w={5} h={5} color={descColor} />
              </Flex>
              <Text color={descColor} fontSize="sm" fontWeight="500">
                No items match your current filter.
              </Text>
              {(searchQuery || categoryFilter !== 'All') && (
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => {
                    setSearchQuery('');
                    setCategoryFilter('All');
                  }}
                >
                  Clear filters
                </Button>
              )}
            </VStack>
          </Center>
        )}
      </Container>
    </Box>
  );
};

export default CataloguePage;
