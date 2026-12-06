import React from 'react';
import { render, screen } from '@testing-library/react';
import { ChakraProvider } from '@chakra-ui/react';
import theme from '../theme';
import StoreLogoBadge from './StoreLogoBadge';

const renderWithTheme = (ui) => render(<ChakraProvider theme={theme}>{ui}</ChakraProvider>);

describe('StoreLogoBadge', () => {
  test('renders EasySell brand mark on the main website', () => {
    renderWithTheme(
      <StoreLogoBadge
        isStorefront={false}
        storeLogo=""
        storeLabel="EasySell"
        storeConfigLoaded
      />
    );
    expect(screen.getByTestId('easysell-brand-mark')).toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });

  test('renders storefront image logo when storeLogo is configured', () => {
    renderWithTheme(
      <StoreLogoBadge
        isStorefront
        storeLogo="https://cdn.example.com/acme-logo.png"
        storeLabel="Acme Wholesale"
        storeConfigLoaded
      />
    );
    const img = screen.getByRole('img', { name: 'Acme Wholesale logo' });
    expect(img).toHaveAttribute('src', 'https://cdn.example.com/acme-logo.png');
    expect(screen.queryByTestId('easysell-brand-mark')).not.toBeInTheDocument();
  });

  test('renders storefront monogram badge (not EasySell logo) when storefront has no custom logo', () => {
    renderWithTheme(
      <StoreLogoBadge
        isStorefront
        storeLogo=""
        storeLabel="Acme Wholesale"
        storeConfigLoaded
      />
    );
    expect(screen.getByText('A')).toBeInTheDocument();
    expect(screen.queryByTestId('easysell-brand-mark')).not.toBeInTheDocument();
  });
});
