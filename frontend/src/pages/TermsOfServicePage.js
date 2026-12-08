import React from 'react';
import { Text } from '@chakra-ui/react';
import LegalPageLayout, { PolicySection } from '../components/LegalPageLayout';

const TermsOfServicePage = () => (
  <LegalPageLayout
    title="Terms of Service"
    description="Terms governing storefront browsing, buyer verification, wholesale pricing, orders, and payments."
    canonicalPath="/terms"
  >
    {({ isStorefront, entityName }) => (
      <>
        <PolicySection heading="1. Scope & Platform Role">
          <Text>
            {isStorefront
              ? `${entityName} operates this digital storefront on the EasySell platform. Orders placed here constitute a direct transaction between you (the buyer) and ${entityName} (the seller).`
              : 'EasySell provides multi-tenant digital catalog and ordering software for independent retail and B2B wholesale sellers. Each storefront is independently operated by its respective seller.'}
          </Text>
        </PolicySection>

        <PolicySection heading="2. Buyer Accounts & Private Catalogs">
          <Text>
            On private B2B storefronts, product pricing and checkout access require seller verification. Sellers may approve, decline, or revoke buyer access at their discretion based on business verification details.
          </Text>
        </PolicySection>

        <PolicySection heading="3. Pricing, Taxes & Order Acceptance">
          <Text>
            Prices, minimum order quantities (MOQ), volume discount slabs, and applicable taxes are displayed at checkout before order submission. Orders remain subject to stock availability and seller confirmation.
          </Text>
        </PolicySection>

        <PolicySection heading="4. Payments & Acceptable Use">
          <Text>
            Buyers submitting UPI payments must provide accurate UTR numbers and genuine payment proofs. Submitting fraudulent UTRs, attempting unauthorized access, or scraping private catalog data is prohibited.
          </Text>
        </PolicySection>

        <PolicySection heading="5. Governing Law">
          <Text>
            These terms are governed by the applicable laws of India, including the Consumer Protection (E-Commerce) Rules, 2020 where consumer transactions apply.
          </Text>
        </PolicySection>
      </>
    )}
  </LegalPageLayout>
);

export default TermsOfServicePage;
