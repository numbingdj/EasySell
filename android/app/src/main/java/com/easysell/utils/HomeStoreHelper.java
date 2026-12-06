package com.easysell.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Shared storefront URL and FCM admin topic helpers for HomeActivity.
 */
public final class HomeStoreHelper {

    private HomeStoreHelper() {
    }

    @NonNull
    public static String buildStorefrontUrl(@Nullable String storeHandle, @Nullable String baseDomain) {
        String handle = ProfileHelper.normalizeStoreHandle(storeHandle);
        String domain = baseDomain != null ? baseDomain.trim() : "";
        if (handle.isEmpty() || domain.isEmpty()) {
            return "";
        }
        return "https://" + handle + "." + domain;
    }

    @NonNull
    public static String buildOrdersTopic(@Nullable String storeHandle) {
        String handle = ProfileHelper.normalizeStoreHandle(storeHandle);
        return handle.isEmpty() ? "" : ("admin_orders_" + handle);
    }

    @NonNull
    public static String buildNewUsersTopic(@Nullable String storeHandle) {
        String handle = ProfileHelper.normalizeStoreHandle(storeHandle);
        return handle.isEmpty() ? "" : ("admin_new_users_" + handle);
    }
}
