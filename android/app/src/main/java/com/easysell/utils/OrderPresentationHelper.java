package com.easysell.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Pure presentation & fulfillment-stage formatting helpers for seller Order Detail views.
 */
public final class OrderPresentationHelper {

    public static final int STAGE_CANCELLED = -1;
    public static final int STAGE_PLACED = 1;
    public static final int STAGE_PROCESSING = 2;
    public static final int STAGE_SHIPPED = 3;
    public static final int STAGE_DELIVERED = 4;

    private OrderPresentationHelper() {
    }

    /**
     * Resolves an order's fulfillment status into a 1..4 timeline stage, or {@link #STAGE_CANCELLED}.
     */
    public static int resolveTimelineStage(@Nullable String rawStatus) {
        String normalized = rawStatus != null ? rawStatus.trim().toLowerCase(Locale.ROOT) : "";
        if ("cancelled".equals(normalized) || "failed".equals(normalized)) {
            return STAGE_CANCELLED;
        }
        if ("processing".equals(normalized)) {
            return STAGE_PROCESSING;
        }
        if ("shipped".equals(normalized)) {
            return STAGE_SHIPPED;
        }
        if ("delivered".equals(normalized) || "completed".equals(normalized)) {
            return STAGE_DELIVERED;
        }
        return STAGE_PLACED;
    }

    /**
     * Formats status strings (e.g. {@code "cancelled"} -> {@code "Cancelled"}) for clean UI badges.
     */
    @NonNull
    public static String formatOrderStatusLabel(@Nullable String rawStatus) {
        if (rawStatus == null || rawStatus.trim().isEmpty()) {
            return "Pending";
        }
        String clean = rawStatus.trim().replace('_', ' ').toLowerCase(Locale.ROOT);
        String[] parts = clean.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1));
            }
        }
        return sb.length() > 0 ? sb.toString() : "Pending";
    }

    @NonNull
    public static String formatPaymentStatusLabel(@Nullable String rawStatus) {
        if (rawStatus == null || rawStatus.trim().isEmpty()) {
            return "NOT AVAILABLE";
        }
        return rawStatus.trim().toUpperCase(Locale.ROOT).replace('_', ' ');
    }

    @NonNull
    public static String formatShippingAddress(
            @Nullable String address,
            @Nullable String city,
            @Nullable String pincode
    ) {
        String a = address != null ? address.trim() : "";
        String c = city != null ? city.trim() : "";
        String p = pincode != null ? pincode.trim() : "";
        StringBuilder base = new StringBuilder();
        if (!a.isEmpty()) base.append(a);
        if (!c.isEmpty()) {
            if (base.length() > 0) base.append(", ");
            base.append(c);
        }
        if (!p.isEmpty()) {
            if (base.length() > 0) base.append(" - ");
            base.append(p);
        }
        return base.toString();
    }
}
