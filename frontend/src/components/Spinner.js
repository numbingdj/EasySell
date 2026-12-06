import React from 'react';
import { Center, Spinner, VStack, Text, useColorModeValue } from '@chakra-ui/react';

const SpinnerComponent = ({ message = 'Loading...' }) => {
  const bg = useColorModeValue('#F6F8FA', '#12151B');
  const textColor = useColorModeValue('#4B5563', '#9CA3AF');
  const spinnerColor = useColorModeValue('accent.600', 'accent.400');
  const emptyColor = useColorModeValue('#DCE2EA', '#2A303C');

  return (
    <Center h="75vh" bg={bg} role="status" aria-live="polite">
      <VStack spacing={4}>
        <Spinner
          size="lg"
          color={spinnerColor}
          thickness="3px"
          speed="0.8s"
          emptyColor={emptyColor}
        />
        <Text fontSize="sm" color={textColor} fontWeight="500">
          {message}
        </Text>
      </VStack>
    </Center>
  );
};

export default SpinnerComponent;
