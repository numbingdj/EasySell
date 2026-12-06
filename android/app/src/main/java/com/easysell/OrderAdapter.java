package com.easysell;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemOrderBinding;
import com.easysell.utils.MotionHelper;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

public class OrderAdapter extends ListAdapter<Order, OrderAdapter.OrderViewHolder> {

    private static final String TAG = "OrderAdapter";

    private static final DiffUtil.ItemCallback<Order> DIFF_CALLBACK = new DiffUtil.ItemCallback<Order>() {
        @Override
        public boolean areItemsTheSame(@NonNull Order oldItem, @NonNull Order newItem) {
            return Objects.equals(oldItem.getId(), newItem.getId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Order oldItem, @NonNull Order newItem) {
            Date oldDate = oldItem.getResolvedDate();
            Date newDate = newItem.getResolvedDate();
            return Objects.equals(oldItem.getId(), newItem.getId())
                    && Objects.equals(oldItem.getStatus(), newItem.getStatus())
                    && Objects.equals(oldItem.getResolvedPaymentStatus(), newItem.getResolvedPaymentStatus())
                    && Objects.equals(oldItem.getResolvedUtrNumber(), newItem.getResolvedUtrNumber())
                    && Objects.equals(oldItem.getUserId(), newItem.getUserId())
                    && Objects.equals(oldDate, newDate)
                    && Double.compare(oldItem.getResolvedPayableAmount(), newItem.getResolvedPayableAmount()) == 0
                    && Double.compare(oldItem.getTotalAmount(), newItem.getTotalAmount()) == 0;
        }
    };

    private final OnOrderClickListener listener;
    private final FirebaseFirestore db;
    private final SimpleDateFormat dateFormat;

    public interface OnOrderClickListener {
        void onOrderClick(Order order);
    }

    public OrderAdapter(List<Order> orderList, OnOrderClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
        this.db = FirebaseFirestore.getInstance();
        this.dateFormat = new SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault());
        this.dateFormat.setTimeZone(TimeZone.getDefault());
        if (orderList != null) {
            submitList(new ArrayList<>(orderList));
        }
    }

    @NonNull
    @Override
    public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOrderBinding binding = ItemOrderBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new OrderViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
        holder.bind(getItem(position), listener, db, dateFormat);
    }

    static class OrderViewHolder extends RecyclerView.ViewHolder {
        private static final Map<String, String> customerNameCache = new ConcurrentHashMap<>();

        private final ItemOrderBinding binding;

        OrderViewHolder(@NonNull ItemOrderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(binding.getRoot());
        }

        public void bind(final Order order, final OnOrderClickListener listener, FirebaseFirestore db, SimpleDateFormat dateFormat) {
            if (order == null) {
                return;
            }
            Context context = binding.getRoot().getContext();

            String rawId = order.getId();
            String displayId = (rawId != null && rawId.length() > 8)
                    ? rawId.substring(0, 8).toUpperCase(Locale.ROOT)
                    : (rawId != null ? rawId : "UNKNOWN");
            binding.orderIdText.setText(context.getString(R.string.order_id_prefix_format, displayId));

            Date resolvedDate = order.getResolvedDate();
            if (resolvedDate != null) {
                binding.orderDateText.setText(dateFormat.format(resolvedDate));
            } else {
                binding.orderDateText.setText(R.string.order_date_unavailable);
            }

            double displayAmount = order.getResolvedPayableAmount();
            if (displayAmount <= 0d) {
                displayAmount = order.getTotalAmount();
            }
            NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
            binding.orderTotalText.setText(currencyFormat.format(displayAmount));

            String status = order.getStatus();
            if (status == null || status.trim().isEmpty()) {
                String ps = order.getResolvedPaymentStatus();
                if (ps != null && !ps.trim().isEmpty()) {
                    status = formatSentenceStatus(ps);
                } else {
                    status = "Payment";
                }
            } else {
                status = formatSentenceStatus(status);
            }
            binding.orderStatusChip.setText(status);

            int bgRes = R.drawable.bg_chip_gray;
            int textColorRes = R.color.md_theme_onSurfaceVariant;

            String statusLower = status.toLowerCase(Locale.ROOT);
            switch (statusLower) {
                case "placed":
                case "pending":
                    bgRes = R.drawable.bg_chip_blue;
                    textColorRes = R.color.md_theme_onInfoContainer;
                    break;
                case "shipped":
                case "processing":
                case "utr submitted":
                case "payment under review":
                    bgRes = R.drawable.bg_chip_orange;
                    textColorRes = R.color.md_theme_onWarningContainer;
                    break;
                case "delivered":
                case "completed":
                case "reconciled":
                    bgRes = R.drawable.bg_chip_green;
                    textColorRes = R.color.md_theme_onTertiaryContainer;
                    break;
                case "cancelled":
                case "failed":
                case "rejected":
                case "disputed":
                case "expired":
                case "cancelled by buyer":
                    bgRes = R.drawable.bg_chip_red;
                    textColorRes = R.color.md_theme_onErrorContainer;
                    break;
            }

            binding.orderStatusChip.setBackgroundResource(bgRes);
            binding.orderStatusChip.setTextColor(ContextCompat.getColor(context, textColorRes));

            String paymentStatus = order.getResolvedPaymentStatus();
            binding.paymentStatusChip.setText(formatPaymentStatusLabel(paymentStatus));
            applyPaymentStatusChip(context, paymentStatus);

            fetchCustomerName(order.getUserId(), db);

            binding.getRoot().setOnClickListener(v -> {
                if (listener != null) {
                    listener.onOrderClick(order);
                }
            });
        }

        private String formatSentenceStatus(String raw) {
            String cleaned = raw.trim().replace('_', ' ').toLowerCase(Locale.ROOT);
            if (cleaned.isEmpty()) {
                return "";
            }
            return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
        }

        private String formatPaymentStatusLabel(String status) {
            if (status == null || status.trim().isEmpty()) {
                return "Payment N/A";
            }
            return formatSentenceStatus(status);
        }

        private void applyPaymentStatusChip(Context context, String status) {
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

            binding.paymentStatusChip.setBackgroundResource(bgRes);
            binding.paymentStatusChip.setTextColor(ContextCompat.getColor(context, textColorRes));
        }

        private void fetchCustomerName(String userId, FirebaseFirestore db) {
            Context context = binding.getRoot().getContext();
            if (userId == null || userId.isEmpty()) {
                binding.customerNameText.setTag(null);
                binding.customerNameText.setText(R.string.order_customer_unknown);
                return;
            }

            binding.customerNameText.setTag(userId);
            String cached = customerNameCache.get(userId);
            if (cached != null) {
                binding.customerNameText.setText(cached);
                return;
            }

            String shortId = userId.length() > 8 ? userId.substring(0, 8) : userId;
            String defaultCustomerLabel = context.getString(R.string.order_customer_short_id_format, shortId);
            binding.customerNameText.setText(defaultCustomerLabel);

            db.collection("users").document(userId).get()
                    .addOnSuccessListener(documentSnapshot -> {
                        if (getBindingAdapterPosition() == RecyclerView.NO_POSITION) return;
                        if (!userId.equals(binding.customerNameText.getTag())) return;
                        String resolved = defaultCustomerLabel;
                        if (documentSnapshot.exists()) {
                            String name = documentSnapshot.getString("displayName");
                            if (name != null && !name.trim().isEmpty()) {
                                resolved = name.trim();
                            }
                        }
                        customerNameCache.put(userId, resolved);
                        binding.customerNameText.setText(resolved);
                    })
                    .addOnFailureListener(e -> {
                        if (getBindingAdapterPosition() == RecyclerView.NO_POSITION) return;
                        if (!userId.equals(binding.customerNameText.getTag())) return;
                        Log.w(TAG, "Failed to fetch user name for ID: " + userId, e);
                        binding.customerNameText.setText(defaultCustomerLabel);
                    });
        }
    }
}
