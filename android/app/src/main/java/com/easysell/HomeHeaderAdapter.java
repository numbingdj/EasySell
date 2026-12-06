package com.easysell;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemHomeHeaderBinding;
import com.google.android.material.color.MaterialColors;

import java.util.Objects;

public class HomeHeaderAdapter extends RecyclerView.Adapter<HomeHeaderAdapter.HeaderViewHolder> {

    public interface OnHeaderActionListener {
        void onCategoriesCardClick();

        void onOrdersCardClick();

        void onRequestsCardClick();

        void onAnalyticsCardClick();

        void onPaymentAdminCardClick();

        void onRewardClaimsCardClick();

        void onShareStoreBannerClick();

        void onCopyStoreLinkClick();

        void onResetFilterClick();
    }

    private final OnHeaderActionListener listener;

    private String categoriesCountText = "0";
    private String ordersCountText = "0";
    private String requestsCountText = "0";
    private int pendingRequestsCount = 0;
    private String storeHandle = "";
    private String categoriesSubtitle = "";
    private boolean showResetFilter = false;

    public HomeHeaderAdapter(@NonNull OnHeaderActionListener listener) {
        this.listener = listener;
    }

    public void setCategoriesCount(int count) {
        String updated = String.valueOf(count);
        if (!Objects.equals(categoriesCountText, updated)) {
            categoriesCountText = updated;
            notifyItemChanged(0);
        }
    }

    public void setOrdersCountText(@NonNull String text) {
        if (!Objects.equals(ordersCountText, text)) {
            ordersCountText = text;
            notifyItemChanged(0);
        }
    }

    public void setRequestsCount(@NonNull String text, int pendingCount) {
        if (!Objects.equals(requestsCountText, text) || pendingRequestsCount != pendingCount) {
            requestsCountText = text;
            pendingRequestsCount = pendingCount;
            notifyItemChanged(0);
        }
    }

    public void setStoreHandle(String handle) {
        String normalized = handle == null ? "" : handle.trim();
        if (!Objects.equals(storeHandle, normalized)) {
            storeHandle = normalized;
            notifyItemChanged(0);
        }
    }

    public void setCategoriesHeaderState(@NonNull String subtitle, boolean showReset) {
        if (!Objects.equals(categoriesSubtitle, subtitle) || showResetFilter != showReset) {
            categoriesSubtitle = subtitle;
            showResetFilter = showReset;
            notifyItemChanged(0);
        }
    }

    @NonNull
    @Override
    public HeaderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemHomeHeaderBinding binding = ItemHomeHeaderBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new HeaderViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull HeaderViewHolder holder, int position) {
        holder.bind(
                categoriesCountText,
                ordersCountText,
                requestsCountText,
                pendingRequestsCount,
                storeHandle,
                categoriesSubtitle,
                showResetFilter,
                listener
        );
    }

    @Override
    public int getItemCount() {
        return 1;
    }

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final ItemHomeHeaderBinding binding;

        HeaderViewHolder(@NonNull ItemHomeHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(
                String categoriesCountText,
                String ordersCountText,
                String requestsCountText,
                int pendingRequestsCount,
                String storeHandle,
                String categoriesSubtitle,
                boolean showResetFilter,
                OnHeaderActionListener listener
        ) {
            Context context = binding.getRoot().getContext();

            binding.totalCategoriesText.setText(categoriesCountText);
            binding.totalOrdersText.setText(ordersCountText);
            binding.totalRequestsText.setText(requestsCountText);

            if (pendingRequestsCount > 0) {
                int secondaryContainer = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSecondaryContainer,
                        ContextCompat.getColor(context, R.color.md_theme_secondaryContainer)
                );
                int onSecondaryContainer = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorOnSecondaryContainer,
                        ContextCompat.getColor(context, R.color.md_theme_onSecondaryContainer)
                );
                int secondary = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSecondary,
                        ContextCompat.getColor(context, R.color.md_theme_secondary)
                );
                int surfaceLowest = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSurfaceContainerLowest,
                        ContextCompat.getColor(context, R.color.md_theme_surfaceContainerLowest)
                );

                binding.requestsCard.setCardBackgroundColor(secondaryContainer);
                binding.requestsCard.setStrokeColor(secondary);
                binding.totalRequestsText.setTextColor(onSecondaryContainer);
                binding.requestsLabelText.setTextColor(onSecondaryContainer);
                binding.requestsIcon.setImageTintList(ColorStateList.valueOf(onSecondaryContainer));
                binding.requestsIconContainer.setBackgroundTintList(ColorStateList.valueOf(surfaceLowest));
            } else {
                int surfaceLowest = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSurfaceContainerLowest,
                        ContextCompat.getColor(context, R.color.md_theme_surfaceContainerLowest)
                );
                int outlineVariant = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorOutlineVariant,
                        ContextCompat.getColor(context, R.color.md_theme_outlineVariant)
                );
                int onSurface = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorOnSurface,
                        ContextCompat.getColor(context, R.color.md_theme_onSurface)
                );
                int onSurfaceVariant = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorOnSurfaceVariant,
                        ContextCompat.getColor(context, R.color.md_theme_onSurfaceVariant)
                );
                int secondary = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSecondary,
                        ContextCompat.getColor(context, R.color.md_theme_secondary)
                );

                binding.requestsCard.setCardBackgroundColor(surfaceLowest);
                binding.requestsCard.setStrokeColor(outlineVariant);
                binding.totalRequestsText.setTextColor(onSurface);
                binding.requestsLabelText.setTextColor(onSurfaceVariant);
                binding.requestsIcon.setImageTintList(ColorStateList.valueOf(secondary));
                binding.requestsIconContainer.setBackgroundTintList(null);
            }

            if (storeHandle == null || storeHandle.isEmpty()) {
                binding.shareStoreUrl.setText(R.string.home_store_url_unconfigured);
            } else {
                binding.shareStoreUrl.setText(storeHandle + "." + BuildConfig.STOREFRONT_BASE_DOMAIN);
            }

            binding.categoriesSubtitle.setText(categoriesSubtitle);
            binding.resetFilterButton.setVisibility(showResetFilter ? View.VISIBLE : View.GONE);

            binding.categoriesCard.setOnClickListener(v -> listener.onCategoriesCardClick());
            binding.ordersCard.setOnClickListener(v -> listener.onOrdersCardClick());
            binding.requestsCard.setOnClickListener(v -> listener.onRequestsCardClick());

            binding.analyticsCard.setOnClickListener(v -> listener.onAnalyticsCardClick());
            binding.paymentAdminCard.setOnClickListener(v -> listener.onPaymentAdminCardClick());
            binding.rewardClaimsCard.setOnClickListener(v -> listener.onRewardClaimsCardClick());

            binding.shareStoreBanner.setOnClickListener(v -> listener.onShareStoreBannerClick());
            binding.copyStoreLinkButton.setOnClickListener(v -> listener.onCopyStoreLinkClick());
            binding.resetFilterButton.setOnClickListener(v -> listener.onResetFilterClick());
        }
    }
}
