import React, { useState } from 'react';
import {
  Container, Heading, VStack, FormControl, FormLabel, Input, Button,
  Box, Text, useToast, Textarea, Image, useColorModeValue, Flex, Icon, Center
} from '@chakra-ui/react';
import { useAuth } from '../context/AuthContext';
import { useNavigate } from 'react-router-dom';
import { collection, addDoc, Timestamp } from 'firebase/firestore';
import { db } from '../firebase';
import axios from 'axios';
import { API_BASE_URL } from '../config';
import { uploadImageToCloudinary } from '../utils/cloudinaryUpload';
import { FiPackage, FiUpload, FiX, FiArrowLeft } from 'react-icons/fi';
import SeoHead from '../components/SeoHead';

const RequestProductPage = () => {
  const { currentUser, effectiveStoreHandle } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();

  const [productName, setProductName] = useState('');
  const [description, setDescription] = useState('');
  const [quantity, setQuantity] = useState('');
  const [imageFile, setImageFile] = useState(null);
  const [imagePreview, setImagePreview] = useState(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Theme
  const pageBg = useColorModeValue('#F6F8FA', '#12151B');
  const cardBg = useColorModeValue('#FFFFFF', '#191C21');
  const cardBorder = useColorModeValue('#DCE2EA', '#2A303C');
  const textColor = useColorModeValue('#111827', '#F3F4F6');
  const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
  const inputBg = useColorModeValue('#FFFFFF', '#191C21');
  const inputBorder = useColorModeValue('#DCE2EA', '#2A303C');
  const iconBg = useColorModeValue('#EFF6FF', 'rgba(59, 130, 246, 0.14)');
  const accentColor = useColorModeValue('accent.600', 'accent.400');

  const handleImageSelect = (e) => {
    const file = e.target.files[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      toast({ title: "File too large", description: "Image must be under 5MB.", status: "error", duration: 3000 });
      return;
    }
    setImageFile(file);
    setImagePreview(URL.createObjectURL(file));
  };

  const removeImage = () => {
    setImageFile(null);
    if (imagePreview) URL.revokeObjectURL(imagePreview);
    setImagePreview(null);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!productName.trim()) {
      toast({ title: "Product name required", status: "warning", duration: 3000 });
      return;
    }

    setIsSubmitting(true);
    try {
      let imageUrl = '';
      if (imageFile) {
        imageUrl = await uploadImageToCloudinary(imageFile, { currentUser, folder: 'vyparsetu/products' });
      }

      const storeHandle = effectiveStoreHandle;
      if (!storeHandle) {
        throw new Error('Store context missing.');
      }

      await addDoc(collection(db, 'product_requests'), {
        storeHandle,
        buyerUid: currentUser?.uid || '',
        buyerName: currentUser?.displayName || currentUser?.email || 'Anonymous',
        buyerEmail: currentUser?.email || '',
        productName: productName.trim(),
        productImage: imageUrl,
        description: description.trim(),
        quantity: quantity.trim() || '1',
        status: 'pending',
        createdAt: Timestamp.now()
      });

      if (currentUser) {
        currentUser.getIdToken().then((token) =>
          axios.post(`${API_BASE_URL}/api/notify-product-request`, {
            productName: productName.trim(),
            buyerName: currentUser?.displayName || currentUser?.email || 'A buyer',
            storeHandle
          }, { headers: { Authorization: `Bearer ${token}` } })
        ).catch(() => {});
      }

      toast({ title: "Request Submitted!", description: "The store owner will review your request.", status: "success", duration: 4000 });
      navigate(-1);
    } catch (error) {
      toast({ title: "Submission Failed", description: error.message, status: "error", duration: 4000 });
    }
    setIsSubmitting(false);
  };

  return (
    <Box bg={pageBg} minH="100vh" py={{ base: 6, md: 12 }}>
      <SeoHead title="Request a Product" siteName="EasySell" noindex />
      <Container maxW="container.sm" px={{ base: 4, md: 6 }}>
        {/* Back */}
        <Button variant="ghost" leftIcon={<FiArrowLeft />} mb={5} onClick={() => navigate(-1)} color={mutedColor} _hover={{ color: textColor }}>
          Back to Store
        </Button>

        <Box bg={cardBg} borderWidth="1px" borderColor={cardBorder} borderRadius="12px" p={{ base: 6, md: 9 }} boxShadow="card">
          {/* Header */}
          <VStack spacing={3} mb={7} textAlign="center">
            <Flex w={12} h={12} bg={iconBg} borderRadius="10px" align="center" justify="center">
              <Icon as={FiPackage} w={6} h={6} color={accentColor} />
            </Flex>
            <Heading size="lg" color={textColor}>Request a Product</Heading>
            <Text color={mutedColor} fontSize="sm">Need an item that isn't listed yet? Send details to the store team.</Text>
          </VStack>

          <form onSubmit={handleSubmit}>
            <VStack spacing={4}>
              <FormControl isRequired>
                <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Product Name</FormLabel>
                <Input value={productName} onChange={(e) => setProductName(e.target.value)} bg={inputBg} borderColor={inputBorder} borderRadius="8px" h="42px" placeholder="e.g. Samsung Galaxy S24" />
              </FormControl>

              <FormControl>
                <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Description / Specifications</FormLabel>
                <Textarea value={description} onChange={(e) => setDescription(e.target.value)} bg={inputBg} borderColor={inputBorder} borderRadius="8px" placeholder="Color, size, model, or any other details..." rows={3} />
              </FormControl>

              <FormControl>
                <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Quantity</FormLabel>
                <Input value={quantity} onChange={(e) => setQuantity(e.target.value.replace(/\D/g, ''))} bg={inputBg} borderColor={inputBorder} borderRadius="8px" h="42px" placeholder="1" type="text" />
              </FormControl>

              {/* Image Upload */}
              <FormControl>
                <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Reference Image (Optional)</FormLabel>
                {imagePreview ? (
                  <Box position="relative" borderRadius="10px" overflow="hidden" borderWidth="1px" borderColor={inputBorder}>
                    <Image src={imagePreview} alt="Preview" maxH="200px" w="full" objectFit="cover" />
                    <Button position="absolute" top={2} right={2} size="xs" colorScheme="red" borderRadius="full" aria-label="Remove image" onClick={removeImage}>
                      <FiX />
                    </Button>
                  </Box>
                ) : (
                  <Center borderWidth="1.5px" borderStyle="dashed" borderColor={inputBorder} borderRadius="10px" py={7} cursor="pointer" _hover={{ borderColor: accentColor }} transition="all 0.16s" onClick={() => document.getElementById('req-img-upload').click()}>
                    <VStack spacing={1.5}>
                      <Icon as={FiUpload} w={5} h={5} color={mutedColor} />
                      <Text fontSize="sm" color={mutedColor}>Click to upload reference photo</Text>
                    </VStack>
                  </Center>
                )}
                <Input id="req-img-upload" type="file" accept="image/*" onChange={handleImageSelect} display="none" />
              </FormControl>

              <Button type="submit" variant="solid" w="full" h="44px" borderRadius="8px" fontWeight="700" isLoading={isSubmitting} loadingText="Submitting...">
                Submit Request
              </Button>
            </VStack>
          </form>
        </Box>
      </Container>
    </Box>
  );
};

export default RequestProductPage;
