import React from 'react';
import {
  Box,
  Flex,
  Heading,
  Button,
  Badge,
  IconButton,
  HStack,
  Avatar,
  Menu,
  MenuButton,
  MenuList,
  MenuItem,
  MenuDivider,
  Text,
  useColorModeValue,
  Container,
  Drawer,
  DrawerBody,
  DrawerHeader,
  DrawerOverlay,
  DrawerContent,
  DrawerCloseButton,
  useDisclosure,
  VStack,
  Divider,
  useColorMode,
} from '@chakra-ui/react';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import {
  FiSun,
  FiMoon,
  FiShoppingCart,
  FiLogOut,
  FiUser,
  FiMenu,
  FiPackage,
  FiChevronRight,
  FiStar,
  FiLock,
} from 'react-icons/fi';
import { useCart } from '../context/CartContext';
import { useAuth } from '../context/AuthContext';
import { resolveStoreContext } from '../utils/storeResolver';
import { canViewStorePricing, isStorePublic } from '../utils/storeAccess';
import BrandMark from './BrandMark';
import { Image } from '@chakra-ui/react';

const formatStoreLabel = (value = 'Store') => (
  value
    .replace(/\..*$/, '')
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((chunk) => chunk.charAt(0).toUpperCase() + chunk.slice(1))
    .join(' ')
);

const Navbar = ({ storeContext }) => {
  const { itemCount } = useCart();
  const { currentUser, userData, signOut, storeConfig, storeConfigLoaded, buyerPoints } = useAuth();
  const navigate = useNavigate();
  const { isOpen, onOpen, onClose } = useDisclosure();
  const { colorMode, toggleColorMode } = useColorMode();

  const context = storeContext || resolveStoreContext();
  const isStorefront = context.type === 'subdomain' || context.type === 'customDomain';
  const storeLabel = isStorefront
    ? (storeConfig?.businessName || storeConfig?.storeName || formatStoreLabel(context.handle || context.domain || 'Store'))
    : 'EasySell';

  const isPublicStore = isStorePublic(storeConfig);
  const canPurchase = canViewStorePricing({
    storeConfig,
    storeConfigLoaded,
    currentUser,
    userData,
  });

  const desktopLinks = isStorefront
    ? [
        { label: 'Collections', to: '/#store-collections' },
        { label: 'About', to: '/about-us' },
        { label: 'Contact', to: '/contact' },
      ]
    : [];

  const handleLogout = async () => {
    try {
      await signOut();
      navigate('/login');
    } catch (error) {
      console.error('Failed to log out', error);
    }
  };

  const navSurface = useColorModeValue('rgba(255,255,255,0.92)', 'rgba(25,28,33,0.92)');
  const borderColor = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const menuBg = useColorModeValue('#FFFFFF', '#191C21');
  const menuHoverBg = useColorModeValue('#F1F5F9', '#222731');
  const dangerHoverBg = useColorModeValue('red.50', 'rgba(239,68,68,0.12)');
  const brandColor = useColorModeValue('var(--store-primary)', '#F3F4F6');
  const privatePillBg = useColorModeValue('#FEF3C7', 'rgba(245, 158, 11, 0.16)');
  const privatePillColor = useColorModeValue('#92400E', '#FCD34D');

  return (
    <Box
      as="nav"
      position="sticky"
      top="0"
      zIndex="sticky"
      bg={navSurface}
      borderBottomWidth="1px"
      borderColor={borderColor}
      backdropFilter="blur(12px)"
    >
      <Container maxW="container.xl" px={{ base: 4, md: 6 }}>
        <Flex h="64px" align="center" justify="space-between" gap={4}>
          <HStack spacing={3} align="center" minW={0}>
            <IconButton
              icon={<FiMenu />}
              variant="ghost"
              display={{ base: 'flex', md: 'none' }}
              onClick={onOpen}
              aria-label="Open menu"
              color={textColor}
              size="sm"
            />

            <Heading
              as={RouterLink}
              to="/"
              display="inline-flex"
              alignItems="center"
              gap={2.5}
              fontSize={{ base: 'md', md: 'lg' }}
              letterSpacing="-0.02em"
              color={brandColor}
              fontWeight="800"
              noOfLines={1}
              _hover={{ opacity: 0.85 }}
            >
              {isStorefront && storeConfig?.logoUrl ? (
                <Image
                  src={storeConfig.logoUrl}
                  alt={storeLabel}
                  boxSize="28px"
                  borderRadius="6px"
                  objectFit="cover"
                  borderWidth="1px"
                  borderColor={borderColor}
                  flexShrink={0}
                />
              ) : (
                <BrandMark boxSize="28px" />
              )}
              <Text as="span" noOfLines={1}>
                {storeLabel}
              </Text>
            </Heading>

            {isStorefront && storeConfigLoaded && storeConfig && !isPublicStore && (
              <Badge
                display={{ base: 'none', sm: 'inline-flex' }}
                alignItems="center"
                gap={1}
                bg={privatePillBg}
                color={privatePillColor}
                borderRadius="6px"
                px={2}
                py={0.5}
                fontSize="11px"
                fontWeight="600"
                textTransform="none"
              >
                <FiLock size={11} />
                Private catalog
              </Badge>
            )}
          </HStack>

          {desktopLinks.length > 0 && (
            <HStack display={{ base: 'none', md: 'flex' }} spacing={1}>
              {desktopLinks.map((link) => (
                <Button
                  key={link.label}
                  as={RouterLink}
                  to={link.to}
                  size="sm"
                  variant="ghost"
                  color={mutedColor}
                  fontWeight="600"
                  _hover={{ bg: menuHoverBg, color: textColor }}
                >
                  {link.label}
                </Button>
              ))}
              {storeConfig?.requestProductEnabled && (
                <Button
                  as={RouterLink}
                  to="/request-product"
                  size="sm"
                  variant="ghost"
                  color={mutedColor}
                  fontWeight="600"
                  _hover={{ bg: menuHoverBg, color: textColor }}
                >
                  Request product
                </Button>
              )}
            </HStack>
          )}

          <HStack align="center" spacing={1.5}>
            <IconButton
              aria-label="Toggle color theme"
              variant="ghost"
              size="sm"
              onClick={toggleColorMode}
              icon={colorMode === 'light' ? <FiMoon /> : <FiSun />}
              color={mutedColor}
              _hover={{ bg: menuHoverBg, color: textColor }}
            />

            {currentUser && !userData && (
              <Button
                as={RouterLink}
                to="/signup"
                colorScheme="orange"
                size="xs"
                px={3}
                display={{ base: 'none', md: 'inline-flex' }}
              >
                Complete setup
              </Button>
            )}

            {storeConfig?.rewardsEnabled && canPurchase && (
              <Button
                as={RouterLink}
                to="/rewards"
                variant="ghost"
                size="sm"
                leftIcon={<FiStar size="14px" />}
                color={textColor}
                fontWeight="600"
                fontSize="xs"
                _hover={{ bg: menuHoverBg }}
                px={2.5}
                className="tabular-nums"
              >
                {currentUser && buyerPoints ? `${buyerPoints?.points || 0} pts` : 'Rewards'}
              </Button>
            )}

            {currentUser && userData && canPurchase && (
              <Box position="relative">
                <IconButton
                  as={RouterLink}
                  to="/cart"
                  variant="ghost"
                  aria-label="Shopping cart"
                  icon={<FiShoppingCart size="18px" />}
                  color={textColor}
                  _hover={{ bg: menuHoverBg }}
                  size="sm"
                />
                {itemCount > 0 && (
                  <Badge
                    position="absolute"
                    top="-2px"
                    right="-2px"
                    fontSize="10px"
                    bg="accent.600"
                    color="white"
                    borderRadius="full"
                    minW="17px"
                    h="17px"
                    display="flex"
                    alignItems="center"
                    justifyContent="center"
                    pointerEvents="none"
                    className="tabular-nums"
                  >
                    {itemCount}
                  </Badge>
                )}
              </Box>
            )}

            {currentUser ? (
              <Menu>
                <MenuButton as={Button} variant="ghost" size="sm" px={1.5} ml={0.5}>
                  <Avatar
                    size="xs"
                    src={currentUser.photoURL || ''}
                    name={currentUser.displayName || currentUser.email || ''}
                    borderWidth="1px"
                    borderColor={borderColor}
                  />
                </MenuButton>
                <MenuList
                  bg={menuBg}
                  borderColor={borderColor}
                  shadow="elevated"
                  py={2}
                  borderRadius="12px"
                  minW="220px"
                >
                  <Box px={4} py={2.5} borderBottomWidth="1px" borderColor={borderColor} mb={1}>
                    <Text fontWeight="700" color={textColor} fontSize="sm" noOfLines={1}>
                      {currentUser.displayName || 'Account'}
                    </Text>
                    <Text fontSize="xs" color={mutedColor} noOfLines={1}>
                      {currentUser.email}
                    </Text>
                  </Box>

                  {userData && (
                    <>
                      <MenuItem
                        as={RouterLink}
                        to="/orders"
                        icon={<FiPackage />}
                        _hover={{ bg: menuHoverBg }}
                        fontSize="sm"
                        borderRadius="md"
                        mx={1.5}
                        w="auto"
                      >
                        Orders
                      </MenuItem>
                      <MenuItem
                        as={RouterLink}
                        to="/profile"
                        icon={<FiUser />}
                        _hover={{ bg: menuHoverBg }}
                        fontSize="sm"
                        borderRadius="md"
                        mx={1.5}
                        w="auto"
                      >
                        Profile
                      </MenuItem>
                      <MenuDivider borderColor={borderColor} />
                    </>
                  )}

                  {!userData && (
                    <MenuItem
                      as={RouterLink}
                      to="/signup"
                      icon={<FiUser />}
                      fontWeight="600"
                      color="orange.500"
                      fontSize="sm"
                      borderRadius="md"
                      mx={1.5}
                      w="auto"
                    >
                      Complete setup
                    </MenuItem>
                  )}

                  <MenuItem
                    icon={<FiLogOut />}
                    onClick={handleLogout}
                    color="red.500"
                    _hover={{ bg: dangerHoverBg }}
                    fontSize="sm"
                    borderRadius="md"
                    mx={1.5}
                    w="auto"
                  >
                    Sign out
                  </MenuItem>
                </MenuList>
              </Menu>
            ) : (
              <HStack spacing={2}>
                <Button
                  as={RouterLink}
                  to="/login"
                  variant={isStorefront ? 'solid' : 'ghost'}
                  size="sm"
                >
                  Sign in
                </Button>
                {!isStorefront && (
                  <Button
                    as={RouterLink}
                    to="/signup"
                    variant="solid"
                    size="sm"
                  >
                    Create store
                  </Button>
                )}
              </HStack>
            )}
          </HStack>
        </Flex>
      </Container>

      <Drawer isOpen={isOpen} placement="left" onClose={onClose}>
        <DrawerOverlay />
        <DrawerContent bg={menuBg} maxW="280px">
          <DrawerCloseButton />
          <DrawerHeader borderBottomWidth="1px" borderColor={borderColor}>
            <HStack spacing={2.5} align="center">
              {isStorefront && storeConfig?.logoUrl ? (
                <Image
                  src={storeConfig.logoUrl}
                  alt={storeLabel}
                  boxSize="24px"
                  borderRadius="6px"
                  objectFit="cover"
                  borderWidth="1px"
                  borderColor={borderColor}
                />
              ) : (
                <BrandMark boxSize="24px" />
              )}
              <Heading fontSize="md" color={textColor} fontWeight="800" noOfLines={1}>
                {storeLabel}
              </Heading>
            </HStack>
          </DrawerHeader>

          <DrawerBody py={4}>
            <VStack spacing={1} align="stretch">
              {desktopLinks.map((link) => (
                <Button
                  key={link.label}
                  as={RouterLink}
                  to={link.to}
                  variant="ghost"
                  justifyContent="space-between"
                  rightIcon={<FiChevronRight />}
                  onClick={onClose}
                  fontWeight="500"
                  size="md"
                >
                  {link.label}
                </Button>
              ))}

              {isStorefront && storeConfig?.requestProductEnabled && (
                <Button
                  as={RouterLink}
                  to="/request-product"
                  variant="ghost"
                  justifyContent="space-between"
                  rightIcon={<FiChevronRight />}
                  onClick={onClose}
                  fontWeight="500"
                  size="md"
                >
                  Request product
                </Button>
              )}

              {currentUser && userData && canPurchase && (
                <>
                  <Divider my={2} borderColor={borderColor} />
                  <Button
                    as={RouterLink}
                    to="/orders"
                    variant="ghost"
                    justifyContent="space-between"
                    rightIcon={<FiChevronRight />}
                    onClick={onClose}
                    fontWeight="500"
                    size="md"
                  >
                    Orders
                  </Button>
                  <Button
                    as={RouterLink}
                    to="/profile"
                    variant="ghost"
                    justifyContent="space-between"
                    rightIcon={<FiChevronRight />}
                    onClick={onClose}
                    fontWeight="500"
                    size="md"
                  >
                    Profile
                  </Button>
                  <Button
                    as={RouterLink}
                    to="/cart"
                    variant="ghost"
                    justifyContent="space-between"
                    rightIcon={
                      <HStack>
                        {itemCount > 0 && (
                          <Badge bg="accent.600" color="white" borderRadius="full" fontSize="xs">
                            {itemCount}
                          </Badge>
                        )}
                        <FiChevronRight />
                      </HStack>
                    }
                    onClick={onClose}
                    fontWeight="500"
                    size="md"
                  >
                    Cart
                  </Button>
                </>
              )}

              {currentUser && !userData && (
                <Button
                  as={RouterLink}
                  to="/signup"
                  colorScheme="orange"
                  onClick={onClose}
                  size="md"
                  mt={2}
                >
                  Complete setup
                </Button>
              )}

              {!currentUser && (
                <>
                  <Divider my={2} borderColor={borderColor} />
                  <Button
                    as={RouterLink}
                    to="/login"
                    variant="solid"
                    onClick={onClose}
                    size="md"
                  >
                    Sign in
                  </Button>
                  {!isStorefront && (
                    <Button
                      as={RouterLink}
                      to="/signup"
                      variant="outline"
                      onClick={onClose}
                      size="md"
                    >
                      Create store
                    </Button>
                  )}
                </>
              )}

              {currentUser && (
                <>
                  <Divider my={2} borderColor={borderColor} />
                  <Button
                    variant="ghost"
                    color="red.500"
                    onClick={() => {
                      handleLogout();
                      onClose();
                    }}
                    leftIcon={<FiLogOut />}
                    justifyContent="flex-start"
                    fontWeight="500"
                    size="md"
                  >
                    Sign out
                  </Button>
                </>
              )}
            </VStack>
          </DrawerBody>
        </DrawerContent>
      </Drawer>
    </Box>
  );
};

export default Navbar;
