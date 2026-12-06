package com.easysell;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemCustomerPaymentHistoryBinding;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class CustomerPaymentHistoryAdapter extends ListAdapter<CustomerPaymentHistoryAdapter.PaymentHistoryItem, CustomerPaymentHistoryAdapter.VH> {

    public static class PaymentHistoryItem {
        public final String orderId;
        public final String paymentOrderId;
        public final String paymentStatus;
        public final String utrNumber;
        public final double payableAmount;
        public final Long eventTimeMs;

        public PaymentHistoryItem(
                String orderId,
                String paymentOrderId,
                String paymentStatus,
                String utrNumber,
                double payableAmount,
                Long eventTimeMs
        ) {
            this.orderId = orderId;
            this.paymentOrderId = paymentOrderId;
            this.paymentStatus = paymentStatus;
            this.utrNumber = utrNumber;
            this.payableAmount = payableAmount;
            this.eventTimeMs = eventTimeMs;
        }
    }

    private static final DiffUtil.ItemCallback<PaymentHistoryItem> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<PaymentHistoryItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull PaymentHistoryItem oldItem, @NonNull PaymentHistoryItem newItem) {
                    return Objects.equals(oldItem.paymentOrderId, newItem.paymentOrderId)
                            && Objects.equals(oldItem.orderId, newItem.orderId);
                }

                @Override
                public boolean areContentsTheSame(@NonNull PaymentHistoryItem oldItem, @NonNull PaymentHistoryItem newItem) {
                    return Objects.equals(oldItem.paymentStatus, newItem.paymentStatus)
                            && Objects.equals(oldItem.utrNumber, newItem.utrNumber)
                            && Double.compare(oldItem.payableAmount, newItem.payableAmount) == 0
                            && Objects.equals(oldItem.eventTimeMs, newItem.eventTimeMs);
                }
            };

    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

    public CustomerPaymentHistoryAdapter() {
        super(DIFF_CALLBACK);
    }

    public void setItems(List<PaymentHistoryItem> data) {
        submitList(data != null ? new ArrayList<>(data) : null);
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCustomerPaymentHistoryBinding binding = ItemCustomerPaymentHistoryBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        PaymentHistoryItem item = getItem(position);

        holder.binding.textPaymentHistoryReference.setText(buildReference(item));
        holder.binding.textPaymentHistoryAmount.setText(currencyFormat.format(item.payableAmount));
        holder.binding.textPaymentHistoryUtr.setText(
                holder.itemView.getContext().getString(R.string.customer_payment_utr_format, safeOrDash(item.utrNumber))
        );

        if (item.eventTimeMs != null && item.eventTimeMs > 0) {
            holder.binding.textPaymentHistoryDate.setText(dateFormat.format(new Date(item.eventTimeMs)));
        } else {
            holder.binding.textPaymentHistoryDate.setText("-");
        }

        String label = normalizeStatusLabel(item.paymentStatus);
        holder.binding.chipPaymentHistoryStatus.setText(label);
        applyPaymentStatusChip(holder.itemView.getContext(), holder.binding.chipPaymentHistoryStatus, item.paymentStatus);
    }

    private String buildReference(PaymentHistoryItem item) {
        String orderRef = formatOrderRef(item.orderId);
        String paymentRef = item.paymentOrderId != null ? item.paymentOrderId.trim() : "";
        if (paymentRef.isEmpty()) {
            return orderRef;
        }

        String shortPayment = paymentRef.length() > 10
                ? paymentRef.substring(0, 10).toUpperCase(Locale.ROOT)
                : paymentRef.toUpperCase(Locale.ROOT);
        return "Payment #" + shortPayment + " • " + orderRef;
    }

    private String formatOrderRef(String orderId) {
        String value = orderId != null ? orderId.trim() : "";
        if (value.isEmpty()) {
            return "Order #N/A";
        }

        String shortId = value.length() > 8 ? value.substring(0, 8).toUpperCase(Locale.ROOT) : value.toUpperCase(Locale.ROOT);
        return "Order #" + shortId;
    }

    private String safeOrDash(String value) {
        String normalized = value != null ? value.trim() : "";
        return normalized.isEmpty() ? "-" : normalized;
    }

    private String normalizeStatusLabel(String status) {
        if (status == null || status.trim().isEmpty()) {
            return "NOT AVAILABLE";
        }
        return status.trim().toUpperCase(Locale.ROOT).replace('_', ' ');
    }

    private void applyPaymentStatusChip(Context context, TextView chip, String status) {
        int bgRes = R.drawable.bg_chip_gray;
        int textColorRes = R.color.md_theme_onSurfaceVariant;

        String normalized = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        switch (normalized) {
            case "PENDING":
            case "UTR_SUBMITTED":
            case "PAYMENT_UNDER_REVIEW":
                bgRes = R.drawable.bg_chip_orange;
                textColorRes = R.color.md_theme_onWarningContainer;
                break;
            case "RECONCILED":
                bgRes = R.drawable.bg_chip_green;
                textColorRes = R.color.md_theme_onTertiaryContainer;
                break;
            case "DISPUTED":
                bgRes = R.drawable.bg_chip_red;
                textColorRes = R.color.md_theme_onErrorContainer;
                break;
            case "EXPIRED":
            case "CANCELLED_BY_BUYER":
            case "NOT_AVAILABLE":
                bgRes = R.drawable.bg_chip_gray;
                textColorRes = R.color.md_theme_onSurfaceVariant;
                break;
            default:
                if (!normalized.isEmpty()) {
                    bgRes = R.drawable.bg_chip_blue;
                    textColorRes = R.color.md_theme_onInfoContainer;
                }
                break;
        }

        chip.setBackgroundResource(bgRes);
        chip.setTextColor(ContextCompat.getColor(context, textColorRes));
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemCustomerPaymentHistoryBinding binding;

        VH(@NonNull ItemCustomerPaymentHistoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
