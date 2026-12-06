package com.easysell;

import com.easysell.utils.HomeStoreHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class HomeStoreHelperTest {

    @Test
    public void buildStorefrontUrl_normalizesHandleAndGuardsEmptyInputs() {
        assertEquals("https://acme-store.store.mmproperty.in",
                HomeStoreHelper.buildStorefrontUrl("  Acme-Store ", "store.mmproperty.in"));
        assertEquals("", HomeStoreHelper.buildStorefrontUrl("", "store.mmproperty.in"));
        assertEquals("", HomeStoreHelper.buildStorefrontUrl("acme", "  "));
    }

    @Test
    public void notificationTopics_useNormalizedHandle() {
        assertEquals("admin_orders_my-shop", HomeStoreHelper.buildOrdersTopic(" My-Shop "));
        assertEquals("admin_new_users_my-shop", HomeStoreHelper.buildNewUsersTopic("My-Shop"));
        assertEquals("", HomeStoreHelper.buildOrdersTopic(null));
        assertEquals("", HomeStoreHelper.buildNewUsersTopic("  "));
    }
}
