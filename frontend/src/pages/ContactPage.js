import React, { useState, useEffect, useMemo } from 'react';
import {
  Container,
  Heading,
  VStack,
  Box,
  Text,
  useColorModeValue,
  Icon,
  Flex,
  Center,
  HStack,
  Skeleton,
  Button,
  Link,
} from '@chakra-ui/react';
import { useAuth } from '../context/AuthContext';
import { FiMail, FiPhone, FiMessageCircle, FiMapPin, FiArrowLeft, FiExternalLink, FiHelpCircle } from 'react-icons/fi';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import { resolveStoreContext } from '../utils/storeResolver';
import SeoHead from '../components/SeoHead';
import { buildBreadcrumbList, buildCanonicalUrl } from '../utils/seo';

const ContactPage = () => {
  const navigate = useNavigate();
  const { storeConfig, effectiveStoreHandle } = useAuth();
  const context = resolveStoreContext();
  const isStorefront = context.type === 'subdomain' || context.type === 'customDomain';
  const [contactData, setContactData] = useState(null);
  const [storeName, setStoreName] = useState('EasySell');
  const [loading, setLoading] = useState(true);

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const cardBorder = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const iconBg = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const iconColor = useColorModeValue('accent.600', 'accent.400');
  const itemHoverBg = useColorModeValue('#F1F5F9', '#222731');

  useEffect(() => {
    if (isStorefront && storeConfig) {
      setStoreName(storeConfig.businessName || storeConfig.storeName || effectiveStoreHandle || 'Store');
      setContactData({
        email: storeConfig.contactEmail || '',
        phone: storeConfig.contactPhone || storeConfig.phone || '',
        whatsapp: storeConfig.contactWhatsapp || '',
        address: storeConfig.contactAddress || storeConfig.address || '',
      });
    } else if (!isStorefront) {
      setStoreName('EasySell');
      setContactData(null);
    }
    setLoading(false);
  }, [isStorefront, storeConfig, effectiveStoreHandle]);

  const hasAnyContact =
    contactData && (contactData.email || contactData.phone || contactData.whatsapp || contactData.address);

  const contactDescription = isStorefront
    ? `Get in touch with ${storeName} via phone, email, or WhatsApp for catalog and order inquiries.`
    : 'Need help setting up your storefront or reaching a seller on EasySell? Find support guidance here.';

  const contactJsonLd = useMemo(() => {
    const breadcrumbs = buildBreadcrumbList([
      { name: storeName, path: '/' },
      { name: 'Contact', path: '/contact' },
    ]);
    const contactPageNode = {
      '@type': 'ContactPage',
      name: `Contact ${storeName}`,
      description: contactDescription,
      url: buildCanonicalUrl('/contact'),
    };
    const graph = [contactPageNode];
    if (isStorefront && hasAnyContact) {
      graph.push({
        '@type': 'Organization',
        name: storeName,
        url: buildCanonicalUrl('/'),
        ...(contactData.email ? { email: contactData.email } : {}),
        ...(contactData.phone ? { telephone: contactData.phone } : {}),
        ...(contactData.address
          ? { address: { '@type': 'PostalAddress', streetAddress: contactData.address } }
          : {}),
      });
    }
    if (breadcrumbs) graph.push(breadcrumbs);
    return { '@context': 'https://schema.org', '@graph': graph };
  }, [storeName, contactDescription, isStorefront, hasAnyContact, contactData]);

  const ContactItem = ({ icon, label, value, href }) => (
    <HStack
      spacing={4}
      p={4}
      borderRadius="10px"
      _hover={{ bg: itemHoverBg }}
      transition="background-color 0.16s ease"
      as={href ? 'a' : 'div'}
      href={href}
      target={href?.startsWith('http') ? '_blank' : undefined}
      rel={href?.startsWith('http') ? 'noopener noreferrer' : undefined}
      cursor={href ? 'pointer' : 'default'}
      w="full"
    >
      <Flex w={10} h={10} bg={iconBg} borderRadius="8px" align="center" justify="center" flexShrink={0}>
        <Icon as={icon} w={5} h={5} color={iconColor} />
      </Flex>
      <Box flex={1} minW={0}>
        <Text fontSize="xs" color={mutedColor} fontWeight="600">
          {label}
        </Text>
        <Text fontSize="sm" color={textColor} fontWeight="600" wordBreak="break-word">
          {value}
        </Text>
      </Box>
      {href && <Icon as={FiExternalLink} w={4} h={4} color={mutedColor} flexShrink={0} />}
    </HStack>
  );

  return (
    <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 12 }}>
      <SeoHead
        title={`Contact ${storeName}`}
        siteName={storeName}
        description={contactDescription}
        canonicalPath="/contact"
        ogImage={storeConfig?.logoUrl || storeConfig?.profileImageUrl || undefined}
        jsonLd={contactJsonLd}
      />

      <Container maxW="container.sm" px={{ base: 4, md: 6 }}>
        <Button
          variant="ghost"
          size="sm"
          leftIcon={<FiArrowLeft />}
          mb={6}
          onClick={() => navigate(-1)}
          color={mutedColor}
          _hover={{ color: textColor, bg: itemHoverBg }}
        >
          Back
        </Button>

        <Box bg={cardBg} borderWidth="1px" borderColor={cardBorder} borderRadius="12px" p={{ base: 6, md: 10 }} boxShadow="card">
          <VStack spacing={3} mb={7} textAlign="center">
            <Flex w={12} h={12} bg={iconBg} borderRadius="10px" align="center" justify="center">
              <Icon as={isStorefront ? FiMail : FiHelpCircle} w={6} h={6} color={iconColor} />
            </Flex>
            <Heading as="h1" size="lg" color={textColor}>
              {isStorefront ? 'Contact us' : 'Support & inquiries'}
            </Heading>
            <Text color={mutedColor} fontSize="sm" maxW="42ch">
              {isStorefront
                ? `Get in touch with ${storeName}`
                : 'Looking for a specific seller or launching your own digital storefront?'}
            </Text>
          </VStack>

          {loading ? (
            <VStack spacing={4}>
              <Skeleton h="60px" borderRadius="10px" w="full" />
              <Skeleton h="60px" borderRadius="10px" w="full" />
              <Skeleton h="60px" borderRadius="10px" w="full" />
            </VStack>
          ) : !isStorefront ? (
            <VStack spacing={4} textAlign="center" py={2}>
              <Text color={mutedColor} fontSize="sm" lineHeight="1.65" maxW="46ch">
                Individual stores manage their own catalog, pricing, and customer support. Open any active storefront from the directory to see its direct phone, email, or WhatsApp details.
              </Text>
              <Box w="full" p={4} borderRadius="10px" borderWidth="1px" borderColor={cardBorder} textAlign="left">
                <Text fontSize="xs" fontWeight="700" color={textColor} mb={1}>
                  Platform &amp; Grievance Redressal
                </Text>
                <Text fontSize="xs" color={mutedColor} lineHeight="1.6">
                  For storefront disputes, data privacy inquiries, or buyer grievances, review our{' '}
                  <Link as={RouterLink} to="/privacy-policy" color={iconColor} fontWeight="600" textDecoration="underline">
                    Privacy Policy
                  </Link>
                  {', '}
                  <Link as={RouterLink} to="/terms" color={iconColor} fontWeight="600" textDecoration="underline">
                    Terms of Service
                  </Link>
                  {', and '}
                  <Link as={RouterLink} to="/shipping-refund-policy" color={iconColor} fontWeight="600" textDecoration="underline">
                    Shipping &amp; Refund Policy
                  </Link>
                  . Inquiries are acknowledged within 48 hours and resolved within 30 days.
                </Text>
              </Box>
              <HStack spacing={3} pt={2} flexWrap="wrap" justify="center">
                <Button as={RouterLink} to="/" variant="solid" size="md">
                  Browse storefronts
                </Button>
                <Button as={RouterLink} to="/signup" variant="outline" size="md">
                  Create store
                </Button>
              </HStack>
            </VStack>
          ) : hasAnyContact ? (
            <VStack spacing={1} align="stretch">
              {contactData.email && (
                <ContactItem icon={FiMail} label="Email" value={contactData.email} href={`mailto:${contactData.email}`} />
              )}
              {contactData.phone && (
                <ContactItem icon={FiPhone} label="Phone" value={contactData.phone} href={`tel:${contactData.phone}`} />
              )}
              {contactData.whatsapp && (
                <ContactItem
                  icon={FiMessageCircle}
                  label="WhatsApp"
                  value={contactData.whatsapp}
                  href={`https://wa.me/${contactData.whatsapp.replace(/\D/g, '')}`}
                />
              )}
              {contactData.address && (
                <ContactItem icon={FiMapPin} label="Address" value={contactData.address} />
              )}

              {contactData.whatsapp && (
                <Button
                  as="a"
                  href={`https://wa.me/${contactData.whatsapp.replace(/\D/g, '')}?text=${encodeURIComponent('Hi! I visited your store and would like to get in touch.')}`}
                  target="_blank"
                  rel="noopener noreferrer"
                  mt={4}
                  w="full"
                  h="46px"
                  bg="#16A34A"
                  color="white"
                  borderRadius="8px"
                  fontWeight="700"
                  leftIcon={<Icon as={FiMessageCircle} />}
                  _hover={{ bg: '#15803D' }}
                >
                  Chat on WhatsApp
                </Button>
              )}
            </VStack>
          ) : (
            <Center py={8}>
              <VStack spacing={3}>
                <Icon as={FiMail} w={9} h={9} color={mutedColor} opacity={0.5} />
                <Text color={mutedColor} fontSize="sm" textAlign="center">
                  Contact information has not been configured by this store yet.
                </Text>
              </VStack>
            </Center>
          )}
        </Box>
      </Container>
    </Box>
  );
};

export default ContactPage;
