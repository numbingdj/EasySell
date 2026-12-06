package com.easysell;

import android.content.Context;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.FirebaseFirestore;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.OrderViewHolder> {

    private static final String TAG = "OrderAdapter";
    private final List<Order> orderList;
    private final OnOrderClickListener listener;
    private final FirebaseFirestore db;
    private final SimpleDateFormat dateFormat;

    /**
     * Interface for handling clicks on an order item.
     */
    public interface OnOrderClickListener {
        void onOrderClick(Order order);
    }

    public OrderAdapter(List<Order> orderList, OnOrderClickListener listener) {
        this.orderList = orderList;
        this.listener = listener;
        this.db = FirebaseFirestore.getInstance();
        // Updated format to show time as well (e.g., Oct 26, 10:30 AM)
        this.dateFormat = new SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault());
        this.dateFormat.setTimeZone(TimeZone.getDefault());
    }

    @NonNull
    @Override
    public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Inflate the NEW professional card layout
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order, parent, false);
        return new OrderViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
        Order order = orderList.get(position);
        holder.bind(order, listener, db, dateFormat);
    }

    @Override
    public int getItemCount() {
        return orderList.size();
    }

    // --- ViewHolder Class ---
    static class OrderViewHolder extends RecyclerView.ViewHolder {
        private static final java.util.Map<String, String> customerNameCache =
                new java.util.concurrent.ConcurrentHashMap<>();

        TextView orderIdText;
        TextView orderDateText;
        TextView customerNameText;
        TextView orderTotalText;
        TextView orderStatusChip; // Changed from Chip to TextView for custom background support
        TextView paymentStatusChip;

        public OrderViewHolder(@NonNull View itemView) {
            super(itemView);
            // Map to IDs in the new item_order.xml
            orderIdText = itemView.findViewById(R.id.order_id_text);
            orderDateText = itemView.findViewById(R.id.order_date_text);
            customerNameText = itemView.findViewById(R.id.customer_name_text);
            orderTotalText = itemView.findViewById(R.id.order_total_text);
            orderStatusChip = itemView.findViewById(R.id.order_status_chip);
            paymentStatusChip = itemView.findViewById(R.id.payment_status_chip);
        }

        public void bind(final Order order, final OnOrderClickListener listener, FirebaseFirestore db, SimpleDateFormat dateFormat) {
            Context context = itemView.getContext();

            // 1. Set ID (Formatted to look professional, e.g., #ORD-1234ABCD)
            String rawId = order.getId();
            String displayId = (rawId != null && rawId.length() > 8)
                    ? rawId.substring(0, 8).toUpperCase()
                    : (rawId != null ? rawId : "UNKNOWN");
            orderIdText.setText("#ORD-" + displayId);

            // 1. Set Date — use resolved date that handles both catalogue and payment order timestamps
            java.util.Date resolvedDate = order.getResolvedDate();
            if (resolvedDate != null) {
                orderDateText.setText(dateFormat.format(resolvedDate));
            } else {
                orderDateText.setText("Date N/A");
            }

            // 2. Set Total Amount with Symbol — use resolved amount that covers payment orders too
            double displayAmount = order.getResolvedPayableAmount();
            if (displayAmount <= 0d) {
                displayAmount = order.getTotalAmount();
            }
            NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
            orderTotalText.setText(currencyFormat.format(displayAmount));

            // 4. Set Status Chip — For payment orders, status may be null; fall back to paymentStatus
            String status = order.getStatus();
            if (status == null || status.trim().isEmpty()) {
                // Payment orders don't have a catalogue status — use paymentStatus as display
                String ps = order.getResolvedPaymentStatus();
                if (ps != null && !ps.trim().isEmpty()) {
                    status = ps.trim().toUpperCase(Locale.ROOT).replace('_', ' ');
                } else {
                    status = "Payment";
                }
            }
            orderStatusChip.setText(status);

            int bgRes = R.drawable.bg_chip_gray; // Default background
            int textColorRes = R.color.md_theme_onSurfaceVariant; // Default text color

            String statusLower = status.toLowerCase(Locale.ROOT);
            switch (statusLower) {
                case "placed":
                case "pending":
                    bgRes = R.drawable.bg_chip_blue;
                    textColorRes = R.color.md_theme_onInfoContainer;
                    break;
                case "shipped":
                case "processing":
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
                case "utr submitted":
                case "payment under review":
                    bgRes = R.drawable.bg_chip_orange;
                    textColorRes = R.color.md_theme_onWarningContainer;
                    break;
            }

            // Apply the custom background and text color
            orderStatusChip.setBackgroundResource(bgRes);
            orderStatusChip.setTextColor(ContextCompat.getColor(context, textColorRes));

            // 5. Set Payment Status Chip
            String paymentStatus = order.getResolvedPaymentStatus();
            paymentStatusChip.setText(formatPaymentStatusLabel(paymentStatus));
            applyPaymentStatusChip(context, paymentStatusChip, paymentStatus);

            // 6. Fetch Customer Name
            fetchCustomerName(order.getUserId(), db);

            // 7. Click Listener
            itemView.setOnClickListener(v -> listener.onOrderClick(order));
        }

        private String formatPaymentStatusLabel(String status) {
            if (status == null || status.trim().isEmpty()) {
                return "PAYMENT N/A";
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

        private void fetchCustomerName(String userId, FirebaseFirestore db) {
            if (userId == null || userId.isEmpty()) {
                customerNameText.setTag(null);
                customerNameText.setText("Unknown Customer");
                return;
            }

            customerNameText.setTag(userId);
            String cached = customerNameCache.get(userId);
            if (cached != null) {
                customerNameText.setText(cached);
                return;
            }

            String shortId = userId.length() > 8 ? userId.substring(0, 8) : userId;
            customerNameText.setText("Customer #" + shortId);

            db.collection("users").document(userId).get()
                    .addOnSuccessListener(documentSnapshot -> {
                        if (getBindingAdapterPosition() == RecyclerView.NO_POSITION) return;
                        if (!userId.equals(customerNameText.getTag())) return;
                        String resolved = "Customer #" + shortId;
                        if (documentSnapshot.exists()) {
                            String name = documentSnapshot.getString("displayName");
                            if (name != null && !name.trim().isEmpty()) {
                                resolved = name.trim();
                            }
                        }
                        customerNameCache.put(userId, resolved);
                        customerNameText.setText(resolved);
                    })
                    .addOnFailureListener(e -> {
                        if (getBindingAdapterPosition() == RecyclerView.NO_POSITION) return;
                        if (!userId.equals(customerNameText.getTag())) return;
                        Log.w(TAG, "Failed to fetch user name for ID: " + userId, e);
                        customerNameText.setText("Customer #" + shortId);
                    });
        }
    }
}