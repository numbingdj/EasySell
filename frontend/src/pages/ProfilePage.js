import React, { useState } from 'react';
import {
    Box, Container, VStack, HStack, Heading, Text, Avatar, Badge,
    SimpleGrid, Button, Icon, useColorModeValue, Divider, Flex,
    FormControl, FormLabel, Input, FormErrorMessage, useToast
} from '@chakra-ui/react';
import { motion } from 'framer-motion';
import { useAuth } from '../context/AuthContext';
import { isStorePublic } from '../utils/storeAccess';
import { FiUser, FiMail, FiPhone, FiFileText, FiLogOut, FiCheckCircle, FiClock, FiAlertCircle, FiEdit2, FiSave, FiX } from 'react-icons/fi';
import { useNavigate } from 'react-router-dom';
import SeoHead from '../components/SeoHead';

const MotionBox = motion(Box);

const InfoItem = ({ icon, label, value }) => {
    const bg = useColorModeValue('#F8FAFC', '#222731');
    const iconBg = useColorModeValue('#EFF6FF', 'rgba(59, 130, 246, 0.14)');
    const iconColor = useColorModeValue('accent.600', 'accent.400');
    const textColor = useColorModeValue('#111827', '#F3F4F6');
    const labelColor = useColorModeValue('#6B7280', '#9CA3AF');

    return (
        <HStack align="center" spacing={3} p={3.5} rounded="10px" bg={bg}>
            <Flex align="center" justify="center" boxSize={9} rounded="8px" bg={iconBg} color={iconColor} flexShrink={0}>
                <Icon as={icon} boxSize={4} />
            </Flex>
            <VStack align="start" spacing={0}>
                <Text fontSize="xs" fontWeight="600" color={labelColor} textTransform="uppercase" letterSpacing="0.06em">{label}</Text>
                <Text fontSize="sm" fontWeight="500" color={textColor}>{value || 'Not provided'}</Text>
            </VStack>
        </HStack>
    );
};

const ProfilePage = () => {
    const { currentUser, userData, signOut, updateUserProfile, storeConfig } = useAuth();
    const navigate = useNavigate();
    const toast = useToast();
    const isPublicStore = isStorePublic(storeConfig);

    const [isEditing, setIsEditing] = useState(false);
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [formData, setFormData] = useState({
        name: userData?.displayName || currentUser?.displayName || '',
        phone: userData?.phoneNumber || '',
        gstPan: userData?.gstPan || ''
    });
    const [errors, setErrors] = useState({});

    // Theme
    const pageBg = useColorModeValue('#F6F8FA', '#12151B');
    const cardBg = useColorModeValue('#FFFFFF', '#191C21');
    const cardBorder = useColorModeValue('#DCE2EA', '#2A303C');
    const textColor = useColorModeValue('#111827', '#F3F4F6');
    const mutedColor = useColorModeValue('#4B5563', '#9CA3AF');
    const accentColor = useColorModeValue('accent.600', 'accent.400');
    const inputBorder = useColorModeValue('#DCE2EA', '#2A303C');
    const logoutHoverBg = useColorModeValue('#FEF2F2', 'rgba(239, 68, 68, 0.14)');

    const validate = () => {
        let tempErrors = {};
        if (!formData.name.trim()) tempErrors.name = "Full Name is required";
        const phoneRegex = /^[0-9]{10}$/;
        if (!formData.phone.match(phoneRegex)) tempErrors.phone = "Phone must be exactly 10 digits";
        const gstPanBox = formData.gstPan.toUpperCase();
        const gstRegex = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$/;
        const panRegex = /^[A-Z]{5}[0-9]{4}[A-Z]{1}$/;
        if (!gstPanBox) {
            if (!isPublicStore) tempErrors.gstPan = "GSTIN or PAN is required";
        } else if (!gstRegex.test(gstPanBox) && !panRegex.test(gstPanBox)) {
            tempErrors.gstPan = "Invalid GSTIN (15 chars) or PAN (10 chars)";
        }
        setErrors(tempErrors);
        return Object.keys(tempErrors).length === 0;
    };

    const handleEditToggle = () => {
        if (isEditing) {
            setFormData({
                name: userData?.displayName || currentUser?.displayName || '',
                phone: userData?.phoneNumber || '',
                gstPan: userData?.gstPan || ''
            });
            setErrors({});
            setIsEditing(false);
        } else {
            setFormData({
                name: userData?.displayName || currentUser?.displayName || '',
                phone: userData?.phoneNumber || '',
                gstPan: userData?.gstPan || ''
            });
            setIsEditing(true);
        }
    };

    const handleSave = async () => {
        if (!validate()) return;
        setIsSubmitting(true);
        try {
            await updateUserProfile(currentUser.uid, {
                displayName: formData.name,
                phoneNumber: formData.phone,
                gstPan: formData.gstPan.toUpperCase()
            });
            toast({ title: "Profile Updated", status: "success", duration: 3000, isClosable: true });
            setIsEditing(false);
        } catch (error) {
            toast({ title: "Update Failed", description: error.message, status: "error", duration: 5000, isClosable: true });
        } finally {
            setIsSubmitting(false);
        }
    };

    const handleLogout = async () => { await signOut(); navigate('/login'); };

    if (!currentUser) return null;

    const getStatusBadge = (status) => {
        if (isPublicStore) return <Badge colorScheme="blue" borderRadius="6px" px={2.5} py={0.5} fontSize="xs"><HStack spacing={1}><Icon as={FiUser} boxSize={3} /><Text>Shopper</Text></HStack></Badge>;
        switch (status) {
            case 'approved': return <Badge colorScheme="green" borderRadius="6px" px={2.5} py={0.5} fontSize="xs"><HStack spacing={1}><Icon as={FiCheckCircle} boxSize={3} /><Text>Verified</Text></HStack></Badge>;
            case 'pending': return <Badge colorScheme="orange" borderRadius="6px" px={2.5} py={0.5} fontSize="xs"><HStack spacing={1}><Icon as={FiClock} boxSize={3} /><Text>Pending</Text></HStack></Badge>;
            case 'rejected': return <Badge colorScheme="red" borderRadius="6px" px={2.5} py={0.5} fontSize="xs"><HStack spacing={1}><Icon as={FiAlertCircle} boxSize={3} /><Text>Rejected</Text></HStack></Badge>;
            default: return <Badge colorScheme="gray" borderRadius="6px" px={2.5} py={0.5} fontSize="xs">Guest</Badge>;
        }
    };

    return (
        <Box minH="90vh" bg={pageBg} py={{ base: 6, md: 10 }}>
            <SeoHead title="Your Profile" siteName="EasySell" noindex />
            <Container maxW="container.lg" px={{ base: 4, md: 6 }}>
                <MotionBox initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.3 }}>
                    <Flex direction={{ base: 'column', md: 'row' }} gap={6}>

                        {/* Left: Identity Card */}
                        <Box flex="1" maxW={{ md: "320px" }}>
                            <VStack
                                bg={cardBg}
                                p={6}
                                borderRadius="12px"
                                borderWidth="1px"
                                borderColor={cardBorder}
                                borderTopWidth="3px"
                                borderTopColor={accentColor}
                                boxShadow="card"
                                spacing={5}
                                textAlign="center"
                            >
                                <Box position="relative" mt={2}>
                                    <Avatar
                                        size="xl"
                                        src={currentUser.photoURL}
                                        name={currentUser.displayName || currentUser.email}
                                        borderWidth="2px"
                                        borderColor={cardBorder}
                                    />
                                    {userData?.status === 'approved' && (
                                        <Box position="absolute" bottom={1} right={1} bg="green.400" boxSize={4} rounded="full" borderWidth="2px" borderColor={cardBg} />
                                    )}
                                </Box>

                                <VStack spacing={0.5}>
                                    <Heading size="md" color={textColor} fontWeight="800">{currentUser.displayName || 'User'}</Heading>
                                    <Text color={mutedColor} fontSize="xs">{currentUser.email}</Text>
                                </VStack>

                                {getStatusBadge(userData?.status)}

                                <Divider borderColor={cardBorder} />

                                <VStack spacing={0.5}>
                                    <Text fontSize="xs" color={mutedColor} fontWeight="600" textTransform="uppercase" letterSpacing="0.06em">Member Since</Text>
                                    <Text fontWeight="600" fontSize="sm" color={textColor} className="tabular-nums">
                                        {currentUser.metadata?.creationTime ? new Date(currentUser.metadata.creationTime).toLocaleDateString(undefined, { year: 'numeric', month: 'long' }) : 'Recently'}
                                    </Text>
                                </VStack>

                                <VStack w="full" spacing={2}>
                                    <Button
                                        w="full"
                                        variant={isEditing ? "outline" : "solid"}
                                        leftIcon={<Icon as={isEditing ? FiX : FiEdit2} />}
                                        onClick={handleEditToggle}
                                        borderRadius="8px"
                                        h="40px"
                                        fontSize="sm"
                                    >
                                        {isEditing ? "Cancel" : "Edit Profile"}
                                    </Button>

                                    {isEditing && (
                                        <Button
                                            w="full"
                                            colorScheme="green"
                                            leftIcon={<Icon as={FiSave} />}
                                            onClick={handleSave}
                                            isLoading={isSubmitting}
                                            loadingText="Saving..."
                                            borderRadius="8px"
                                            h="40px"
                                            fontSize="sm"
                                        >
                                            Save Changes
                                        </Button>
                                    )}

                                    <Button
                                        w="full"
                                        variant="ghost"
                                        color="red.400"
                                        leftIcon={<Icon as={FiLogOut} />}
                                        onClick={handleLogout}
                                        borderRadius="8px"
                                        h="40px"
                                        fontSize="sm"
                                        _hover={{ bg: logoutHoverBg, color: 'red.500' }}
                                    >
                                        Logout
                                    </Button>
                                </VStack>
                            </VStack>
                        </Box>

                        {/* Right: Details */}
                        <Box flex="2">
                            <VStack spacing={4} align="stretch">
                                <Box bg={cardBg} p={6} borderRadius="12px" borderWidth="1px" borderColor={cardBorder} boxShadow="card">
                                    <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.08em" mb={4}>
                                        Personal Information
                                    </Text>
                                    <SimpleGrid columns={{ base: 1, md: 2 }} spacing={3}>
                                        {isEditing ? (
                                            <>
                                                <FormControl isInvalid={errors.name}>
                                                    <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Full Name</FormLabel>
                                                    <Input value={formData.name} onChange={(e) => setFormData({ ...formData, name: e.target.value })} borderRadius="8px" borderColor={inputBorder} h="42px" />
                                                    <FormErrorMessage fontSize="xs">{errors.name}</FormErrorMessage>
                                                </FormControl>
                                                <FormControl>
                                                    <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Email (Read Only)</FormLabel>
                                                    <Input value={userData?.email || currentUser.email} isReadOnly borderRadius="8px" h="42px" opacity={0.6} />
                                                </FormControl>
                                                <FormControl isInvalid={errors.phone}>
                                                    <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>Phone Number</FormLabel>
                                                    <Input value={formData.phone} onChange={(e) => setFormData({ ...formData, phone: e.target.value })} borderRadius="8px" type="tel" borderColor={inputBorder} h="42px" />
                                                    <FormErrorMessage fontSize="xs">{errors.phone}</FormErrorMessage>
                                                </FormControl>
                                            </>
                                        ) : (
                                            <>
                                                <InfoItem icon={FiUser} label="Full Name" value={userData?.displayName || currentUser.displayName} />
                                                <InfoItem icon={FiMail} label="Email" value={userData?.email || currentUser.email} />
                                                <InfoItem icon={FiPhone} label="Phone" value={userData?.phoneNumber} />
                                            </>
                                        )}
                                    </SimpleGrid>
                                </Box>

                                <Box bg={cardBg} p={6} borderRadius="12px" borderWidth="1px" borderColor={cardBorder} boxShadow="card">
                                    <Text fontSize="xs" fontWeight="700" color={mutedColor} textTransform="uppercase" letterSpacing="0.08em" mb={4}>
                                        Business Details
                                    </Text>
                                    {isEditing ? (
                                        <FormControl isInvalid={errors.gstPan}>
                                            <FormLabel fontSize="xs" fontWeight="600" color={mutedColor}>
                                                {isPublicStore ? "GSTIN / PAN (Optional)" : "GSTIN / PAN Number"}
                                            </FormLabel>
                                            <Input value={formData.gstPan} onChange={(e) => setFormData({ ...formData, gstPan: e.target.value.toUpperCase() })} borderRadius="8px" placeholder="Enter GSTIN or PAN" borderColor={inputBorder} h="42px" />
                                            <FormErrorMessage fontSize="xs">{errors.gstPan}</FormErrorMessage>
                                        </FormControl>
                                    ) : (
                                        <InfoItem icon={FiFileText} label="GSTIN / PAN" value={userData?.gstPan} />
                                    )}
                                </Box>
                            </VStack>
                        </Box>

                    </Flex>
                </MotionBox>
            </Container>
        </Box>
    );
};

export default ProfilePage;
