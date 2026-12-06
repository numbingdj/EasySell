package com.easysell.paymentadmin;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.paymentadmin.model.PaymentOrderItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure business-logic helpers extracted from PaymentAdminActivity so filtering,
 * validation, bucket counting, and API error mapping are unit-testable on the JVM.
 */
public final class PaymentAdminHelper {

    public enum HistoryFilter {
        ALL,
        RECONCILED,
        DISPUTED,
        CANCELLED,
        EXPIRED
    }

    private static final Pattern UPI_ID_PATTERN =
            Pattern.compile("^[a-zA-Z0-9._\\-]{2,}@[a-zA-Z0-9.-]{2,}$");

    private PaymentAdminHelper() {
    }

    public static boolean isValidUpiId(@Nullable String upiId) {
        if (upiId == null) return false;
        String trimmed = upiId.trim();
        return !trimmed.isEmpty() && UPI_ID_PATTERN.matcher(trimmed).matches();
    }

    public static int countActiveBuckets(@Nullable List<BucketDto> buckets) {
        if (buckets == null || buckets.isEmpty()) return 0;
        int active = 0;
        for (BucketDto bucket : buckets) {
            if (bucket != null && bucket.status != null && "ACTIVE".equalsIgnoreCase(bucket.status.trim())) {
                active += 1;
            }
        }
        return active;
    }

    @NonNull
    public static HistoryFilter mapHistoryFilterPosition(int position) {
        if (position == 1) return HistoryFilter.RECONCILED;
        if (position == 2) return HistoryFilter.DISPUTED;
        if (position == 3) return HistoryFilter.CANCELLED;
        if (position == 4) return HistoryFilter.EXPIRED;
        return HistoryFilter.ALL;
    }

    @NonNull
    public static List<PaymentOrderItem> filterHistoryOrders(
            @Nullable List<PaymentOrderItem> items,
            @Nullable HistoryFilter filter
    ) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }
        if (filter == null || filter == HistoryFilter.ALL) {
            return new ArrayList<>(items);
        }

        String targetStatus;
        switch (filter) {
            case RECONCILED:
                targetStatus = "RECONCILED";
                break;
            case DISPUTED:
                targetStatus = "DISPUTED";
                break;
            case CANCELLED:
                targetStatus = "CANCELLED_BY_BUYER";
                break;
            case EXPIRED:
                targetStatus = "EXPIRED";
                break;
            default:
                return new ArrayList<>(items);
        }

        List<PaymentOrderItem> filtered = new ArrayList<>();
        for (PaymentOrderItem item : items) {
            if (item == null || item.paymentStatus == null) continue;
            if (targetStatus.equals(item.paymentStatus.trim().toUpperCase(Locale.ROOT))) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    @NonNull
    public static String mapErrorCode(@Nullable String code, @Nullable String fallbackMessage) {
        if (code == null || code.trim().isEmpty()) {
            return fallbackMessage != null ? fallbackMessage : "Request failed.";
        }

        switch (code) {
            case "UTR_CORRECTION_ALREADY_USED":
                return "UTR was already corrected once. No further correction is allowed.";
            case "REOPEN_REQUIRED":
                return "Order must be reopened before this action.";
            case "ORDER_NOT_CONFIRMABLE":
                return "Order is not in a confirmable state.";
            case "ORDER_NOT_RECONCILED":
                return "Only reconciled orders can be moved back to review.";
            case "ORDER_EXPIRED":
                return "Order has expired and cannot be processed.";
            case "INSUFFICIENT_BUCKET_BALANCE":
                return "Unable to rollback this order because bucket totals are out of sync.";
            case "SUFFIX_RESERVATION_CONFLICT":
                return "This payment suffix is already reserved by another order. Please check recent payments.";
            case "VENDOR_ACTIVE_BUCKET_EXISTS":
                return "An active collection account already exists for this payment handle.";
            case "BUCKET_NOT_FOUND":
                return "Collection account not found. Refresh and try again.";
            case "INVALID_INPUT":
                return (fallbackMessage != null && !fallbackMessage.trim().isEmpty())
                        ? fallbackMessage
                        : "Submitted details are invalid.";
            case "UNAUTHORIZED":
                return "Session expired. Please sign in again.";
            case "FORBIDDEN":
                return "You do not have admin access for this operation.";
            case "STORE_SCOPE_REQUIRED":
                return "Your store scope is missing. Update profile store handle and try again.";
            case "STORE_SCOPE_MISMATCH":
                return "You can only access payment setup for your own store.";
            case PaymentAdminRepository.CODE_FIRESTORE_READ_FAILED:
                return "Realtime feed is unavailable right now. Please retry.";
            case PaymentAdminRepository.CODE_REALTIME_FALLBACK_FAILED:
                return "Realtime feed failed and snapshot fallback also failed. Check network and retry.";
            default:
                return (fallbackMessage != null && !fallbackMessage.trim().isEmpty())
                        ? fallbackMessage
                        : (code + ": Request failed.");
        }
    }
}
