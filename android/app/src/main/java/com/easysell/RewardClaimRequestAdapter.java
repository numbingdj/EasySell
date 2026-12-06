package com.easysell;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemRewardClaimRequestBinding;
import com.easysell.utils.MotionHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class RewardClaimRequestAdapter extends ListAdapter<RewardClaimRequest, RewardClaimRequestAdapter.ViewHolder> {

    private final OnRequestActionListener listener;
    private static final String[] TRANSITION_STATUSES = new String[]{"pending", "approved", "fulfilled", "rejected"};

    public interface OnRequestActionListener {
        void onChangeStatus(RewardClaimRequest request, String newStatus);
    }

    private static final DiffUtil.ItemCallback<RewardClaimRequest> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<RewardClaimRequest>() {
                @Override
                public boolean areItemsTheSame(@NonNull RewardClaimRequest oldItem, @NonNull RewardClaimRequest newItem) {
                    return Objects.equals(oldItem.getDocId(), newItem.getDocId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull RewardClaimRequest oldItem, @NonNull RewardClaimRequest newItem) {
                    return Objects.equals(oldItem.getBuyerName(), newItem.getBuyerName())
                            && Objects.equals(oldItem.getBuyerEmail(), newItem.getBuyerEmail())
                            && Objects.equals(oldItem.getRewardTitle(), newItem.getRewardTitle())
                            && Objects.equals(oldItem.getRewardType(), newItem.getRewardType())
                            && Objects.equals(oldItem.getPointsCost(), newItem.getPointsCost())
                            && Objects.equals(oldItem.getStatus(), newItem.getStatus())
                            && Objects.equals(oldItem.getCreatedAt(), newItem.getCreatedAt());
                }
            };

    public RewardClaimRequestAdapter(List<RewardClaimRequest> requests, OnRequestActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
        if (requests != null && !requests.isEmpty()) {
            submitList(new ArrayList<>(requests));
        }
    }

    public void updateList(List<RewardClaimRequest> newRequests) {
        submitList(newRequests != null ? new ArrayList<>(newRequests) : new ArrayList<>());
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRewardClaimRequestBinding binding = ItemRewardClaimRequestBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemRewardClaimRequestBinding binding;

        public ViewHolder(@NonNull ItemRewardClaimRequestBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(binding.btnPrimaryAction, binding.btnSecondaryAction);
        }

        public void bind(RewardClaimRequest request, OnRequestActionListener listener) {
            Context context = itemView.getContext();
            String na = context.getString(R.string.claim_requests_na);

            binding.textBuyerName.setText(request.getBuyerName() != null
                    ? request.getBuyerName()
                    : context.getString(R.string.claim_requests_unknown_buyer));
            binding.textBuyerEmail.setText(request.getBuyerEmail() != null ? request.getBuyerEmail() : na);
            binding.textRewardTitle.setText(request.getRewardTitle() != null
                    ? request.getRewardTitle()
                    : context.getString(R.string.claim_requests_default_reward));
            final String currentStatus = normalizeStatus(request.getStatus());

            String type = request.getRewardType() != null ? request.getRewardType() : "custom";
            if ("percent_off".equals(type)) {
                binding.textRewardType.setText(R.string.claim_requests_type_percent);
            } else if ("flat_off".equals(type)) {
                binding.textRewardType.setText(R.string.claim_requests_type_flat);
            } else if ("free_shipping".equals(type)) {
                binding.textRewardType.setText(R.string.claim_requests_type_shipping);
            } else {
                binding.textRewardType.setText(R.string.claim_requests_type_custom);
            }

            long pts = request.getPointsCost() != null ? request.getPointsCost() : 0L;
            binding.textPointsCost.setText(context.getString(R.string.claim_requests_points_format, pts));

            if (request.getCreatedAt() != null) {
                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd", Locale.getDefault());
                binding.textRequestDate.setText(sdf.format(request.getCreatedAt()));
            } else {
                binding.textRequestDate.setText(na);
            }

            binding.textClaimStatus.setText(formatStatusLabel(currentStatus));
            if ("approved".equals(currentStatus)) {
                binding.textClaimStatus.setBackgroundResource(R.drawable.bg_chip_blue);
                binding.textClaimStatus.setTextColor(ContextCompat.getColor(context, R.color.md_theme_onInfoContainer));
            } else if ("fulfilled".equals(currentStatus)) {
                binding.textClaimStatus.setBackgroundResource(R.drawable.bg_chip_green);
                binding.textClaimStatus.setTextColor(ContextCompat.getColor(context, R.color.md_theme_onTertiaryContainer));
            } else if ("rejected".equals(currentStatus)) {
                binding.textClaimStatus.setBackgroundResource(R.drawable.bg_chip_red);
                binding.textClaimStatus.setTextColor(ContextCompat.getColor(context, R.color.md_theme_onErrorContainer));
            } else if ("cancelled".equals(currentStatus)) {
                binding.textClaimStatus.setBackgroundResource(R.drawable.bg_chip_gray);
                binding.textClaimStatus.setTextColor(ContextCompat.getColor(context, R.color.md_theme_onSurfaceVariant));
            } else {
                binding.textClaimStatus.setBackgroundResource(R.drawable.bg_chip_orange);
                binding.textClaimStatus.setTextColor(ContextCompat.getColor(context, R.color.md_theme_onWarningContainer));
            }

            binding.btnPrimaryAction.setVisibility(View.VISIBLE);
            binding.btnPrimaryAction.setText(R.string.claim_requests_action_change_status);
            binding.btnSecondaryAction.setVisibility(View.GONE);
            binding.btnPrimaryAction.setOnClickListener(v -> {
                PopupMenu menu = new PopupMenu(context, binding.btnPrimaryAction);
                for (int i = 0; i < TRANSITION_STATUSES.length; i++) {
                    String statusOption = TRANSITION_STATUSES[i];
                    if (statusOption.equals(currentStatus)) continue;
                    menu.getMenu().add(0, i, i, formatStatusLabel(statusOption));
                }
                menu.setOnMenuItemClickListener(menuItem -> {
                    int idx = menuItem.getItemId();
                    if (idx >= 0 && idx < TRANSITION_STATUSES.length) {
                        listener.onChangeStatus(request, TRANSITION_STATUSES[idx]);
                        return true;
                    }
                    return false;
                });
                menu.show();
            });
        }

        private static String normalizeStatus(String status) {
            if (status == null || status.trim().isEmpty()) return "pending";
            return status.trim().toLowerCase(Locale.ROOT);
        }

        private static String formatStatusLabel(String status) {
            if (status == null || status.isEmpty()) return "Pending";
            return Character.toUpperCase(status.charAt(0)) + status.substring(1);
        }
    }
}
