package com.easysell;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ItemProductBinding;
import com.easysell.databinding.ItemProductCompactBinding;
import com.easysell.utils.MotionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class ProductAdapter extends ListAdapter<Product, RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_CARD = 0;
    private static final int VIEW_TYPE_COMPACT = 1;

    private final OnProductActionClickListener listener;
    private boolean compactMode = false;

    public interface OnProductActionClickListener {
        void onEditClick(Product product);

        void onVisibilityToggleClick(Product product);

        void onDeleteClick(Product product);

        void onItemClick(Product product);
    }

    private static final DiffUtil.ItemCallback<Product> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Product>() {
                @Override
                public boolean areItemsTheSame(@NonNull Product oldItem, @NonNull Product newItem) {
                    if (oldItem.getId() == null && newItem.getId() == null) {
                        return oldItem == newItem;
                    }
                    return Objects.equals(oldItem.getId(), newItem.getId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Product oldItem, @NonNull Product newItem) {
                    return Objects.equals(oldItem.getId(), newItem.getId())
                            && Objects.equals(oldItem.getTitle(), newItem.getTitle())
                            && Double.compare(oldItem.getPrice(), newItem.getPrice()) == 0
                            && Double.compare(oldItem.getDiscountedPrice(), newItem.getDiscountedPrice()) == 0
                            && oldItem.isInStock() == newItem.isInStock()
                            && oldItem.getAvailableQuantity() == newItem.getAvailableQuantity()
                            && oldItem.isVisibleInCatalogue() == newItem.isVisibleInCatalogue()
                            && Objects.equals(getFirstImageUrl(oldItem), getFirstImageUrl(newItem));
                }
            };

    public ProductAdapter(@NonNull OnProductActionClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void setCompactMode(boolean compact) {
        this.compactMode = compact;
    }

    public boolean isCompactMode() {
        return compactMode;
    }

    @Override
    public int getItemViewType(int position) {
        return compactMode ? VIEW_TYPE_COMPACT : VIEW_TYPE_CARD;
    }

    public void submitProducts(@Nullable List<Product> products) {
        submitList(products == null ? Collections.emptyList() : new ArrayList<>(products));
    }

    @Nullable
    private static String getFirstImageUrl(@NonNull Product product) {
        if (product.getMedia() == null || product.getMedia().isEmpty()) {
            return null;
        }
        for (MediaItem item : product.getMedia()) {
            if ("image".equals(item.getType()) && item.getUrl() != null && !item.getUrl().isEmpty()) {
                return item.getUrl();
            }
        }
        return null;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_COMPACT) {
            return new CompactViewHolder(ItemProductCompactBinding.inflate(inflater, parent, false));
        }
        return new ProductViewHolder(ItemProductBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Product product = getItem(position);
        if (holder instanceof CompactViewHolder) {
            ((CompactViewHolder) holder).bind(product, listener);
        } else if (holder instanceof ProductViewHolder) {
            ((ProductViewHolder) holder).bind(product, listener);
        }
    }

    static class CompactViewHolder extends RecyclerView.ViewHolder {
        private final ItemProductCompactBinding binding;

        CompactViewHolder(@NonNull ItemProductCompactBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(
                    binding.getRoot(),
                    binding.buttonEditProduct,
                    binding.productVisibilityToggle,
                    binding.buttonDeleteProduct
            );
        }

        void bind(@NonNull final Product product, @NonNull final OnProductActionClickListener listener) {
            bindCommonProductViews(
                    itemView,
                    product,
                    listener,
                    binding.productNameTextView,
                    binding.productPriceTextView,
                    binding.productOriginalPriceTextView,
                    binding.saleBadgeTextView,
                    binding.stockDot,
                    binding.stockStatusTextView,
                    binding.visibilityBadge,
                    binding.productVisibilityToggle,
                    binding.productImageView,
                    binding.imageContainer,
                    binding.buttonEditProduct,
                    binding.buttonDeleteProduct,
                    true
            );
        }
    }

    static class ProductViewHolder extends RecyclerView.ViewHolder {
        private final ItemProductBinding binding;

        ProductViewHolder(@NonNull ItemProductBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(
                    binding.getRoot(),
                    binding.buttonEditProduct,
                    binding.productVisibilityToggle,
                    binding.buttonDeleteProduct
            );
        }

        void bind(@NonNull final Product product, @NonNull final OnProductActionClickListener listener) {
            bindCommonProductViews(
                    itemView,
                    product,
                    listener,
                    binding.productNameTextView,
                    binding.productPriceTextView,
                    binding.productOriginalPriceTextView,
                    binding.saleBadgeTextView,
                    binding.stockDot,
                    binding.stockStatusTextView,
                    binding.visibilityBadge,
                    binding.productVisibilityToggle,
                    binding.productImageView,
                    binding.imageContainer,
                    binding.buttonEditProduct,
                    binding.buttonDeleteProduct,
                    false
            );
        }
    }

    private static void bindCommonProductViews(
            @NonNull View rootView,
            @NonNull Product product,
            @NonNull OnProductActionClickListener listener,
            @NonNull android.widget.TextView nameView,
            @NonNull android.widget.TextView priceView,
            @NonNull android.widget.TextView originalPriceView,
            @NonNull View saleBadgeView,
            @NonNull View stockDot,
            @NonNull android.widget.TextView stockStatusView,
            @NonNull View visibilityBadge,
            @NonNull MaterialButton visibilityToggle,
            @NonNull ImageView imageView,
            @NonNull View imageContainer,
            @NonNull View editButton,
            @NonNull View deleteButton,
            boolean isCompact
    ) {
        Context context = rootView.getContext();
        nameView.setText(product.getTitle());

        double originalPrice = product.getPrice();
        double discountedPrice = product.getDiscountedPrice();
        boolean isOnSale = discountedPrice > 0 && discountedPrice < originalPrice;

        saleBadgeView.setVisibility(isOnSale ? View.VISIBLE : View.GONE);
        priceView.setText(context.getString(
                R.string.product_price_format,
                isOnSale ? discountedPrice : originalPrice
        ));

        if (isOnSale) {
            originalPriceView.setVisibility(View.VISIBLE);
            originalPriceView.setText(context.getString(R.string.product_price_format, originalPrice));
            originalPriceView.setPaintFlags(originalPriceView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        } else {
            originalPriceView.setVisibility(View.GONE);
            originalPriceView.setPaintFlags(originalPriceView.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
        }

        if (product.isInStock()) {
            int qty = product.getAvailableQuantity();
            if (qty >= 0) {
                stockStatusView.setText(context.getString(R.string.product_in_stock_count, qty));
            } else {
                stockStatusView.setText(R.string.product_in_stock_unlimited);
            }
            stockDot.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.md_theme_tertiary)
            ));
            stockStatusView.setTextColor(ContextCompat.getColor(context, R.color.md_theme_onSurfaceVariant));
        } else {
            stockStatusView.setText(R.string.product_out_of_stock);
            stockDot.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.md_theme_error)
            ));
            stockStatusView.setTextColor(ContextCompat.getColor(context, R.color.md_theme_error));
        }

        boolean isVisible = product.isVisibleInCatalogue();
        visibilityBadge.setVisibility(isVisible ? View.VISIBLE : View.GONE);

        if (isVisible) {
            if (!isCompact) {
                visibilityToggle.setText(R.string.product_hide);
            }
            visibilityToggle.setContentDescription(context.getString(R.string.product_hide));
            visibilityToggle.setIconResource(R.drawable.ic_visibility_off);
        } else {
            if (!isCompact) {
                visibilityToggle.setText(R.string.product_show);
            }
            visibilityToggle.setContentDescription(context.getString(R.string.product_show));
            visibilityToggle.setIconResource(R.drawable.ic_visibility);
        }

        String firstImageUrl = getFirstImageUrl(product);
        if (firstImageUrl != null) {
            imageView.setImageTintList(null);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glide.with(context)
                    .load(firstImageUrl)
                    .centerCrop()
                    .placeholder(R.color.md_theme_surfaceContainerHigh)
                    .error(R.drawable.ic_image_placeholder)
                    .into(imageView);
        } else {
            Glide.with(context).clear(imageView);
            imageView.setScaleType(ImageView.ScaleType.CENTER);
            imageView.setImageResource(R.drawable.ic_image_placeholder);
            imageView.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.md_theme_onSurfaceVariant)
            ));
        }

        editButton.setOnClickListener(v -> listener.onEditClick(product));
        visibilityToggle.setOnClickListener(v -> listener.onVisibilityToggleClick(product));
        deleteButton.setOnClickListener(v -> listener.onDeleteClick(product));
        rootView.setOnClickListener(v -> listener.onItemClick(product));
        imageContainer.setOnClickListener(v -> listener.onItemClick(product));
    }
}
