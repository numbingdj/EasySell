import React, { Suspense, lazy, useEffect } from 'react';
import { Routes, Route } from 'react-router-dom';
import HomePage from './pages/HomePage';
import StorefrontPage from './pages/StorefrontPage';
import Navbar from './components/Navbar';
import Footer from './components/Footer';
import ProtectedRoute from './components/ProtectedRoute';
import ScrollToTop from './components/ScrollToTop';
import ErrorBoundary from './components/ErrorBoundary';
import SpinnerComponent from './components/Spinner';
import { Box, Flex } from '@chakra-ui/react';
import { resolveStoreContext } from './utils/storeResolver';
import { useAuth } from './context/AuthContext';

const CataloguePage = lazy(() => import('./pages/CataloguePage'));
const ProductDetailPage = lazy(() => import('./pages/ProductDetailPage'));
const CartPage = lazy(() => import('./pages/CartPage'));
const CheckoutPage = lazy(() => import('./pages/CheckoutPage'));
const LoginPage = lazy(() => import('./pages/LoginPage'));
const OrderHistoryPage = lazy(() => import('./pages/OrderHistoryPage'));
const OrderTrackingPage = lazy(() => import('./pages/OrderTrackingPage'));
const OrderPaymentPage = lazy(() => import('./pages/OrderPaymentPage'));
const ProfilePage = lazy(() => import('./pages/ProfilePage'));
const NotFoundPage = lazy(() => import('./pages/NotFoundPage'));
const RequestProductPage = lazy(() => import('./pages/RequestProductPage'));
const ContactPage = lazy(() => import('./pages/ContactPage'));
const AboutUsPage = lazy(() => import('./pages/AboutUsPage'));
const RewardsPage = lazy(() => import('./pages/RewardsPage'));
const PrivacyPolicyPage = lazy(() => import('./pages/PrivacyPolicyPage'));
const TermsOfServicePage = lazy(() => import('./pages/TermsOfServicePage'));
const RefundShippingPolicyPage = lazy(() => import('./pages/RefundShippingPolicyPage'));

const getStoreSlug = () => {
  const context = resolveStoreContext();
  return context.type === 'subdomain' || context.type === 'customDomain'
    ? context.handle || context.domain
    : null;
};

function App() {
  const storeSlug = getStoreSlug();
  const { storeConfig, storeConfigLoaded } = useAuth();

  useEffect(() => {
    if (!storeSlug || !storeConfigLoaded) return;
    const storeLogo = storeConfig?.logoUrl || storeConfig?.profileImageUrl;
    if (!storeLogo) return;

    const iconLinks = document.head.querySelectorAll('link[rel="icon"], link[rel="apple-touch-icon"]');
    iconLinks.forEach((link) => {
      link.setAttribute('href', storeLogo);
      if (link.getAttribute('type') === 'image/svg+xml') {
        link.removeAttribute('type');
      }
    });
  }, [storeSlug, storeConfig, storeConfigLoaded]);

  return (
    <Flex direction="column" minH="100vh">
      <Box
        as="a"
        href="#main-content"
        position="fixed"
        top="-100px"
        left={4}
        zIndex="tooltip"
        bg="accent.600"
        color="white"
        px={4}
        py={2}
        borderRadius="8px"
        fontSize="sm"
        fontWeight="600"
        _focus={{ top: 4 }}
      >
        Skip to main content
      </Box>
      <ScrollToTop />
      <Navbar />
      <Box as="main" id="main-content" flex="1" tabIndex={-1} _focus={{ outline: 'none' }}>
        <ErrorBoundary>
          <Suspense fallback={<SpinnerComponent />}>
            <Routes>
              <Route
                path="/"
                element={storeSlug ? <StorefrontPage subdomain={storeSlug} /> : <HomePage />}
              />
              <Route path="/login" element={<LoginPage />} />
              <Route path="/signup" element={<LoginPage />} />
              <Route path="/about-us" element={<AboutUsPage />} />
              <Route path="/catalogue/:catalogueId" element={<CataloguePage />} />
              <Route path="/product/:catalogueId/:productId" element={<ProductDetailPage />} />
              <Route path="/product/:productId" element={<ProductDetailPage />} />
              <Route path="/contact" element={<ContactPage />} />
              <Route path="/rewards" element={<RewardsPage />} />
              <Route path="/privacy-policy" element={<PrivacyPolicyPage />} />
              <Route path="/terms" element={<TermsOfServicePage />} />
              <Route path="/shipping-refund-policy" element={<RefundShippingPolicyPage />} />
              <Route
                path="/request-product"
                element={
                  <ProtectedRoute>
                    <RequestProductPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/cart"
                element={
                  <ProtectedRoute>
                    <CartPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/checkout"
                element={
                  <ProtectedRoute>
                    <CheckoutPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/orders"
                element={
                  <ProtectedRoute>
                    <OrderHistoryPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/order-details/:catalogueId/:orderId"
                element={
                  <ProtectedRoute>
                    <OrderTrackingPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/order-payment/:catalogueId/:orderId"
                element={
                  <ProtectedRoute>
                    <OrderPaymentPage />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/profile"
                element={
                  <ProtectedRoute>
                    <ProfilePage />
                  </ProtectedRoute>
                }
              />
              <Route path="*" element={<NotFoundPage />} />
            </Routes>
          </Suspense>
        </ErrorBoundary>
      </Box>
      <Footer />
    </Flex>
  );
}

export default App;
