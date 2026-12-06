import React from 'react';
import { Heading, Text, Button, Center, VStack, HStack, useColorModeValue } from '@chakra-ui/react';
import { Link as RouterLink } from 'react-router-dom';
import { FiHome, FiMail } from 'react-icons/fi';
import SeoHead from '../components/SeoHead';

const NotFoundPage = () => {
  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const codeColor = useColorModeValue('accent.600', 'accent.400');

  return (
    <Center minH="75vh" bg={pageBg} px={6}>
      <SeoHead
        title="Page Not Found"
        siteName="EasySell"
        description="The page you requested could not be found."
        noindex
      />
      <VStack spacing={4} textAlign="center" maxW="420px">
        <Text fontSize="6xl" fontWeight="800" color={codeColor} lineHeight="1" letterSpacing="-0.03em" className="tabular-nums">
          404
        </Text>
        <Heading as="h1" size="lg" color={textColor} fontWeight="800">
          Page not found
        </Heading>
        <Text color={mutedColor} fontSize="sm" lineHeight="1.65">
          The page you are looking for does not exist or may have moved.
        </Text>
        <HStack spacing={3} pt={2} flexWrap="wrap" justify="center">
          <Button as={RouterLink} to="/" variant="solid" leftIcon={<FiHome />}>
            Go home
          </Button>
          <Button as={RouterLink} to="/contact" variant="outline" leftIcon={<FiMail />}>
            Contact support
          </Button>
        </HStack>
      </VStack>
    </Center>
  );
};

export default NotFoundPage;
