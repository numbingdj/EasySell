package com.easysell;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemPaymentAdminOrderBinding;
import com.easysell.paymentadmin.model.PaymentOrderItem;
import com.easysell.utils.MotionHelper;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class PaymentAdminOrderAdapter extends ListAdapter<PaymentOrderItem, PaymentAdminOrderAdapter.VH> {

    public interface ActionListener {
        void onOrderClick(PaymentOrderItem item);

        void onReconcile(PaymentOrderItem item);

        void onDispute(PaymentOrderItem item);

        void onReopen(PaymentOrderItem item);

        void onUnresolve(PaymentOrderItem item);
    }

    private static final DiffUtil.ItemCallback<PaymentOrderItem> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<PaymentOrderItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull PaymentOrderItem oldItem, @NonNull PaymentOrderItem newItem) {
                    return Objects.equals(oldItem.orderId, newItem.orderId);
                }

                @Override
                public boolean areContentsTheSame(@NonNull PaymentOrderItem oldItem, @NonNull PaymentOrderItem newItem) {
                    return Objects.equals(oldItem.orderId, newItem.orderId)
                            && Objects.equals(oldItem.paymentStatus, newItem.paymentStatus)
                            && Objects.equals(oldItem.utrNumber, newItem.utrNumber)
                            && Objects.equals(oldItem.createdAt, newItem.createdAt)
                            && Double.compare(oldItem.orderAmount, newItem.orderAmount) == 0
                            && Double.compare(oldItem.uniquePayableAmount, newItem.uniquePayableAmount) == 0;
                }
            };

    private final ActionListener listener;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

    public PaymentAdminOrderAdapter(ActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void setItems(List<PaymentOrderItem> newItems) {
        submitList(newItems == null ? null : new ArrayList<>(newItems));
    }

    public void appendItems(List<PaymentOrderItem> moreItems) {
        if (moreItems == null || moreItems.isEmpty()) return;
        List<PaymentOrderItem> merged = new ArrayList<>(getCurrentList());
        merged.addAll(moreItems);
        submitList(merged);
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemPaymentAdminOrderBinding binding = ItemPaymentAdminOrderBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        PaymentOrderItem item = getItem(position);
        if (item == null) {
            return;
        }
        String rawOrderId = safe(item.orderId);
        String shortId = rawOrderId.length() > 10 ? rawOrderId.substring(0, 10).toUpperCase(Locale.ROOT) : rawOrderId;
        h.binding.textOrderId.setText(shortId.isEmpty() ? "-" : "#" + shortId);

        String status = safe(item.paymentStatus).toUpperCase(Locale.ROOT);
        h.binding.textStatus.setText(formatStatus(status));
        applyStatusChip(h.binding.textStatus, status);

        h.binding.textOrderAmount.setText(currencyFormat.format(item.orderAmount));
        h.binding.textCollectAmount.setText(currencyFormat.format(item.uniquePayableAmount));
        h.binding.textUtr.setText(item.utrNumber == null || item.utrNumber.trim().isEmpty() ? "-" : item.utrNumber.trim());

        if (item.createdAt != null && item.createdAt > 0) {
            h.binding.textCreatedAt.setText(dateFormat.format(new Date(item.createdAt)));
        } else {
            h.binding.textCreatedAt.setText("-");
        }

        boolean canConfirm = "UTR_SUBMITTED".equals(status) || "PAYMENT_UNDER_REVIEW".equals(status);
        boolean canReopen = "DISPUTED".equals(status);
        boolean canUnresolve = "RECONCILED".equals(status);

        h.binding.buttonReconcile.setVisibility(canConfirm ? View.VISIBLE : View.GONE);
        h.binding.buttonDispute.setVisibility(canConfirm ? View.VISIBLE : View.GONE);
        h.binding.buttonReopen.setVisibility(canReopen ? View.VISIBLE : View.GONE);
        h.binding.buttonUnresolve.setVisibility(canUnresolve ? View.VISIBLE : View.GONE);
        h.binding.layoutActions.setVisibility((canConfirm || canReopen || canUnresolve) ? View.VISIBLE : View.GONE);

        h.binding.buttonReconcile.setOnClickListener(v -> {
            if (listener != null) listener.onReconcile(item);
        });
        h.binding.buttonDispute.setOnClickListener(v -> {
            if (listener != null) listener.onDispute(item);
        });
        h.binding.buttonReopen.setOnClickListener(v -> {
            if (listener != null) listener.onReopen(item);
        });
        h.binding.buttonUnresolve.setOnClickListener(v -> {
            if (listener != null) listener.onUnresolve(item);
        });
        h.binding.getRoot().setOnClickListener(v -> {
            if (listener != null) listener.onOrderClick(item);
        });
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String formatStatus(String status) {
        if (status == null || status.trim().isEmpty()) return "UNKNOWN";
        return status.replace('_', ' ');
    }

    private void applyStatusChip(TextView textView, String status) {
        int background;
        int textColor;

        switch (status) {
            case "UTR_SUBMITTED":
            case "PAYMENT_UNDER_REVIEW":
                background = R.drawable.bg_chip_orange;
                textColor = R.color.md_theme_onWarningContainer;
                break;
            case "RECONCILED":
                background = R.drawable.bg_chip_green;
                textColor = R.color.md_theme_onTertiaryContainer;
                break;
            case "DISPUTED":
                background = R.drawable.bg_chip_red;
                textColor = R.color.md_theme_onErrorContainer;
                break;
            case "EXPIRED":
            case "CANCELLED_BY_BUYER":
                background = R.drawable.bg_chip_gray;
                textColor = R.color.md_theme_onSurfaceVariant;
                break;
            default:
                background = R.drawable.bg_chip_blue;
                textColor = R.color.md_theme_onInfoContainer;
                break;
        }

        textView.setBackgroundResource(background);
        textView.setTextColor(ContextCompat.getColor(textView.getContext(), textColor));
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemPaymentAdminOrderBinding binding;

        VH(@NonNull ItemPaymentAdminOrderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(binding.getRoot());
        }
    }
}
