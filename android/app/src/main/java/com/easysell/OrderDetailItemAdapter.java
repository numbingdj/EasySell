package com.easysell;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ItemOrderProductBinding;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class OrderDetailItemAdapter extends ListAdapter<OrderItem, OrderDetailItemAdapter.ViewHolder> {

    private static final DiffUtil.ItemCallback<OrderItem> DIFF_CALLBACK = new DiffUtil.ItemCallback<OrderItem>() {
        @Override
        public boolean areItemsTheSame(@NonNull OrderItem oldItem, @NonNull OrderItem newItem) {
            String oldKey = buildKey(oldItem);
            String newKey = buildKey(newItem);
            return Objects.equals(oldKey, newKey);
        }

        @Override
        public boolean areContentsTheSame(@NonNull OrderItem oldItem, @NonNull OrderItem newItem) {
            double oldTotal = oldItem.getPriceDetails() != null ? oldItem.getPriceDetails().getLineItemTotal() : 0d;
            double newTotal = newItem.getPriceDetails() != null ? newItem.getPriceDetails().getLineItemTotal() : 0d;
            return oldItem.getQuantity() == newItem.getQuantity()
                    && Double.compare(oldTotal, newTotal) == 0
                    && Objects.equals(oldItem.getTitle(), newItem.getTitle())
                    && Objects.equals(oldItem.getImageUrl(), newItem.getImageUrl());
        }

        private String buildKey(OrderItem item) {
            String productId = item.getProductId() != null ? item.getProductId() : "";
            String title = item.getTitle() != null ? item.getTitle() : "";
            String variant = (item.getVariant() != null && item.getVariant().getOptions() != null)
                    ? item.getVariant().getOptions().toString()
                    : "";
            return productId + "|" + title + "|" + variant;
        }
    };

    public OrderDetailItemAdapter(List<OrderItem> items) {
        super(DIFF_CALLBACK);
        if (items != null) {
            submitList(new ArrayList<>(items));
        }
    }

    public void updateItems(List<OrderItem> newItems) {
        submitList(newItems == null ? null : new ArrayList<>(newItems));
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOrderProductBinding binding = ItemOrderProductBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemOrderProductBinding binding;

        ViewHolder(@NonNull ItemOrderProductBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(OrderItem item) {
            if (item == null) {
                return;
            }
            Context context = binding.getRoot().getContext();
            NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

            String title = "Unknown Product";
            if (item.getTitle() != null && !item.getTitle().isEmpty()) {
                title = item.getTitle();
            } else if (item.getProductSnapshot() != null && item.getProductSnapshot().getTitle() != null) {
                title = item.getProductSnapshot().getTitle();
            }
            binding.textProductTitle.setText(title);

            StringBuilder variantBuilder = new StringBuilder();
            if (item.getVariant() != null && item.getVariant().getOptions() != null) {
                for (Map.Entry<String, String> entry : item.getVariant().getOptions().entrySet()) {
                    if (variantBuilder.length() > 0) variantBuilder.append(", ");
                    variantBuilder.append(entry.getKey()).append(": ").append(entry.getValue());
                }
            }

            if (variantBuilder.length() > 0) {
                binding.rowVariant.setVisibility(View.VISIBLE);
                binding.textVariantValue.setText(variantBuilder.toString());
            } else {
                binding.rowVariant.setVisibility(View.GONE);
            }

            OrderItem.PriceDetails price = item.getPriceDetails();
            if (price != null) {
                double base = price.getBaseUnitPrice();
                double unitTax = 0;
                if (item.getQuantity() > 0) {
                    unitTax = price.getLineItemTax() / item.getQuantity();
                }

                String breakdown = currencyFormat.format(base);
                if (unitTax > 0) {
                    breakdown += " + " + currencyFormat.format(unitTax) + " (Tax)";
                }
                binding.textPriceBreakdown.setText(breakdown);
                binding.textLineTotal.setText(currencyFormat.format(price.getLineItemTotal()));
            } else {
                binding.textPriceBreakdown.setText("-");
                binding.textLineTotal.setText(currencyFormat.format(0));
            }

            String priceUnit = (item.getProductSnapshot() != null && item.getProductSnapshot().getPriceUnit() != null)
                    ? item.getProductSnapshot().getPriceUnit() : "Units";
            binding.textQuantityValue.setText(
                    context.getString(R.string.order_item_qty_unit_format, item.getQuantity(), priceUnit)
            );

            if (item.getImageUrl() != null && !item.getImageUrl().isEmpty()) {
                Glide.with(context)
                        .load(item.getImageUrl())
                        .centerCrop()
                        .placeholder(R.drawable.ic_image_placeholder)
                        .error(R.drawable.ic_image_placeholder)
                        .into(binding.imgProduct);
            } else {
                binding.imgProduct.setImageResource(R.drawable.ic_image_placeholder);
            }
        }
    }
}
