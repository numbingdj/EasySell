import React from 'react';
import { render, screen } from '@testing-library/react';
import { ChakraProvider } from '@chakra-ui/react';
import ProductCard from './ProductCard';
import theme from '../theme';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';

jest.mock(
  'react-router-dom',
  () => ({
    Link: ({ children, to, ...props }) => (
      <a href={typeof to === 'string' && to.length > 0 ? to : '/mock'} {...props}>
        {children}
      </a>
    ),
    useLocation: () => ({ pathname: '/catalogue/cat_1' }),
  }),
  { virtual: true }
);

jest.mock('../context/AuthContext', () => ({
  useAuth: jest.fn(),
}));

jest.mock('../context/CartContext', () => ({
  useCart: jest.fn(),
}));

const sampleProduct = {
  id: 'prod_1',
  catalogueId: 'cat_1',
  title: 'Cotton Kurta Set',
  category: 'Apparel',
  price: 1200,
  discountedPrice: 900,
  taxRate: 0,
  inStock: true,
  availableQuantity: 20,
};

const renderCard = () =>
  render(
    <ChakraProvider theme={theme}>
      <ProductCard product={sampleProduct} />
    </ChakraProvider>
  );

describe('ProductCard private storefront price gating', () => {
  beforeEach(() => {
    useCart.mockReturnValue({ billingMode: 'withBill' });
  });

  test('hides price and discount badge when store is private and visitor is signed out', () => {
    useAuth.mockReturnValue({
      storeConfig: { storeMode: 'private', inventoryTracking: true },
      storeConfigLoaded: true,
      currentUser: null,
      userData: null,
    });

    renderCard();

    expect(screen.getByText('Cotton Kurta Set')).toBeInTheDocument();
    expect(screen.getByText('Sign in to view price')).toBeInTheDocument();
    expect(screen.queryByText(/₹900/)).not.toBeInTheDocument();
    expect(screen.queryByText(/₹1,200/)).not.toBeInTheDocument();
    expect(screen.queryByText(/25% off/i)).not.toBeInTheDocument();
  });

  test('hides price when store is private and buyer status is pending', () => {
    useAuth.mockReturnValue({
      storeConfig: { storeMode: 'private', inventoryTracking: true },
      storeConfigLoaded: true,
      currentUser: { uid: 'buyer_1' },
      userData: { status: 'pending' },
    });

    renderCard();

    expect(screen.getByText('Approval pending')).toBeInTheDocument();
    expect(screen.queryByText(/₹900/)).not.toBeInTheDocument();
  });

  test('shows price and discount badge when store is private and buyer is approved', () => {
    useAuth.mockReturnValue({
      storeConfig: { storeMode: 'private', inventoryTracking: true },
      storeConfigLoaded: true,
      currentUser: { uid: 'buyer_1' },
      userData: { status: 'approved' },
    });

    renderCard();

    expect(screen.getByText('₹900')).toBeInTheDocument();
    expect(screen.getByText('₹1,200')).toBeInTheDocument();
    expect(screen.getByText('25% off')).toBeInTheDocument();
  });

  test('shows price when store is public even for signed-out visitors', () => {
    useAuth.mockReturnValue({
      storeConfig: { storeMode: 'public', inventoryTracking: true },
      storeConfigLoaded: true,
      currentUser: null,
      userData: null,
    });

    renderCard();

    expect(screen.getByText('₹900')).toBeInTheDocument();
    expect(screen.getByText('25% off')).toBeInTheDocument();
  });
});
