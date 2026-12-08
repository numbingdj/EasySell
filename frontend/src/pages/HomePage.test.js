import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { ChakraProvider } from '@chakra-ui/react';
import theme from '../theme';
import HomePage from './HomePage';

jest.mock(
  'react-router-dom',
  () => {
    const ReactLib = require('react');
    return {
      Link: ReactLib.forwardRef(({ children, to, ...props }, ref) => (
        <a ref={ref} href={typeof to === 'string' ? to : '/'} {...props}>
          {children}
        </a>
      )),
    };
  },
  { virtual: true }
);

jest.mock('../firebase', () => ({
  db: {},
}));

jest.mock('firebase/firestore', () => ({
  collection: jest.fn(() => ({})),
  query: jest.fn(() => ({})),
  where: jest.fn(() => ({})),
  getDocs: jest.fn(),
}));

const { getDocs } = require('firebase/firestore');

const renderHome = () => render(<ChakraProvider theme={theme}>{<HomePage />}</ChakraProvider>);

describe('HomePage landing page', () => {
  beforeEach(() => {
    getDocs.mockResolvedValue({
      docs: [
        {
          id: 'store_1',
          data: () => ({
            storeHandle: 'acme',
            businessName: 'Acme Textiles',
            storeMode: 'public',
          }),
        },
        {
          id: 'store_2',
          data: () => ({
            storeHandle: 'bulkco',
            businessName: 'BulkCo Trading',
            storeMode: 'private',
          }),
        },
      ],
    });
  });
  test('switches StorefrontPreview between Public retail bulk tiers and Private B2B gated pricing', async () => {
    renderHome();

    expect(await screen.findByText('Acme Textiles')).toBeInTheDocument();
    expect(screen.getByText('₹410')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '25+ units' }));
    expect(screen.getByText('₹380')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Private B2B' }));
    expect(screen.getByText(/Wholesale pricing hidden/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Simulate approval' }));
    expect(screen.getByText('₹380')).toBeInTheDocument();
  });

  test('filters active storefronts by search query and supports clearing search', async () => {
    renderHome();

    expect(await screen.findByText('Acme Textiles')).toBeInTheDocument();
    expect(screen.getByText('BulkCo Trading')).toBeInTheDocument();

    const searchInput = screen.getByLabelText('Search active storefronts');
    fireEvent.change(searchInput, { target: { value: 'bulk' } });

    await waitFor(() => {
      expect(screen.queryByText('Acme Textiles')).not.toBeInTheDocument();
    });
    expect(screen.getByText('BulkCo Trading')).toBeInTheDocument();

    fireEvent.change(searchInput, { target: { value: 'nonexistent-store' } });
    fireEvent.click(screen.getByRole('button', { name: 'Clear search' }));
    expect(screen.getByText('Acme Textiles')).toBeInTheDocument();
  });
});
