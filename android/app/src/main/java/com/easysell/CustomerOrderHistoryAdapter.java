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

import com.easysell.databinding.ItemCustomerOrderHistoryBinding;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class CustomerOrderHistoryAdapter extends ListAdapter<CustomerOrderHistoryAdapter.OrderHistoryItem, CustomerOrderHistoryAdapter.VH> {

    public static class OrderHistoryItem {
        public final String orderId;
        public final Long orderDateMs;
        public final String fulfillmentStatus;
        public final String paymentStatus;
        public final double totalAmount;
        public final int itemCount;

        public OrderHistoryItem(
                String orderId,
                Long orderDateMs,
                String fulfillmentStatus,
                String paymentStatus,
                double totalAmount,
                int itemCount
        ) {
            this.orderId = orderId;
            this.orderDateMs = orderDateMs;
            this.fulfillmentStatus = fulfillmentStatus;
            this.paymentStatus = paymentStatus;
            this.totalAmount = totalAmount;
            this.itemCount = itemCount;
        }
    }

    private static final DiffUtil.ItemCallback<OrderHistoryItem> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<OrderHistoryItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull OrderHistoryItem oldItem, @NonNull OrderHistoryItem newItem) {
                    return Objects.equals(oldItem.orderId, newItem.orderId);
                }

                @Override
                public boolean areContentsTheSame(@NonNull OrderHistoryItem oldItem, @NonNull OrderHistoryItem newItem) {
                    return Objects.equals(oldItem.orderDateMs, newItem.orderDateMs)
                            && Objects.equals(oldItem.fulfillmentStatus, newItem.fulfillmentStatus)
                            && Objects.equals(oldItem.paymentStatus, newItem.paymentStatus)
                            && Double.compare(oldItem.totalAmount, newItem.totalAmount) == 0
                            && oldItem.itemCount == newItem.itemCount;
                }
            };

    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

    public CustomerOrderHistoryAdapter() {
        super(DIFF_CALLBACK);
    }

    public void setItems(List<OrderHistoryItem> data) {
        submitList(data != null ? new ArrayList<>(data) : null);
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCustomerOrderHistoryBinding binding = ItemCustomerOrderHistoryBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        OrderHistoryItem item = getItem(position);

        holder.binding.textHistoryOrderId.setText(formatOrderRef(item.orderId));
        if (item.orderDateMs != null && item.orderDateMs > 0) {
            holder.binding.textHistoryOrderDate.setText(dateFormat.format(new Date(item.orderDateMs)));
        } else {
            holder.binding.textHistoryOrderDate.setText("-");
        }

        holder.binding.textHistoryOrderTotal.setText(currencyFormat.format(item.totalAmount));
        holder.binding.textHistoryItemCount.setText(holder.itemView.getResources().getQuantityString(
                R.plurals.order_items_count,
                item.itemCount,
                item.itemCount
        ));

        String fulfillmentStatusLabel = normalizeStatusLabel(item.fulfillmentStatus);
        holder.binding.chipHistoryFulfillmentStatus.setText(fulfillmentStatusLabel);
        applyFulfillmentStatusChip(holder.itemView.getContext(), holder.binding.chipHistoryFulfillmentStatus, item.fulfillmentStatus);

        String paymentStatusLabel = normalizeStatusLabel(item.paymentStatus);
        holder.binding.chipHistoryPaymentStatus.setText(paymentStatusLabel);
        applyPaymentStatusChip(holder.itemView.getContext(), holder.binding.chipHistoryPaymentStatus, item.paymentStatus);
    }

    private String formatOrderRef(String orderId) {
        String value = orderId != null ? orderId.trim() : "";
        if (value.isEmpty()) {
            return "Order #N/A";
        }
        String shortId = value.length() > 8 ? value.substring(0, 8).toUpperCase(Locale.ROOT) : value.toUpperCase(Locale.ROOT);
        return "Order #" + shortId;
    }

    private String normalizeStatusLabel(String status) {
        if (status == null || status.trim().isEmpty()) {
            return "NOT AVAILABLE";
        }
        return status.trim().toUpperCase(Locale.ROOT).replace('_', ' ');
    }

    private void applyFulfillmentStatusChip(Context context, TextView chip, String status) {
        int bgRes = R.drawable.bg_chip_gray;
        int textColorRes = R.color.md_theme_onSurfaceVariant;

        String normalized = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        switch (normalized) {
            case "PLACED":
            case "PENDING":
                bgRes = R.drawable.bg_chip_blue;
                textColorRes = R.color.md_theme_onInfoContainer;
                break;
            case "PROCESSING":
            case "SHIPPED":
                bgRes = R.drawable.bg_chip_orange;
                textColorRes = R.color.md_theme_onWarningContainer;
                break;
            case "DELIVERED":
            case "COMPLETED":
                bgRes = R.drawable.bg_chip_green;
                textColorRes = R.color.md_theme_onTertiaryContainer;
                break;
            case "CANCELLED":
            case "FAILED":
            case "REJECTED":
                bgRes = R.drawable.bg_chip_red;
                textColorRes = R.color.md_theme_onErrorContainer;
                break;
            default:
                break;
        }

        chip.setBackgroundResource(bgRes);
        chip.setTextColor(ContextCompat.getColor(context, textColorRes));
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
        final ItemCustomerOrderHistoryBinding binding;

        VH(@NonNull ItemCustomerOrderHistoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
