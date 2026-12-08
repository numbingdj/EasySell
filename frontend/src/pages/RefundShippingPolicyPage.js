import React from 'react';
import { Text } from '@chakra-ui/react';
import LegalPageLayout, { PolicySection } from '../components/LegalPageLayout';

const RefundShippingPolicyPage = () => (
  <LegalPageLayout
    title="Shipping, Cancellation & Refund Policy"
    description="Dispatch timelines, order cancellation rules, and refund handling for storefront orders."
    canonicalPath="/shipping-refund-policy"
  >
    {({ isStorefront, entityName }) => (
      <>
        <PolicySection heading="1. Dispatch & Shipping">
          <Text>
            Orders are packed and dispatched directly by {isStorefront ? entityName : 'the respective seller'} using the shipping address and preferred transport/logistics details provided at checkout.
          </Text>
          <Text>
            Live order progress (Placed, Processing, Shipped, Delivered) is visible on your Order Details page as updates are recorded by the seller.
          </Text>
        </PolicySection>

        <PolicySection heading="2. Order Cancellations">
          <Text>
            Eligible orders may be cancelled directly from the Order Details page prior to dispatch, or by contacting {isStorefront ? entityName : 'the seller'} before shipment begins.
          </Text>
          <Text>
            Once an order moves to Processing or Shipped, cancellation requests are reviewed directly by the seller.
          </Text>
        </PolicySection>

        <PolicySection heading="3. Returns & Refunds">
          <Text>
            If you receive damaged, defective, or incorrect items, please report the issue with order ID and photos via the Contact page promptly after delivery.
          </Text>
          <Text>
            Approved refunds for verified UPI payments are settled directly between the seller and buyer to the original payment source or as mutually agreed, typically within 5–7 business days of approval.
          </Text>
        </PolicySection>
      </>
    )}
  </LegalPageLayout>
);

export default RefundShippingPolicyPage;
