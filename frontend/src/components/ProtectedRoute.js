import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { isStorePublic } from '../utils/storeAccess';
import { Center, VStack, Heading, Text, Button, Icon } from '@chakra-ui/react';
import { FiClock, FiLock } from 'react-icons/fi';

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
      <Center h="80vh">
        <VStack spacing={6} p={8} borderWidth={1} borderRadius="lg" shadow="lg" maxW="md" textAlign="center" bg="white">
          <Icon as={FiClock} w={16} h={16} color="orange.400" />
          <Heading size="lg">Awaiting Approval</Heading>
          <Text color="gray.600">
            Your account is currently pending admin approval. You cannot access this page yet.
          </Text>
          <Button colorScheme="teal" variant="outline" onClick={() => signOut()}>
            Sign Out
          </Button>
        </VStack>
      </Center>
    );
  }

  if (userData.status === 'rejected') {
    return (
      <Center h="80vh">
        <VStack spacing={6} p={8} borderWidth={1} borderRadius="lg" shadow="lg" maxW="md" textAlign="center" bg="white">
          <Icon as={FiLock} w={16} h={16} color="red.500" />
          <Heading size="lg" color="red.500">Access Denied</Heading>
          <Text color="gray.600">
            Your account has been rejected.
          </Text>
          <Button colorScheme="red" variant="outline" onClick={() => signOut()}>
            Sign Out
          </Button>
        </VStack>
      </Center>
    );
  }

  if (userData.status === undefined) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return children;
};

export default ProtectedRoute;
