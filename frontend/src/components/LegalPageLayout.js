import React, { useMemo } from 'react';
import {
  Box,
  Button,
  Container,
  Divider,
  Heading,
  HStack,
  Icon,
  Link,
  Text,
  VStack,
  useColorModeValue,
} from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { FiArrowLeft, FiShield } from 'react-icons/fi';
import { useAuth } from '../context/AuthContext';
import { resolveStoreContext } from '../utils/storeResolver';
import SeoHead from './SeoHead';
import { buildBreadcrumbList, buildCanonicalUrl } from '../utils/seo';

export const PolicySection = ({ heading, children }) => {
  const headingColor = useColorModeValue('#111827', '#F3F4F6');
  const bodyColor = useColorModeValue('#374151', '#D1D5DB');

  return (
    <Box as="section">
      <Heading as="h2" size="sm" color={headingColor} fontWeight="700" mb={2}>
        {heading}
      </Heading>
      <VStack align="stretch" spacing={2.5} color={bodyColor} fontSize="sm" lineHeight="1.75" maxW="70ch">
        {children}
      </VStack>
    </Box>
  );
};

const formatHandle = (value = 'Store') => (
  String(value || 'Store')
    .replace(/\..*$/, '')
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
    .join(' ')
);

const LegalPageLayout = ({
  title,
  description,
  canonicalPath,
  lastUpdated = 'December 2026',
  children,
}) => {
  const { storeConfig, effectiveStoreHandle } = useAuth();
  const context = resolveStoreContext();
  const isStorefront = context.type === 'subdomain' || context.type === 'customDomain';

  const entityName = isStorefront
    ? (storeConfig?.businessName || storeConfig?.storeName || formatHandle(effectiveStoreHandle || context.handle || context.domain))
    : 'EasySell';

  const contact = useMemo(() => ({
    email: storeConfig?.contactEmail || '',
    phone: storeConfig?.contactPhone || storeConfig?.phone || '',
    whatsapp: storeConfig?.contactWhatsapp || '',
    address: storeConfig?.contactAddress || storeConfig?.address || '',
  }), [storeConfig]);

  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const surfaceBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const mutedBg = useColorModeValue('#EEF2F6', '#222731');
  const accentSoft = useColorModeValue('#EFF6FF', 'rgba(37, 99, 235, 0.16)');
  const accentColor = useColorModeValue('accent.600', 'accent.400');

  const jsonLd = useMemo(() => {
    const breadcrumbs = buildBreadcrumbList([
      { name: entityName, path: '/' },
      { name: title, path: canonicalPath },
    ]);
    const graph = [
      {
        '@type': 'WebPage',
        name: `${title} — ${entityName}`,
        description,
        url: buildCanonicalUrl(canonicalPath),
      },
    ];
    if (breadcrumbs) graph.push(breadcrumbs);
    return { '@context': 'https://schema.org', '@graph': graph };
  }, [entityName, title, description, canonicalPath]);

  return (
    <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 10 }}>
      <SeoHead
        title={title}
        siteName={entityName}
        description={description}
        canonicalPath={canonicalPath}
        ogImage={storeConfig?.logoUrl || storeConfig?.profileImageUrl || undefined}
        jsonLd={jsonLd}
      />

      <Container maxW="container.md" px={{ base: 4, md: 6 }}>
        <Button
          as={RouterLink}
          to="/"
          variant="ghost"
          size="sm"
          leftIcon={<FiArrowLeft />}
          mb={5}
          color={mutedColor}
          _hover={{ color: textColor, bg: mutedBg }}
        >
          {isStorefront ? 'Back to storefront' : 'Back to home'}
        </Button>

        <Box
          bg={surfaceBg}
          borderWidth="1px"
          borderColor={borderColor}
          borderRadius="12px"
          p={{ base: 6, md: 9 }}
          boxShadow="card"
        >
          <HStack spacing={3} mb={4}>
            <Box w={10} h={10} borderRadius="8px" bg={accentSoft} color={accentColor} display="flex" alignItems="center" justifyContent="center" flexShrink={0}>
              <Icon as={FiShield} boxSize={5} />
            </Box>
            <Box>
              <Heading as="h1" size="lg" color={textColor} fontWeight="800">
                {title}
              </Heading>
              <Text fontSize="xs" color={mutedColor} mt={0.5}>
                Applies to {entityName} · Last updated {lastUpdated}
              </Text>
            </Box>
          </HStack>

          <Divider borderColor={borderColor} mb={6} />

          <VStack align="stretch" spacing={6}>
            {typeof children === 'function' ? children({ isStorefront, entityName, contact }) : children}

            <Divider borderColor={borderColor} />

            <Box bg={mutedBg} borderRadius="10px" p={4} borderWidth="1px" borderColor={borderColor}>
              <Text fontSize="xs" fontWeight="700" color={textColor} mb={1}>
                Grievance &amp; Support Contact
              </Text>
              <Text fontSize="xs" color={mutedColor} lineHeight="1.6">
                {isStorefront && (contact.email || contact.phone || contact.address)
                  ? `Contact ${entityName}${contact.email ? ` at ${contact.email}` : ''}${contact.phone ? ` or ${contact.phone}` : ''}${contact.address ? ` (${contact.address})` : ''}.`
                  : `For order support or grievance redressal, visit the Contact page for ${entityName}. Inquiries are acknowledged within 48 hours and resolved within 30 days.`}
              </Text>
              <Link as={RouterLink} to="/contact" fontSize="xs" fontWeight="600" color={accentColor} mt={1.5} display="inline-block">
                Go to Contact page
              </Link>
            </Box>
          </VStack>
        </Box>
      </Container>
    </Box>
  );
};

export default LegalPageLayout;
