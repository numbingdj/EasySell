package com.easysell;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemHomeHeaderBinding;
import com.easysell.utils.MotionHelper;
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
        private Boolean lastPendingActive;
        private ValueAnimator bgAnimator;
        private ValueAnimator strokeAnimator;

        HeaderViewHolder(@NonNull ItemHomeHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(
                    binding.categoriesCard,
                    binding.ordersCard,
                    binding.requestsCard,
                    binding.analyticsCard,
                    binding.paymentAdminCard,
                    binding.rewardClaimsCard,
                    binding.shareStoreBanner,
                    binding.attentionBannerCard,
                    binding.copyStoreLinkButton
            );
        }

        private void setNumericOrFallback(android.widget.TextView target, String text) {
            if (text != null && text.matches("\\d+")) {
                MotionHelper.animateIntCount(target, Integer.parseInt(text));
            } else {
                target.setText(text);
            }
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

            setNumericOrFallback(binding.totalCategoriesText, categoriesCountText);
            setNumericOrFallback(binding.totalOrdersText, ordersCountText);
            setNumericOrFallback(binding.totalRequestsText, requestsCountText);

            boolean isPendingActive = pendingRequestsCount > 0;
            int targetBg;

            if (isPendingActive) {
                binding.attentionBannerCard.setVisibility(View.VISIBLE);
                binding.attentionTitleText.setText(
                        pendingRequestsCount == 1
                                ? context.getString(R.string.home_attention_requests_single)
                                : context.getString(R.string.home_attention_requests_plural, pendingRequestsCount)
                );
                binding.attentionBannerCard.setOnClickListener(v -> {
                    MotionHelper.hapticTap(v);
                    listener.onRequestsCardClick();
                });

                targetBg = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSecondaryContainer,
                        ContextCompat.getColor(context, R.color.md_theme_secondaryContainer)
                );
                int onSecondaryContainer = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorOnSecondaryContainer,
                        ContextCompat.getColor(context, R.color.md_theme_onSecondaryContainer)
                );
                int surfaceLowest = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSurfaceContainerLowest,
                        ContextCompat.getColor(context, R.color.md_theme_surfaceContainerLowest)
                );

                binding.totalRequestsText.setTextColor(onSecondaryContainer);
                binding.requestsLabelText.setTextColor(onSecondaryContainer);
                binding.requestsIcon.setImageTintList(ColorStateList.valueOf(onSecondaryContainer));
                binding.requestsIconContainer.setBackgroundTintList(ColorStateList.valueOf(surfaceLowest));
            } else {
                binding.attentionBannerCard.setVisibility(View.GONE);
                targetBg = MaterialColors.getColor(
                        binding.requestsCard,
                        com.google.android.material.R.attr.colorSurfaceContainerLowest,
                        ContextCompat.getColor(context, R.color.md_theme_surfaceContainerLowest)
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

                binding.totalRequestsText.setTextColor(onSurface);
                binding.requestsLabelText.setTextColor(onSurfaceVariant);
                binding.requestsIcon.setImageTintList(ColorStateList.valueOf(secondary));
                binding.requestsIconContainer.setBackgroundTintList(null);
            }

            if (bgAnimator != null) {
                bgAnimator.cancel();
                bgAnimator = null;
            }
            if (strokeAnimator != null) {
                strokeAnimator.cancel();
                strokeAnimator = null;
            }

            if (lastPendingActive != null
                    && lastPendingActive != isPendingActive
                    && MotionHelper.areAnimationsEnabled(context)) {
                int currentBg = binding.requestsCard.getBackground() instanceof android.graphics.drawable.ColorDrawable
                        ? ((android.graphics.drawable.ColorDrawable) binding.requestsCard.getBackground()).getColor()
                        : ContextCompat.getColor(context, R.color.md_theme_surfaceContainerLowest);
                bgAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), currentBg, targetBg);
                bgAnimator.setDuration(200);
                bgAnimator.addUpdateListener(anim ->
                        binding.requestsCard.setBackgroundColor((int) anim.getAnimatedValue()));
                bgAnimator.start();
            } else {
                binding.requestsCard.setBackgroundColor(targetBg);
            }
            lastPendingActive = isPendingActive;

            if (storeHandle == null || storeHandle.isEmpty()) {
                binding.shareStoreUrl.setText(R.string.home_store_url_unconfigured);
            } else {
                binding.shareStoreUrl.setText(binding.getRoot().getContext().getString(
                        R.string.home_store_host_format, storeHandle, BuildConfig.STOREFRONT_BASE_DOMAIN
                ));
            }

            binding.categoriesSubtitle.setText(categoriesSubtitle);
            if (showResetFilter) {
                MotionHelper.crossfade(binding.resetFilterButton, null);
            } else {
                MotionHelper.crossfade(null, binding.resetFilterButton);
            }

            binding.categoriesCard.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onCategoriesCardClick();
            });
            binding.ordersCard.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onOrdersCardClick();
            });
            binding.requestsCard.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onRequestsCardClick();
            });

            binding.analyticsCard.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onAnalyticsCardClick();
            });
            binding.paymentAdminCard.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onPaymentAdminCardClick();
            });
            binding.rewardClaimsCard.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onRewardClaimsCardClick();
            });

            binding.shareStoreBanner.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onShareStoreBannerClick();
            });
            binding.copyStoreLinkButton.setOnClickListener(v -> {
                MotionHelper.animateConfirmPop(v);
                if (storeHandle != null && !storeHandle.isEmpty()) {
                    binding.copyStoreLinkButton.setIconResource(R.drawable.ic_check);
                    binding.copyStoreLinkButton.postDelayed(() ->
                            binding.copyStoreLinkButton.setIconResource(R.drawable.ic_content_copy), 1400);
                }
                listener.onCopyStoreLinkClick();
            });
            binding.resetFilterButton.setOnClickListener(v -> {
                MotionHelper.hapticTap(v);
                listener.onResetFilterClick();
            });
        }
    }
}
