package com.easysell.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure presentation and validation helpers for the seller Profile screen.
 */
public final class ProfileHelper {

    public static final int COMPLETENESS_TOTAL_STEPS = 6;
    private static final Pattern STORE_HANDLE_PATTERN =
            Pattern.compile("^[a-z0-9][a-z0-9-_]{1,38}[a-z0-9]$");

    private ProfileHelper() {
    }

    public static final class CompletenessResult {
        public final int completedSteps;
        public final int totalSteps;
        public final int percent;

        public CompletenessResult(int completedSteps, int totalSteps) {
            this.completedSteps = Math.max(0, Math.min(completedSteps, totalSteps));
            this.totalSteps = Math.max(1, totalSteps);
            this.percent = Math.round((this.completedSteps * 100f) / this.totalSteps);
        }

        public boolean isComplete() {
            return completedSteps >= totalSteps;
        }
    }

    public static boolean isConfigured(@Nullable String value) {
        return value != null && !value.trim().isEmpty();
    }

    @NonNull
    public static String normalizeStoreHandle(@Nullable String rawHandle) {
        return trimOrEmpty(rawHandle).toLowerCase(Locale.ROOT);
    }

    /**
     * Validates a seller storefront handle using the same rules as the backend claims service:
     * 3-40 lowercase alphanumeric chars, hyphens, or underscores, starting and ending with alphanumeric.
     */
    public static boolean isValidStoreHandle(@Nullable String rawHandle) {
        String normalized = normalizeStoreHandle(rawHandle);
        return STORE_HANDLE_PATTERN.matcher(normalized).matches();
    }

    @NonNull
    public static String trimOrEmpty(@Nullable String value) {
        return value != null ? value.trim() : "";
    }

    /**
     * Resolves the bare storefront host (e.g. {@code mystore.store.mmproperty.in} or custom domain),
     * or returns empty string when neither custom domain nor handle is configured.
     */
    @NonNull
    public static String resolveStorefrontHost(
            @Nullable String storeHandle,
            @Nullable String baseDomain,
            @Nullable String customDomain,
            boolean preferCustomDomain
    ) {
        String cleanCustom = stripProtocolAndTrailingSlash(customDomain);
        if (preferCustomDomain && !cleanCustom.isEmpty()) {
            return cleanCustom;
        }
        String cleanHandle = trimOrEmpty(storeHandle).toLowerCase(Locale.ROOT);
        String cleanBase = stripProtocolAndTrailingSlash(baseDomain);
        if (!cleanHandle.isEmpty() && !cleanBase.isEmpty()) {
            return cleanHandle + "." + cleanBase;
        }
        if (!cleanCustom.isEmpty()) {
            return cleanCustom;
        }
        return "";
    }

    /**
     * Resolves the full HTTPS storefront URL suitable for sharing or opening in a browser,
     * or returns empty string when unconfigured.
     */
    @NonNull
    public static String resolveStorefrontUrl(
            @Nullable String storeHandle,
            @Nullable String baseDomain,
            @Nullable String customDomain,
            boolean preferCustomDomain
    ) {
        String host = resolveStorefrontHost(storeHandle, baseDomain, customDomain, preferCustomDomain);
        return host.isEmpty() ? "" : "https://" + host;
    }

    /**
     * Computes seller store profile readiness across the 6 key trust & operations fields:
     * business name, store handle, primary phone, business address, customer support contact, and signature.
     */
    @NonNull
    public static CompletenessResult calculateCompleteness(
            @Nullable String businessName,
            @Nullable String storeHandle,
            @Nullable String phone,
            @Nullable String address,
            @Nullable String contactEmail,
            @Nullable String contactPhone,
            @Nullable String contactWhatsapp,
            @Nullable String signatureUrl
    ) {
        int done = 0;
        if (isConfigured(businessName)) done++;
        if (isConfigured(storeHandle)) done++;
        if (isConfigured(phone)) done++;
        if (isConfigured(address)) done++;
        if (isConfigured(contactEmail) || isConfigured(contactPhone) || isConfigured(contactWhatsapp)) done++;
        if (isConfigured(signatureUrl)) done++;
        return new CompletenessResult(done, COMPLETENESS_TOTAL_STEPS);
    }

    @NonNull
    private static String stripProtocolAndTrailingSlash(@Nullable String raw) {
        String value = trimOrEmpty(raw);
        if (value.startsWith("https://")) {
            value = value.substring("https://".length());
        } else if (value.startsWith("http://")) {
            value = value.substring("http://".length());
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}
