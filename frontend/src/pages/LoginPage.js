import React, { useState, useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import { uploadImageToCloudinary } from '../utils/cloudinaryUpload';
import { isStorePublic } from '../utils/storeAccess';
import {
  validateBuyerProfileField,
  validateBuyerProfileForm,
} from '../utils/buyerProfileValidation';
import {
  Heading,
  VStack,
  FormControl,
  FormLabel,
  Input,
  Button,
  Text,
  Icon,
  useToast,
  Box,
  Divider,
  HStack,
  useColorModeValue,
  Flex,
  IconButton,
  InputGroup,
  InputLeftElement,
  InputRightElement,
  FormErrorMessage,
  Textarea,
  Image,
} from '@chakra-ui/react';
import { useNavigate, useLocation } from 'react-router-dom';
import { FcGoogle } from 'react-icons/fc';
import { FiUser, FiSmartphone, FiFileText, FiAlertCircle, FiCheckCircle, FiBriefcase, FiCamera, FiX, FiEye, FiEyeOff } from 'react-icons/fi';
import SeoHead from '../components/SeoHead';
import StoreLogoBadge from '../components/StoreLogoBadge';

const PageWrapper = ({ children }) => {
  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const cardBorder = useColorModeValue('#DCE2EA', '#2A303C');

  return (
    <Flex minH="calc(100vh - 136px)" align="center" justify="center" bg={pageBg} px={4} py={10}>
      <SeoHead
        title="Account"
        siteName="EasySell"
        description="Sign in or create an account to browse buyer pricing and place orders."
        noindex
      />
      <Box
        bg={cardBg}
        borderWidth="1px"
        borderColor={cardBorder}
        borderRadius="12px"
        boxShadow="card"
        p={{ base: 6, md: 8 }}
        w="full"
        maxW="440px"
      >
        {children}
      </Box>
    </Flex>
  );
};

const LoginPage = () => {
  const {
    googleLogin,
    emailLogin,
    emailSignup,
    resetPassword,
    getUserProfile,
    saveUserProfile,
    currentUser,
    userData,
    signOut,
    storeConfig,
    storeConfigLoaded,
    effectiveStoreHandle,
  } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();

  const [viewState, setViewState] = useState('login');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isSignup, setIsSignup] = useState(location.pathname === '/signup');
  const [showPassword, setShowPassword] = useState(false);
  const [authEmail, setAuthEmail] = useState('');
  const [authPassword, setAuthPassword] = useState('');
  const [authUser, setAuthUser] = useState(null);
  const [formData, setFormData] = useState({ name: '', phone: '', gstPan: '', businessName: '', address: '' });
  const [touched, setTouched] = useState({});
  const [errors, setErrors] = useState({});
  const [cardPhotoFile, setCardPhotoFile] = useState(null);
  const [cardPhotoPreview, setCardPhotoPreview] = useState(null);
  const [uploadingPhoto, setUploadingPhoto] = useState(false);

  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const accentColor = useColorModeValue('accent.600', 'accent.400');
  const successColor = 'green.500';
  const errorColor = 'red.500';
  const inputBorder = useColorModeValue('#DCE2EA', '#2A303C');
  const isPublicStore = isStorePublic(storeConfig);
  const pendingIconBg = useColorModeValue(isPublicStore ? '#ECFDF5' : '#FFFBEB', 'whiteAlpha.100');
  const rejectedIconBg = useColorModeValue('#FEF2F2', 'whiteAlpha.100');
  const dividerColor = useColorModeValue('#DCE2EA', '#2A303C');
  const uploadHoverBg = useColorModeValue('#F8FAFC', 'whiteAlpha.50');
  const brandTitle = storeConfig?.businessName || storeConfig?.storeName || effectiveStoreHandle || 'EasySell';
  const storeLogo = storeConfig?.logoUrl || storeConfig?.profileImageUrl || null;
  const isStorefront = !!effectiveStoreHandle;

  useEffect(() => {
    if (currentUser) {
      if (isPublicStore && location.pathname !== '/signup' && !isSignup) {
        const from = location.state?.from?.pathname || '/';
        navigate(from, { replace: true });
        return;
      }

      if (userData) {
        if (userData.status === 'approved') {
          const from = location.state?.from?.pathname || '/';
          navigate(from, { replace: true });
        } else if (userData.status === 'pending') {
          setViewState('pending');
        } else if (userData.status === 'rejected') {
          setViewState('rejected');
        } else if (userData.status === undefined) {
          if (viewState !== 'details') {
            setAuthUser(currentUser);
            setFormData((prev) => ({
              ...prev,
              name: userData.displayName || currentUser.displayName || '',
              phone: userData.phoneNumber || '',
              gstPan: userData.gstPan || '',
              email: userData.email || currentUser.email || '',
            }));
            setViewState('details');
          }
        }
      } else if (viewState !== 'details') {
        setAuthUser(currentUser);
        setFormData((prev) => ({
          ...prev,
          name: currentUser.displayName || '',
          email: currentUser.email || '',
        }));
        setViewState('details');
      }
    }
  }, [currentUser, userData, navigate, location, viewState, isPublicStore, isSignup]);

  useEffect(() => {
    setIsSignup(location.pathname === '/signup');
  }, [location.pathname]);

  const validateField = (name, value) => (
    validateBuyerProfileField(name, value, { isPublicStore })
  );

  const handleCardPhotoSelect = (e) => {
    const file = e.target.files[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      toast({ title: 'File too large', description: 'Image must be under 5MB.', status: 'error', duration: 3000 });
      return;
    }
    setCardPhotoFile(file);
    setCardPhotoPreview(URL.createObjectURL(file));
  };

  const removeCardPhoto = () => {
    setCardPhotoFile(null);
    if (cardPhotoPreview) URL.revokeObjectURL(cardPhotoPreview);
    setCardPhotoPreview(null);
  };

  const uploadCardPhotoToCloudinary = async (file, user) => {
    return uploadImageToCloudinary(file, { currentUser: user, folder: 'vyparsetu/profiles' });
  };

  const handleChange = (e) => {
    const { name, value } = e.target;
    let finalValue = value;
    if (name === 'phone') finalValue = value.replace(/\D/g, '').slice(0, 10);
    if (name === 'gstPan') finalValue = value.toUpperCase();
    setFormData((prev) => ({ ...prev, [name]: finalValue }));
    if (touched[name]) {
      setErrors((prev) => ({ ...prev, [name]: validateField(name, finalValue) }));
    }
  };

  const handleBlur = (e) => {
    const { name, value } = e.target;
    setTouched((prev) => ({ ...prev, [name]: true }));
    setErrors((prev) => ({ ...prev, [name]: validateField(name, value) }));
  };

  const isValid = () => {
    const { valid, errors: newErrors } = validateBuyerProfileForm(formData, { isPublicStore });
    setErrors(newErrors);
    setTouched({ name: true, phone: true, gstPan: true, businessName: true, address: true });

    let photoValid = true;
    if (!isPublicStore && !cardPhotoFile && !cardPhotoPreview) {
      toast({ title: 'Photo required', description: 'Upload a visiting card or shop board photo.', status: 'warning', duration: 3000 });
      photoValid = false;
    }
    return valid && photoValid;
  };

  const handleGoogleClick = async () => {
    setIsSubmitting(true);
    try {
      const user = await googleLogin();
      const profile = await getUserProfile(user.uid);
      if (profile) {
        toast({ title: 'Signed in', status: 'success', duration: 2500, isClosable: true });
      } else {
        setFormData((prev) => ({ ...prev, name: user.displayName || '', email: user.email }));
        setAuthUser(user);
        setViewState('details');
      }
    } catch (error) {
      toast({ title: 'Sign in failed', description: error.message, status: 'error', duration: 4000, isClosable: true });
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleEmailAuth = async (e) => {
    e.preventDefault();
    if (!authEmail || !authPassword) {
      toast({ title: 'Enter email and password', status: 'warning', duration: 3000 });
      return;
    }
    setIsSubmitting(true);
    try {
      const user = isSignup
        ? await emailSignup(authEmail, authPassword)
        : await emailLogin(authEmail, authPassword);
      const profile = await getUserProfile(user.uid);
      if (profile && !isSignup) {
        toast({ title: 'Signed in', status: 'success', duration: 2500, isClosable: true });
      } else {
        setFormData((prev) => ({ ...prev, name: user.displayName || '', email: user.email }));
        setAuthUser(user);
        setViewState('details');
      }
    } catch (error) {
      toast({ title: 'Authentication failed', description: error.message, status: 'error', duration: 4000 });
    }
    setIsSubmitting(false);
  };

  const handleForgotPassword = async () => {
    if (!authEmail) {
      toast({ title: 'Enter your email address first', status: 'warning', duration: 3000 });
      return;
    }
    try {
      await resetPassword(authEmail);
      toast({ title: 'Password reset link sent', description: 'Check your inbox.', status: 'success', duration: 4000 });
    } catch (error) {
      toast({ title: 'Unable to send reset link', description: error.message, status: 'error', duration: 3000 });
    }
  };

  const handleDetailsSubmit = async (e) => {
    e.preventDefault();
    if (!isValid()) {
      toast({ title: 'Check highlighted fields', status: 'warning', duration: 3000, isClosable: true });
      return;
    }
    setIsSubmitting(true);
    try {
      const targetUser = authUser || currentUser;
      if (!targetUser) throw new Error('Session expired. Sign in again.');

      let cardPhotoUrl = '';
      if (cardPhotoFile) {
        setUploadingPhoto(true);
        try {
          cardPhotoUrl = await uploadCardPhotoToCloudinary(cardPhotoFile, targetUser);
        } catch (err) {
          toast({ title: 'Photo upload failed', description: 'Try uploading the card photo again.', status: 'error', duration: 4000 });
          setIsSubmitting(false);
          setUploadingPhoto(false);
          return;
        }
        setUploadingPhoto(false);
      }

      await saveUserProfile(targetUser.uid, {
        ...formData,
        cardPhotoUrl,
        photoURL: targetUser.photoURL,
        email: targetUser.email,
      });
      setViewState('pending');
      toast({
        title: isPublicStore ? 'Profile saved' : 'Access request sent',
        description: isPublicStore ? 'You can now place and track orders.' : 'The seller will review your details.',
        status: 'success',
        duration: 4500,
        isClosable: true,
      });
    } catch (error) {
      toast({ title: 'Unable to save details', description: error.message, status: 'error', duration: 5000, isClosable: true });
    } finally {
      setIsSubmitting(false);
    }
  };

  const renderInput = (label, name, placeholder, icon, type = 'text', maxLength, isReq = true) => {
    const isError = !!errors[name];
    const isSuccess = touched[name] && !isError && formData[name].length > 0;

    return (
      <FormControl isRequired={isReq} isInvalid={isError && touched[name]}>
        <FormLabel fontSize="xs" fontWeight="600" color={mutedColor} mb={1}>{label}</FormLabel>
        <InputGroup>
          <InputLeftElement
            pointerEvents="none"
            h="42px"
            children={<Icon as={icon} color={isError ? errorColor : (isSuccess ? successColor : 'gray.400')} />}
          />
          <Input
            name={name}
            type={type}
            value={formData[name]}
            onChange={handleChange}
            onBlur={handleBlur}
            placeholder={placeholder}
            maxLength={maxLength}
            borderColor={isError ? errorColor : inputBorder}
            h="42px"
            color={textColor}
          />
          {touched[name] && (
            <InputRightElement h="42px">
              {isError ? <Icon as={FiAlertCircle} color={errorColor} /> : <Icon as={FiCheckCircle} color={successColor} />}
            </InputRightElement>
          )}
        </InputGroup>
        <FormErrorMessage fontSize="xs" mt={1}>{errors[name]}</FormErrorMessage>
      </FormControl>
    );
  };

  if (viewState === 'pending') {
    return (
      <PageWrapper>
        <VStack spacing={5} textAlign="center" py={2}>
          <Flex w={14} h={14} bg={pendingIconBg} borderRadius="12px" align="center" justify="center">
            <Icon as={FiCheckCircle} boxSize={7} color={isPublicStore ? 'green.500' : 'orange.500'} />
          </Flex>
          <Heading size="md" color={textColor}>
            {isPublicStore ? 'Account ready' : 'Verification pending'}
          </Heading>
          <Text color={mutedColor} fontSize="sm" lineHeight="1.6">
            {isPublicStore
              ? 'Your profile is saved. You can browse products, place orders, and track deliveries.'
              : 'Your business details are with the seller. Pricing and ordering unlock once approved.'}
          </Text>
          <VStack spacing={2.5} w="full" pt={1}>
            <Button variant="solid" w="full" h="42px" onClick={() => navigate('/')}>
              {isPublicStore ? 'Browse store' : 'Browse catalog'}
            </Button>
            <Button variant="ghost" color={mutedColor} w="full" h="42px" onClick={() => { signOut(); setViewState('login'); }}>
              Sign out
            </Button>
          </VStack>
        </VStack>
      </PageWrapper>
    );
  }

  if (viewState === 'rejected') {
    return (
      <PageWrapper>
        <VStack spacing={5} textAlign="center" py={2}>
          <Flex w={14} h={14} bg={rejectedIconBg} borderRadius="12px" align="center" justify="center">
            <Icon as={FiAlertCircle} boxSize={7} color="red.500" />
          </Flex>
          <Heading size="md" color={textColor}>Access declined</Heading>
          <Text color={mutedColor} fontSize="sm">
            Your buyer access request was declined by this store. Contact the seller if you think this is a mistake.
          </Text>
          <Button variant="outline" w="full" h="42px" onClick={() => { signOut(); setViewState('login'); }}>
            Sign out
          </Button>
        </VStack>
      </PageWrapper>
    );
  }

  if (viewState === 'details') {
    return (
      <PageWrapper>
        <VStack spacing={1} mb={6} align="start" w="full">
          <Heading size="md" color={textColor}>Complete buyer profile</Heading>
          <Text fontSize="sm" color={mutedColor}>
            {isPublicStore ? 'Add your contact details for faster checkout.' : 'Submit your business details to request pricing access.'}
          </Text>
        </VStack>

        <form onSubmit={handleDetailsSubmit} style={{ width: '100%' }} noValidate>
          <VStack spacing={4}>
            {renderInput('Full name', 'name', 'Full name', FiUser)}

            <FormControl isReadOnly>
              <FormLabel fontSize="xs" fontWeight="600" color={mutedColor} mb={1}>Email</FormLabel>
              <InputGroup>
                <InputLeftElement pointerEvents="none" h="42px" children={<Icon as={FiFileText} color="gray.400" />} />
                <Input value={authUser?.email || currentUser?.email || ''} isDisabled h="42px" borderColor={inputBorder} />
              </InputGroup>
            </FormControl>

            {renderInput('Phone number', 'phone', '10-digit mobile number', FiSmartphone, 'tel', 10)}
            {renderInput(
              isPublicStore ? 'GSTIN / PAN (optional)' : 'GSTIN or PAN',
              'gstPan',
              'GSTIN or PAN',
              FiFileText,
              'text',
              15,
              !isPublicStore
            )}

            {!isPublicStore && (
              <>
                {renderInput('Business name', 'businessName', 'Registered business or shop name', FiBriefcase)}

                <FormControl isRequired={!isPublicStore} isInvalid={!!errors.address && touched.address}>
                  <FormLabel fontSize="xs" fontWeight="600" color={mutedColor} mb={1}>Address</FormLabel>
                  <Textarea
                    name="address"
                    value={formData.address}
                    onChange={handleChange}
                    onBlur={handleBlur}
                    placeholder="Shop or office address"
                    borderColor={errors.address && touched.address ? errorColor : inputBorder}
                    borderRadius="8px"
                    minH="80px"
                    color={textColor}
                    resize="vertical"
                  />
                  <FormErrorMessage fontSize="xs" mt={1}>{errors.address}</FormErrorMessage>
                </FormControl>

                <FormControl isRequired={!isPublicStore}>
                  <FormLabel fontSize="xs" fontWeight="600" color={mutedColor} mb={1}>Visiting card or shop board photo</FormLabel>
                  {cardPhotoPreview ? (
                    <Box position="relative" borderRadius="10px" overflow="hidden" borderWidth="1px" borderColor={inputBorder}>
                      <Image src={cardPhotoPreview} alt="Card preview" w="full" maxH="160px" objectFit="cover" />
                      <Button
                        position="absolute"
                        top={2}
                        right={2}
                        size="xs"
                        colorScheme="red"
                        onClick={removeCardPhoto}
                        leftIcon={<Icon as={FiX} />}
                      >
                        Remove
                      </Button>
                    </Box>
                  ) : (
                    <Box
                      as="label"
                      display="flex"
                      flexDirection="column"
                      alignItems="center"
                      justifyContent="center"
                      borderWidth="1.5px"
                      borderStyle="dashed"
                      borderColor={inputBorder}
                      borderRadius="10px"
                      py={5}
                      cursor="pointer"
                      _hover={{ borderColor: 'accent.600', bg: uploadHoverBg }}
                      transition="all 0.16s"
                    >
                      <Icon as={FiCamera} boxSize={5} color={mutedColor} mb={1.5} />
                      <Text fontSize="sm" fontWeight="500" color={textColor}>Upload card photo</Text>
                      <Text fontSize="xs" color={mutedColor}>JPG or PNG, up to 5 MB</Text>
                      <input
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        style={{ display: 'none' }}
                        onChange={handleCardPhotoSelect}
                      />
                    </Box>
                  )}
                </FormControl>
              </>
            )}

            <Button
              type="submit"
              variant="solid"
              w="full"
              h="44px"
              mt={1}
              isLoading={isSubmitting}
              loadingText={uploadingPhoto ? 'Uploading photo...' : (isPublicStore ? 'Saving...' : 'Submitting request...')}
            >
              {isPublicStore ? 'Save profile' : 'Request access'}
            </Button>
          </VStack>
        </form>
      </PageWrapper>
    );
  }

  return (
    <PageWrapper>
      <VStack spacing={5}>
        <VStack spacing={3} align="start" w="full">
          <HStack spacing={2.5}>
            <StoreLogoBadge
              isStorefront={isStorefront}
              storeLogo={storeLogo}
              storeLabel={brandTitle}
              storeConfigLoaded={storeConfigLoaded}
              boxSize="28px"
              borderColor={inputBorder}
            />
            <Text fontSize="sm" fontWeight="700" color={textColor}>
              {brandTitle}
            </Text>
          </HStack>

          <Box textAlign="left" w="full">
            <Heading size="lg" color={textColor} fontWeight="800">
              {isSignup ? 'Create account' : 'Welcome back'}
            </Heading>
            <Text fontSize="sm" color={mutedColor} mt={1}>
              {isPublicStore
                ? 'Access your orders, saved addresses, and rewards.'
                : 'Private catalog: sign in with an approved buyer account to view pricing.'}
            </Text>
          </Box>
        </VStack>

        <form onSubmit={handleEmailAuth} style={{ width: '100%' }}>
          <VStack spacing={3.5}>
            <FormControl>
              <FormLabel fontSize="xs" fontWeight="600" color={mutedColor} mb={1}>Email</FormLabel>
              <Input
                type="email"
                placeholder="you@company.com"
                value={authEmail}
                onChange={(e) => setAuthEmail(e.target.value)}
                borderColor={inputBorder}
                h="42px"
              />
            </FormControl>
            <FormControl>
              <Flex justify="space-between" align="center" mb={1}>
                <FormLabel fontSize="xs" fontWeight="600" color={mutedColor} mb={0}>Password</FormLabel>
                {!isSignup && (
                  <Button variant="link" color={accentColor} size="xs" onClick={handleForgotPassword}>
                    Forgot password?
                  </Button>
                )}
              </Flex>
              <InputGroup>
                <Input
                  type={showPassword ? 'text' : 'password'}
                  placeholder="Enter password"
                  value={authPassword}
                  onChange={(e) => setAuthPassword(e.target.value)}
                  borderColor={inputBorder}
                  h="42px"
                  pr="40px"
                />
                <InputRightElement h="42px">
                  <IconButton
                    variant="ghost"
                    size="xs"
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    icon={<Icon as={showPassword ? FiEyeOff : FiEye} boxSize={4} color={mutedColor} />}
                    onClick={() => setShowPassword((prev) => !prev)}
                  />
                </InputRightElement>
              </InputGroup>
            </FormControl>
            <Button type="submit" variant="solid" w="full" h="44px" mt={1} isLoading={isSubmitting}>
              {isSignup ? 'Create account' : 'Sign in'}
            </Button>
          </VStack>
        </form>

        <HStack w="full">
          <Divider borderColor={dividerColor} />
          <Text fontSize="xs" color={mutedColor} whiteSpace="nowrap">or</Text>
          <Divider borderColor={dividerColor} />
        </HStack>

        <Button
          w="full"
          h="44px"
          variant="outline"
          leftIcon={<Icon as={FcGoogle} boxSize={5} />}
          onClick={handleGoogleClick}
          isLoading={isSubmitting}
          fontWeight="600"
        >
          Continue with Google
        </Button>

        <Button variant="ghost" size="sm" onClick={() => setIsSignup(!isSignup)}>
          {isSignup ? 'Already have an account? Sign in' : 'New buyer? Create an account'}
        </Button>
      </VStack>
    </PageWrapper>
  );
};

export default LoginPage;
