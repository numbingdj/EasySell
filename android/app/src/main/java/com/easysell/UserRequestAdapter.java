package com.easysell;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestOptions;
import com.easysell.databinding.ItemUserRequestBinding;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class UserRequestAdapter extends RecyclerView.Adapter<UserRequestAdapter.ViewHolder> {

    private List<UserRequest> requests;
    private final OnRequestActionListener listener;
    private String currentTabStatus = "pending"; // Default

    public interface OnRequestActionListener {
        void onApprove(UserRequest request);

        void onReject(UserRequest request);
    }

    public UserRequestAdapter(List<UserRequest> requests, OnRequestActionListener listener) {
        this.requests = requests;
        this.listener = listener;
    }

    public void updateList(List<UserRequest> newRequests, String status) {
        this.requests = newRequests;
        this.currentTabStatus = status;
        notifyDataSetChanged();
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
        UserRequest request = requests.get(position);
        holder.bind(request, listener, currentTabStatus);
    }

    @Override
    public int getItemCount() {
        return requests.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemUserRequestBinding binding;

        public ViewHolder(@NonNull ItemUserRequestBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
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
                        .apply(new RequestOptions().transform(new RoundedCorners(24)))
                        .into(binding.imgCardPhoto);
                binding.imgCardPhoto.setOnClickListener(v -> {
                    Intent intent = new Intent(context, FullscreenPhotoActivity.class);
                    intent.putExtra(FullscreenPhotoActivity.EXTRA_IMAGE_URL, request.getCardPhotoUrl());
                    context.startActivity(intent);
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
