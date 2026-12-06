package com.easysell;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.easysell.databinding.ItemHomeEmptyBinding;
import com.easysell.utils.MotionHelper;

public class HomeEmptyAdapter extends RecyclerView.Adapter<HomeEmptyAdapter.EmptyViewHolder> {

    public interface OnEmptyActionListener {
        void onNewCategoryClick();

        void onResetFilterClick();
    }

    private final OnEmptyActionListener listener;
    private boolean visible = false;
    private boolean filteredEmpty = false;

    public HomeEmptyAdapter(@NonNull OnEmptyActionListener listener) {
        this.listener = listener;
    }

    public void updateState(boolean shouldShow, boolean isFilteredEmpty) {
        boolean wasVisible = this.visible;
        boolean wasFiltered = this.filteredEmpty;
        this.visible = shouldShow;
        this.filteredEmpty = isFilteredEmpty;

        if (!wasVisible && shouldShow) {
            notifyItemInserted(0);
        } else if (wasVisible && !shouldShow) {
            notifyItemRemoved(0);
        } else if (wasVisible && wasFiltered != isFilteredEmpty) {
            notifyItemChanged(0);
        }
    }

    @NonNull
    @Override
    public EmptyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemHomeEmptyBinding binding = ItemHomeEmptyBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new EmptyViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull EmptyViewHolder holder, int position) {
        holder.bind(filteredEmpty, listener);
    }

    @Override
    public int getItemCount() {
        return visible ? 1 : 0;
    }

    static class EmptyViewHolder extends RecyclerView.ViewHolder {
        private final ItemHomeEmptyBinding binding;

        EmptyViewHolder(@NonNull ItemHomeEmptyBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            MotionHelper.applyPressFeedback(binding.emptyActionButton);
        }

        void bind(boolean isFilteredEmpty, OnEmptyActionListener listener) {
            if (isFilteredEmpty) {
                binding.emptyIcon.setImageResource(R.drawable.ic_search);
                binding.emptyTitleText.setText(R.string.home_empty_filtered_title);
                binding.emptySubtitleText.setText(R.string.home_empty_filtered_subtitle);
                binding.emptyActionButton.setText(R.string.home_empty_reset_action);
                binding.emptyActionButton.setOnClickListener(v -> listener.onResetFilterClick());
            } else {
                binding.emptyIcon.setImageResource(R.drawable.ic_folder_open);
                binding.emptyTitleText.setText(R.string.home_empty_title);
                binding.emptySubtitleText.setText(R.string.home_empty_subtitle);
                binding.emptyActionButton.setText(R.string.home_new_category);
                binding.emptyActionButton.setOnClickListener(v -> listener.onNewCategoryClick());
            }
        }
    }
}
