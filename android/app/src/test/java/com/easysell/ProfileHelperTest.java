package com.easysell;

import com.easysell.utils.ProfileHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ProfileHelperTest {

    @Test
    public void resolveStorefrontHost_prefersCustomDomainWhenEnabled() {
        String host = ProfileHelper.resolveStorefrontHost(
                "acmestore",
                "store.mmproperty.in",
                "https://shop.acme.com/",
                true
        );
        assertEquals("shop.acme.com", host);
        assertEquals(
                "https://shop.acme.com",
                ProfileHelper.resolveStorefrontUrl("acmestore", "store.mmproperty.in", "https://shop.acme.com/", true)
        );
    }

    @Test
    public void resolveStorefrontHost_usesHandleAndBaseDomainWhenCustomDisabledOrEmpty() {
        assertEquals(
                "MyStore.store.mmproperty.in".toLowerCase(),
                ProfileHelper.resolveStorefrontHost("MyStore", "store.mmproperty.in", "shop.acme.com", false)
        );
        assertEquals(
                "https://mystore.store.mmproperty.in",
                ProfileHelper.resolveStorefrontUrl("  MyStore ", "store.mmproperty.in", null, true)
        );
    }

    @Test
    public void resolveStorefrontHost_returnsEmptyWhenUnconfigured() {
        assertEquals("", ProfileHelper.resolveStorefrontHost("", "store.mmproperty.in", "", true));
        assertEquals("", ProfileHelper.resolveStorefrontUrl(null, "store.mmproperty.in", "   ", false));
    }

    @Test
    public void calculateCompleteness_scoresSixCoreSellerDetails() {
        ProfileHelper.CompletenessResult partial = ProfileHelper.calculateCompleteness(
                "ByDjDemoStore",
                "damn",
                "",
                "   ",
                null,
                "9876543210",
                null,
                ""
        );
        assertEquals(3, partial.completedSteps);
        assertEquals(6, partial.totalSteps);
        assertEquals(50, partial.percent);
        assertFalse(partial.isComplete());

        ProfileHelper.CompletenessResult complete = ProfileHelper.calculateCompleteness(
                "ByDjDemoStore",
                "damn",
                "+91 9876543210",
                "12 Market Street",
                "hello@demo.in",
                "",
                "",
                "https://res.cloudinary.com/demo/sig.png"
        );
        assertEquals(6, complete.completedSteps);
        assertEquals(100, complete.percent);
        assertTrue(complete.isComplete());
    }

    @Test
    public void isConfigured_handlesNullAndWhitespace() {
        assertFalse(ProfileHelper.isConfigured(null));
        assertFalse(ProfileHelper.isConfigured("   "));
        assertTrue(ProfileHelper.isConfigured("EasySell"));
    }

    @Test
    public void storeHandleValidation_matchesBackendRegexRules() {
        assertEquals("my_store-01", ProfileHelper.normalizeStoreHandle("  My_Store-01 "));
        assertTrue(ProfileHelper.isValidStoreHandle("abc"));
        assertTrue(ProfileHelper.isValidStoreHandle("demo-store_99"));
        assertFalse(ProfileHelper.isValidStoreHandle("ab"));
        assertFalse(ProfileHelper.isValidStoreHandle("-abc"));
        assertFalse(ProfileHelper.isValidStoreHandle("abc-"));
        assertFalse(ProfileHelper.isValidStoreHandle("bad handle"));
        assertFalse(ProfileHelper.isValidStoreHandle("very_long_store_handle_exceeding_forty_one_chars"));
    }
}
