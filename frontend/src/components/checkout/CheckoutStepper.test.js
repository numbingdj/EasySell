import React from 'react';
import { ChakraProvider } from '@chakra-ui/react';
import { render, screen } from '@testing-library/react';
import theme from '../../theme';
import CheckoutStepper from './CheckoutStepper';

jest.mock('react-router-dom', () => {
  const ReactActual = require('react');
  return {
    Link: ReactActual.forwardRef(({ children, to, ...props }, ref) => (
      <a ref={ref} href={to || '/'} {...props}>
        {children}
      </a>
    )),
  };
}, { virtual: true });

describe('CheckoutStepper', () => {
  const renderWithTheme = (ui) =>
    render(<ChakraProvider theme={theme}>{ui}</ChakraProvider>);

  test('marks step 2 active and links back to cart', () => {
    renderWithTheme(<CheckoutStepper activeStep={2} />);

    expect(screen.getByText('Cart')).toBeInTheDocument();
    expect(screen.getByText('Shipping & review')).toBeInTheDocument();
    expect(screen.getByText('Payment')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Return to cart' })).toHaveAttribute('href', '/cart');
  });

  test('does not link back to cart after order is on payment step', () => {
    renderWithTheme(<CheckoutStepper activeStep={3} />);

    expect(screen.queryByRole('link', { name: 'Return to cart' })).not.toBeInTheDocument();
    const currentStep = screen.getByRole('listitem', { current: 'step' });
    expect(currentStep).toHaveTextContent('Payment');
  });
});
