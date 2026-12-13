import React from 'react';
import { Link as RouterLink } from 'react-router-dom';
import {
  Box,
  Center,
  Flex,
  HStack,
  Icon,
  Text,
  useColorModeValue,
} from '@chakra-ui/react';
import { FiCheck } from 'react-icons/fi';

const STEPS = [
  { id: 1, label: 'Cart' },
  { id: 2, label: 'Shipping & review' },
  { id: 3, label: 'Payment' },
];

const CheckoutStepper = ({ activeStep = 1 }) => {
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const activeColor = useColorModeValue('accent.600', 'accent.400');
  const activeTextColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedTextColor = useColorModeValue('#6B7280', '#9CA3AF');
  const inactiveBg = useColorModeValue('#EEF2F6', '#222731');
  const connectorActive = useColorModeValue('accent.600', 'accent.400');

  return (
    <Box
      as="nav"
      aria-label="Checkout progress"
      bg={cardBg}
      borderWidth="1px"
      borderColor={borderColor}
      borderRadius="12px"
      px={{ base: 4, md: 6 }}
      py={3.5}
      mb={6}
    >
      <Flex as="ol" listStyleType="none" align="center" justify="space-between" gap={{ base: 2, sm: 4 }} m={0} p={0}>
        {STEPS.map((step, index) => {
          const isCompleted = step.id < activeStep;
          const isCurrent = step.id === activeStep;
          const isLinkToCart = step.id === 1 && activeStep === 2;

          const stepContent = (
            <HStack spacing={2.5} minW="fit-content">
              <Center
                boxSize="24px"
                borderRadius="full"
                bg={isCompleted || isCurrent ? activeColor : inactiveBg}
                color={isCompleted || isCurrent ? '#FFFFFF' : mutedTextColor}
                fontSize="xs"
                fontWeight="700"
                className="tabular-nums"
                flexShrink={0}
              >
                {isCompleted ? <Icon as={FiCheck} boxSize={3.5} /> : step.id}
              </Center>
              <Text
                fontSize={{ base: 'xs', sm: 'sm' }}
                fontWeight={isCurrent ? '700' : '600'}
                color={isCurrent ? activeTextColor : mutedTextColor}
                whiteSpace="nowrap"
              >
                {step.label}
              </Text>
            </HStack>
          );

          return (
            <React.Fragment key={step.id}>
              <Box as="li" aria-current={isCurrent ? 'step' : undefined}>
                {isLinkToCart ? (
                  <Box
                    as={RouterLink}
                    to="/cart"
                    aria-label="Return to cart"
                    _hover={{ opacity: 0.85 }}
                  >
                    {stepContent}
                  </Box>
                ) : (
                  stepContent
                )}
              </Box>

              {index < STEPS.length - 1 && (
                <Box
                  aria-hidden="true"
                  flex="1"
                  h="2px"
                  bg={isCompleted ? connectorActive : borderColor}
                  borderRadius="full"
                  minW="12px"
                  display={{ base: 'none', sm: 'block' }}
                />
              )}
            </React.Fragment>
          );
        })}
      </Flex>
    </Box>
  );
};

export default CheckoutStepper;
