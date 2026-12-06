import React from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { ChakraProvider } from '@chakra-ui/react';
import theme from '../../theme';
import CheckoutOrderSummary from './CheckoutOrderSummary';

const baseColors = {
  cardBg: '#FFFFFF',
  textColor: 'gray.800',
  mutedColor: 'gray.500',
  borderColor: 'gray.100',
  hoverBg: 'gray.50',
  inputBorder: 'gray.200',
  priceColor: 'brand.600',
  stepBg: 'brand.50',
  stepActiveColor: 'brand.600',
  quantityInputBgActive: 'blackAlpha.50',
};

describe('CheckoutOrderSummary', () => {
  test('renders readiness banner, items, reward savings, and quantity callbacks', () => {
    const updateQuantity = jest.fn();
    const selectRedeemReward = jest.fn();

    render(
      <ChakraProvider theme={theme}>
        <CheckoutOrderSummary
          itemCount={2}
          paymentReadinessLoading={false}
          paymentReadiness={{ ready: true }}
          cartItems={[
            {
              cartId: 'c1',
              title: 'Ceramic Mug',
              quantity: 2,
              variant: { options: { Color: 'Ivory' } },
              productData: { minOrderQty: 1, availableQuantity: 10 },
              priceDetails: { lineItemTotal: 590, lineItemSubtotal: 500 },
            },
          ]}
          billingMode="withBill"
          updateQuantity={updateQuantity}
          toast={jest.fn()}
          storeConfig={{ rewardsEnabled: true, rewardsPointsPerRupee: 1 }}
          rewardsEnabled
          currentPoints={200}
          rewardsLoading={false}
          availableRewards={[
            { id: 'rew_1', title: '10% Off', type: 'percent_off', value: 10, pointsCost: 100 },
          ]}
          selectedReward={{ id: 'rew_1', title: '10% Off', type: 'percent_off', value: 10, pointsCost: 100 }}
          suggestedRewardById={new Map([['rew_1', 59]])}
          topSuggestedRewardId="rew_1"
          clearRedeemReward={jest.fn()}
          selectRedeemReward={selectRedeemReward}
          rewardDiscount={59}
          displayGrandTotal={531}
          cartSubtotal={500}
          cartTotalTax={90}
          onBrowseRewards={jest.fn()}
          formatCurrency={(amt) => `₹${amt.toFixed(2)}`}
          colors={baseColors}
        />
      </ChakraProvider>
    );

    expect(screen.getByText('Instant payment route is available for this order amount.')).toBeInTheDocument();
    expect(screen.getByText('Ceramic Mug')).toBeInTheDocument();
    expect(screen.getByText('Best value')).toBeInTheDocument();
    expect(screen.getByText('Savings applied: ₹59.00')).toBeInTheDocument();
    expect(screen.getByText('₹531.00')).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText('Increase'));
    expect(updateQuantity).toHaveBeenCalledWith('c1', 3);

    fireEvent.click(screen.getByText('10% Off'));
    expect(selectRedeemReward).toHaveBeenCalled();
  });
});
