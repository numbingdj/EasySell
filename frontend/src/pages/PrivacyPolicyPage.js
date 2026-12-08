import React from 'react';
import { Text } from '@chakra-ui/react';
import LegalPageLayout, { PolicySection } from '../components/LegalPageLayout';

const PrivacyPolicyPage = () => (
  <LegalPageLayout
    title="Privacy Policy"
    description="How customer account, shipping, order, and payment verification information is collected, used, and protected."
    canonicalPath="/privacy-policy"
  >
    {({ isStorefront, entityName }) => (
      <>
        <PolicySection heading="1. Information We Collect">
          <Text>
            When you browse or place an order on {entityName}, we collect only the information needed to authenticate your account, verify buyer access (for private wholesale catalogs), and fulfill orders.
          </Text>
          <Text>
            This may include your name, email address, phone number, business/GST details (when applicable), delivery address, uploaded payment proof images, and UPI Unique Transaction Reference (UTR) numbers.
          </Text>
        </PolicySection>

        <PolicySection heading="2. How Information Is Used">
          <Text>
            Your details are used strictly to process orders, display applicable pricing tiers, verify UPI payment confirmations, provide order status updates, and respond to product requests or support inquiries.
          </Text>
          <Text>
            Storefront visit and order telemetry are recorded to help {isStorefront ? entityName : 'store owners'} measure catalog performance without selling personal buyer data to third parties.
          </Text>
        </PolicySection>

        <PolicySection heading="3. Infrastructure & Data Storage">
          <Text>
            Authentication, catalog records, and order state are stored using Google Firebase services with role- and store-scoped access rules. Uploaded product and payment proof images are stored via Cloudinary over HTTPS.
          </Text>
        </PolicySection>

        <PolicySection heading="4. Your Rights & Account Requests">
          <Text>
            You may update your buyer profile details from the Profile page at any time or request correction or deletion of your account information by contacting {isStorefront ? entityName : 'the store or platform support team'} via the Contact page.
          </Text>
        </PolicySection>
      </>
    )}
  </LegalPageLayout>
);

export default PrivacyPolicyPage;
