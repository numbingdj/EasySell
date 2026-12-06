import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { isStorePublic } from '../utils/storeAccess';
import { Center, VStack, Heading, Text, Button, Icon, Box, useColorModeValue } from '@chakra-ui/react';
import { FiClock, FiLock } from 'react-icons/fi';

const StatusNoticeCard = ({ icon, iconColor, title, description, onSignOut }) => {
  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');

  return (
    <Center minH="75vh" bg={pageBg} px={4}>
      <VStack
        spacing={5}
        p={8}
        borderWidth="1px"
        borderColor={borderColor}
        borderRadius="12px"
        boxShadow="card"
        maxW="md"
        w="full"
        textAlign="center"
        bg={cardBg}
      >
        <Box>
          <Icon as={icon} w={12} h={12} color={iconColor} />
        </Box>
        <Heading as="h1" size="md" color={textColor}>
          {title}
        </Heading>
        <Text color={mutedColor} fontSize="sm" lineHeight="1.6">
          {description}
        </Text>
        <Button variant="outline" size="md" onClick={onSignOut}>
          Sign out
        </Button>
      </VStack>
    </Center>
  );
};

const ProtectedRoute = ({ children }) => {
  const { currentUser, userData, signOut, storeConfig } = useAuth();
  const location = useLocation();

  if (!currentUser) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  // Even on public stores, ensure buyer profile doc exists so backend API calls succeed.
  if (!userData) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (isStorePublic(storeConfig)) {
    return children;
  }

  if (userData.status === 'pending') {
    return (
      <StatusNoticeCard
        icon={FiClock}
        iconColor="orange.400"
        title="Awaiting approval"
        description="Your buyer account is currently pending store approval. Pricing and ordering unlock once verified."
        onSignOut={() => signOut()}
      />
    );
  }

  if (userData.status === 'rejected') {
    return (
      <StatusNoticeCard
        icon={FiLock}
        iconColor="red.500"
        title="Access declined"
        description="Your buyer access request was declined by this store. Contact the seller to request re-verification."
        onSignOut={() => signOut()}
      />
    );
  }

  if (userData.status === undefined) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return children;
};

export default ProtectedRoute;
