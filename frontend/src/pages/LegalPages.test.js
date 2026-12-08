import React from 'react';
import { render, screen } from '@testing-library/react';
import { ChakraProvider } from '@chakra-ui/react';
import theme from '../theme';
import PrivacyPolicyPage from './PrivacyPolicyPage';
import TermsOfServicePage from './TermsOfServicePage';
import RefundShippingPolicyPage from './RefundShippingPolicyPage';
import { useAuth } from '../context/AuthContext';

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

jest.mock('../context/AuthContext', () => ({
  useAuth: jest.fn(),
}));

const renderWithTheme = (ui) => render(<ChakraProvider theme={theme}>{ui}</ChakraProvider>);

describe('Legal policy pages', () => {
  test('render EasySell platform legal copy when on main domain', () => {
    useAuth.mockReturnValue({
      storeConfig: null,
      effectiveStoreHandle: '',
    });

    renderWithTheme(<PrivacyPolicyPage />);
    expect(screen.getByRole('heading', { name: 'Privacy Policy' })).toBeInTheDocument();
    expect(screen.getByText(/Applies to EasySell/i)).toBeInTheDocument();

    renderWithTheme(<TermsOfServicePage />);
    expect(screen.getByRole('heading', { name: 'Terms of Service' })).toBeInTheDocument();

    renderWithTheme(<RefundShippingPolicyPage />);
    expect(screen.getByRole('heading', { name: /Shipping, Cancellation & Refund Policy/i })).toBeInTheDocument();
  });
});
