import React from 'react';
import { Box, Button, Center, Heading, Text, VStack } from '@chakra-ui/react';

class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null };
  }

  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }

  componentDidCatch(error, errorInfo) {
    console.error('Uncaught UI error:', error, errorInfo);
  }

  render() {
    if (this.state.hasError) {
      return (
        <Center minH="60vh" px={6}>
          <VStack spacing={4} textAlign="center" maxW="md">
            <Heading size="md">Something went wrong</Heading>
            <Text fontSize="sm" color="gray.500">
              {this.state.error?.message || 'An unexpected error occurred while rendering this page.'}
            </Text>
            <Box>
              <Button colorScheme="blue" onClick={() => window.location.reload()}>
                Reload Page
              </Button>
            </Box>
          </VStack>
        </Center>
      );
    }

    return this.props.children;
  }
}

export default ErrorBoundary;
