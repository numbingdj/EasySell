package com.easysell.config;

public final class FeatureFlags {
    private FeatureFlags() {}

    // Toggle to enable direct Firestore reads from the Android client for payment admin.
    // When false, repository will use backend snapshot fallback mode (via API).
    public static final boolean DIRECT_FIRESTORE_READS = true;
}
