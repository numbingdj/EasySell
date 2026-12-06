package com.easysell.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.easysell.Order;
import com.easysell.RewardClaimRequest;
import com.easysell.UserRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure query-filtering helpers for seller management lists.
 */
public final class SearchFilterHelper {

    private SearchFilterHelper() {
    }

    @NonNull
    public static String normalizeQuery(@Nullable String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    @NonNull
    public static List<UserRequest> filterUserRequests(
            @NonNull List<UserRequest> source,
            @Nullable String rawQuery
    ) {
        String query = normalizeQuery(rawQuery);
        if (query.isEmpty()) {
            return new ArrayList<>(source);
        }
        List<UserRequest> out = new ArrayList<>();
        for (UserRequest req : source) {
            if (req == null) continue;
            if (containsLower(req.getDisplayName(), query)
                    || containsLower(req.getBusinessName(), query)
                    || containsLower(req.getPhoneNumber(), query)
                    || containsLower(req.getEmail(), query)
                    || containsLower(req.getUid(), query)) {
                out.add(req);
            }
        }
        return out;
    }

    @NonNull
    public static List<RewardClaimRequest> filterRewardClaims(
            @NonNull List<RewardClaimRequest> source,
            @Nullable String rawQuery
    ) {
        String query = normalizeQuery(rawQuery);
        if (query.isEmpty()) {
            return new ArrayList<>(source);
        }
        List<RewardClaimRequest> out = new ArrayList<>();
        for (RewardClaimRequest claim : source) {
            if (claim == null) continue;
            if (containsLower(claim.getBuyerName(), query)
                    || containsLower(claim.getBuyerEmail(), query)
                    || containsLower(claim.getRewardTitle(), query)
                    || containsLower(claim.getDocId(), query)) {
                out.add(claim);
            }
        }
        return out;
    }

    @NonNull
    public static List<Order> filterOrders(
            @NonNull List<Order> source,
            @Nullable String rawQuery
    ) {
        String query = normalizeQuery(rawQuery);
        if (query.isEmpty()) {
            return new ArrayList<>(source);
        }
        List<Order> out = new ArrayList<>();
        for (Order order : source) {
            if (order == null) continue;
            String id = order.getId() != null ? order.getId().toLowerCase(Locale.ROOT) : "";
            String shortId = id.length() > 8 ? id.substring(0, 8) : id;
            String buyerName = order.getShippingAddress() != null ? order.getShippingAddress().getName() : null;
            String buyerPhone = order.getShippingAddress() != null ? order.getShippingAddress().getPhone() : null;
            if (id.contains(query)
                    || ("#ord-" + shortId).contains(query)
                    || containsLower(buyerName, query)
                    || containsLower(buyerPhone, query)) {
                out.add(order);
            }
        }
        return out;
    }

    private static boolean containsLower(@Nullable String value, @NonNull String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }
}
