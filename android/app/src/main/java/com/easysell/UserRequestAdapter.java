package com.easysell;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ItemUserRequestBinding;
import com.easysell.utils.MotionHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class UserRequestAdapter extends ListAdapter<UserRequest, UserRequestAdapter.ViewHolder> {

    private final OnRequestActionListener listener;
    private String currentTabStatus = "pending";

    public interface OnRequestActionListener {
        void onApprove(UserRequest request);

        void onReject(UserRequest request);
    }

    private static final DiffUtil.ItemCallback<UserRequest> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<UserRequest>() {
                @Override
                public boolean areItemsTheSame(@NonNull UserRequest oldItem, @NonNull UserRequest newItem) {
                    if (oldItem.getUid() != null && newItem.getUid() != null) {
                        return oldItem.getUid().equals(newItem.getUid());
                    }
                    return Objects.equals(oldItem.getEmail(), newItem.getEmail())
                            && Objects.equals(oldItem.getStoreHandle(), newItem.getStoreHandle());
                }

                @Override
                public boolean areContentsTheSame(@NonNull UserRequest oldItem, @NonNull UserRequest newItem) {
                    return Objects.equals(oldItem.getDisplayName(), newItem.getDisplayName())
                            && Objects.equals(oldItem.getEmail(), newItem.getEmail())
                            && Objects.equals(oldItem.getPhoneNumber(), newItem.getPhoneNumber())
                            && Objects.equals(oldItem.getGstPan(), newItem.getGstPan())
                            && Objects.equals(oldItem.getBusinessName(), newItem.getBusinessName())
                            && Objects.equals(oldItem.getAddress(), newItem.getAddress())
                            && Objects.equals(oldItem.getCardPhotoUrl(), newItem.getCardPhotoUrl())
                            && Objects.equals(oldItem.getStatus(), newItem.getStatus())
                            && Objects.equals(oldItem.getCreatedAt(), newItem.getCreatedAt());
                }
            };

    public UserRequestAdapter(List<UserRequest> requests, OnRequestActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
        if (requests != null && !requests.isEmpty()) {
            submitList(new ArrayList<>(requests));
        }
    }

    public void updateList(List<UserRequest> newRequests, String status) {
        this.currentTabStatus = status != null ? status : "pending";
        submitList(newRequests != null ? new ArrayList<>(newRequests) : new ArrayList<>());
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemUserRequestBinding binding = ItemUserRequestBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        UserRequest request = getItem(position);
        holder.bind(request, listener, currentTabStatus);
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemUserRequestBinding binding;

        public ViewHolder(@NonNull ItemUserRequestBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(binding.btnPrimaryAction, binding.btnSecondaryAction);
        }

        public void bind(UserRequest request, OnRequestActionListener listener, String currentStatus) {
            Context context = itemView.getContext();
            String na = context.getString(R.string.requests_na);

            // --- DATA BINDING ---
            binding.textUserName.setText(
                    request.getDisplayName() != null
                            ? request.getDisplayName()
                            : context.getString(R.string.requests_unknown_user)
            );
            binding.textUserType.setText(R.string.requests_badge_buyer);
            binding.textEmail.setText(request.getEmail() != null ? request.getEmail() : na);
            binding.textPhone.setText(request.getPhoneNumber() != null ? request.getPhoneNumber() : na);
            binding.textGst.setText(request.getGstPan() != null ? request.getGstPan() : na);

            // --- OPTIONAL BUSINESS FIELDS ---
            if (request.getBusinessName() != null && !request.getBusinessName().isEmpty()) {
                binding.layoutBusinessName.setVisibility(View.VISIBLE);
                binding.textBusinessName.setText(request.getBusinessName());
            } else {
                binding.layoutBusinessName.setVisibility(View.GONE);
            }

            if (request.getAddress() != null && !request.getAddress().isEmpty()) {
                binding.layoutAddress.setVisibility(View.VISIBLE);
                binding.textAddress.setText(request.getAddress());
            } else {
                binding.layoutAddress.setVisibility(View.GONE);
            }

            if (request.getCardPhotoUrl() != null && !request.getCardPhotoUrl().isEmpty()) {
                binding.imgCardPhoto.setVisibility(View.VISIBLE);
                Glide.with(context)
                        .load(request.getCardPhotoUrl())
                        .placeholder(R.drawable.ic_image_placeholder)
                        .into(binding.imgCardPhoto);
                binding.imgCardPhoto.setOnClickListener(v -> {
                    Intent intent = new Intent(context, FullScreenImageActivity.class);
                    intent.putExtra(FullScreenImageActivity.EXTRA_IMAGE_URL, request.getCardPhotoUrl());
                    if (context instanceof android.app.Activity) {
                        com.easysell.utils.MotionHelper.startSharedImageTransition(
                                (android.app.Activity) context,
                                intent,
                                binding.imgCardPhoto,
                                binding.imgCardPhoto.getTransitionName()
                        );
                    } else {
                        context.startActivity(intent);
                    }
                });
            } else {
                binding.imgCardPhoto.setVisibility(View.GONE);
                binding.imgCardPhoto.setOnClickListener(null);
            }

            if (request.getCreatedAt() != null) {
                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd", Locale.getDefault());
                binding.textRequestDate.setText(sdf.format(request.getCreatedAt()));
            } else {
                binding.textRequestDate.setText(na);
            }

            // --- BUTTON LOGIC BASED ON STATUS ---
            if ("pending".equals(currentStatus)) {
                // View: PENDING -> Show Approve (Primary) & Reject (Secondary)
                binding.btnPrimaryAction.setVisibility(View.VISIBLE);
                binding.btnSecondaryAction.setVisibility(View.VISIBLE);

                binding.btnPrimaryAction.setText(R.string.requests_action_approve);
                binding.btnSecondaryAction.setText(R.string.requests_action_reject);

                binding.btnPrimaryAction.setOnClickListener(v -> listener.onApprove(request));
                binding.btnSecondaryAction.setOnClickListener(v -> listener.onReject(request));

            } else if ("approved".equals(currentStatus)) {
                // View: APPROVED -> Show Revoke (Secondary). Hide Primary.
                binding.btnPrimaryAction.setVisibility(View.GONE);
                binding.btnSecondaryAction.setVisibility(View.VISIBLE);

                binding.btnSecondaryAction.setText(R.string.requests_action_revoke);

                // Clicking revoke essentially "Rejects" them back
                binding.btnSecondaryAction.setOnClickListener(v -> listener.onReject(request));

            } else if ("rejected".equals(currentStatus)) {
                // View: REJECTED -> Show Restore (Primary). Hide Secondary.
                binding.btnPrimaryAction.setVisibility(View.VISIBLE);
                binding.btnSecondaryAction.setVisibility(View.GONE);

                binding.btnPrimaryAction.setText(R.string.requests_action_restore);

                // Clicking restore "Approves" them again
                binding.btnPrimaryAction.setOnClickListener(v -> listener.onApprove(request));
            }
        }
    }
}
