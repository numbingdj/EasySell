package com.easysell;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemPaymentAdminBucketLedgerBinding;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.utils.MotionHelper;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class PaymentAdminBucketLedgerAdapter extends ListAdapter<PaymentAdminBucketLedgerAdapter.RowItem, PaymentAdminBucketLedgerAdapter.VH> {

    public interface ActionListener {
        void onOpenBucketOrders(BucketDto bucket);

        void onToggleBucketStatus(BucketDto bucket);

        void onEditBucket(BucketDto bucket);
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_BUCKET = 1;

    private static final DiffUtil.ItemCallback<RowItem> DIFF_CALLBACK = new DiffUtil.ItemCallback<RowItem>() {
        @Override
        public boolean areItemsTheSame(@NonNull RowItem o, @NonNull RowItem n) {
            if (o.type != n.type) return false;
            if (o.type == TYPE_HEADER) return Objects.equals(o.headerText, n.headerText);
            return o.bucket != null && n.bucket != null
                    && Objects.equals(o.bucket.bucketId, n.bucket.bucketId);
        }

        @Override
        public boolean areContentsTheSame(@NonNull RowItem o, @NonNull RowItem n) {
            if (o.type == TYPE_HEADER) return Objects.equals(o.headerText, n.headerText);
            if (o.bucket == null || n.bucket == null) return false;
            return Objects.equals(o.bucket.status, n.bucket.status)
                    && Objects.equals(o.bucket.vendorName, n.bucket.vendorName)
                    && Objects.equals(o.bucket.vendorUpiId, n.bucket.vendorUpiId)
                    && o.bucket.priority == n.bucket.priority
                    && Double.compare(o.bucket.limitAmount, n.bucket.limitAmount) == 0
                    && Double.compare(o.bucket.collectedAmount, n.bucket.collectedAmount) == 0
                    && Double.compare(o.bucket.reservedAmount, n.bucket.reservedAmount) == 0;
        }
    };

    private final ActionListener listener;
    private final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

    public PaymentAdminBucketLedgerAdapter(ActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void setData(List<BucketDto> buckets) {
        List<RowItem> newRows = new ArrayList<>();
        newRows.add(RowItem.header("Collection Accounts"));
        if (buckets != null && !buckets.isEmpty()) {
            for (BucketDto bucket : buckets) {
                newRows.add(RowItem.bucket(bucket));
            }
        } else {
            newRows.add(RowItem.header("No collection accounts yet"));
        }
        submitList(newRows);
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).type;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemPaymentAdminBucketLedgerBinding binding = ItemPaymentAdminBucketLedgerBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new VH(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        RowItem row = getItem(position);
        if (row == null) {
            return;
        }

        if (row.type == TYPE_HEADER) {
            h.binding.textHeaderTitle.setVisibility(View.VISIBLE);
            h.binding.textHeaderTitle.setText(row.headerText);
            h.binding.bucketCard.setVisibility(View.GONE);
            return;
        }

        h.binding.textHeaderTitle.setVisibility(View.GONE);
        h.binding.bucketCard.setVisibility(View.VISIBLE);

        BucketDto bucket = row.bucket;
        android.content.Context ctx = h.binding.getRoot().getContext();
        h.binding.textTitle.setText(ctx.getString(
                R.string.payment_bucket_title_format,
                safe(bucket != null ? bucket.vendorName : ""),
                safe(bucket != null ? bucket.bucketId : "")
        ));
        h.binding.textSubtitle.setText(ctx.getString(
                R.string.payment_bucket_subtitle_format,
                safe(bucket != null ? bucket.vendorUpiId : ""),
                ctx.getString(R.string.payment_bucket_label_priority),
                bucket != null ? bucket.priority : 0
        ));

        String currentStatus = bucket != null && bucket.status != null ? bucket.status.toUpperCase(Locale.ROOT) : "UNKNOWN";
        h.binding.textBucketStatus.setText(currentStatus);
        if ("ACTIVE".equals(currentStatus)) {
            h.binding.textBucketStatus.setBackgroundResource(R.drawable.bg_chip_green);
            h.binding.textBucketStatus.setTextColor(ContextCompat.getColor(h.binding.getRoot().getContext(), R.color.md_theme_onTertiaryContainer));
        } else if ("PAUSED".equals(currentStatus)) {
            h.binding.textBucketStatus.setBackgroundResource(R.drawable.bg_chip_orange);
            h.binding.textBucketStatus.setTextColor(ContextCompat.getColor(h.binding.getRoot().getContext(), R.color.md_theme_onWarningContainer));
        } else {
            h.binding.textBucketStatus.setBackgroundResource(R.drawable.bg_chip_gray);
            h.binding.textBucketStatus.setTextColor(ContextCompat.getColor(h.binding.getRoot().getContext(), R.color.md_theme_onSurfaceVariant));
        }

        double limit = Math.max(0d, bucket != null ? bucket.limitAmount : 0d);
        double reserved = Math.max(0d, bucket != null ? bucket.reservedAmount : 0d);
        double collected = Math.max(0d, bucket != null ? bucket.collectedAmount : 0d);

        h.binding.textLimitValue.setText(currencyFormat.format(limit));
        h.binding.textReservedValue.setText(currencyFormat.format(reserved));
        h.binding.textCollectedValue.setText(currencyFormat.format(collected));

        double used = Math.max(0d, reserved + collected);
        int utilization = limit > 0d ? (int) Math.min(100d, Math.round((used * 100d) / limit)) : 0;

        h.binding.textHealth.setText(ctx.getString(
                R.string.payment_bucket_health_format,
                Math.max(0, 100 - utilization),
                utilization
        ));
        MotionHelper.animateProgress(h.binding.progressHealth, utilization);

        int tintRes = utilization >= 90 ? R.color.md_theme_error : utilization >= 70 ? R.color.md_theme_warning : R.color.md_theme_tertiary;
        h.binding.progressHealth.setProgressTintList(ColorStateList.valueOf(
                ContextCompat.getColor(h.binding.progressHealth.getContext(), tintRes)
        ));

        h.binding.buttonEdit.setVisibility(View.VISIBLE);
        h.binding.buttonEdit.setOnClickListener(v -> {
            if (listener != null && bucket != null) {
                listener.onEditBucket(bucket);
            }
        });

        h.binding.buttonAction.setVisibility(View.VISIBLE);
        h.binding.buttonAction.setText("ACTIVE".equals(currentStatus) ? R.string.payment_action_pause : R.string.payment_action_activate);
        h.binding.buttonAction.setOnClickListener(v -> {
            if (listener != null && bucket != null) {
                listener.onToggleBucketStatus(bucket);
            }
        });

        h.binding.bucketCard.setOnClickListener(v -> {
            if (listener != null && bucket != null) {
                listener.onOpenBucketOrders(bucket);
            }
        });
    }

    private String safe(String value) {
        return value == null || value.trim().isEmpty() ? "-" : value;
    }

    static class VH extends RecyclerView.ViewHolder {
        final ItemPaymentAdminBucketLedgerBinding binding;

        VH(@NonNull ItemPaymentAdminBucketLedgerBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(binding.bucketCard);
        }
    }

    static class RowItem {
        int type;
        String headerText;
        BucketDto bucket;

        static RowItem header(String text) {
            RowItem row = new RowItem();
            row.type = TYPE_HEADER;
            row.headerText = text;
            return row;
        }

        static RowItem bucket(BucketDto value) {
            RowItem row = new RowItem();
            row.type = TYPE_BUCKET;
            row.bucket = value;
            return row;
        }
    }
}
