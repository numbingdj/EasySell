package com.easysell;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ItemCatalogueBinding;
import com.easysell.utils.MotionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.imageview.ShapeableImageView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class CatalogueAdapter extends ListAdapter<Catalogue, CatalogueAdapter.CatalogueViewHolder> {

    private final OnCatalogueClickListener listener;

    public interface OnCatalogueClickListener {
        void onCatalogueClick(Catalogue catalogue);

        void onOptionsClick(Catalogue catalogue, View anchor);
    }

    private static final DiffUtil.ItemCallback<Catalogue> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Catalogue>() {
                @Override
                public boolean areItemsTheSame(@NonNull Catalogue oldItem, @NonNull Catalogue newItem) {
                    if (oldItem.getId() == null && newItem.getId() == null) {
                        return oldItem == newItem;
                    }
                    return Objects.equals(oldItem.getId(), newItem.getId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Catalogue oldItem, @NonNull Catalogue newItem) {
                    return Objects.equals(oldItem.getId(), newItem.getId())
                            && Objects.equals(oldItem.getName(), newItem.getName())
                            && Objects.equals(oldItem.getImageUrl(), newItem.getImageUrl())
                            && Objects.equals(oldItem.getCreatedAt(), newItem.getCreatedAt());
                }
            };

    public CatalogueAdapter(@NonNull OnCatalogueClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void submitCatalogues(List<Catalogue> list) {
        submitList(list == null ? Collections.emptyList() : new ArrayList<>(list));
    }

    @NonNull
    @Override
    public CatalogueViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCatalogueBinding binding = ItemCatalogueBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new CatalogueViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CatalogueViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    public static class CatalogueViewHolder extends RecyclerView.ViewHolder {
        private final ItemCatalogueBinding binding;
        final TextView nameTextView;
        final TextView subtitleTextView;
        final ShapeableImageView coverImageView;
        final MaterialButton optionsIcon;

        public CatalogueViewHolder(@NonNull ItemCatalogueBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            this.nameTextView = binding.catalogueNameTextView;
            this.subtitleTextView = binding.catalogueProductCount;
            this.coverImageView = binding.catalogueImageView;
            this.optionsIcon = binding.catalogueOptionsIcon;
            MotionHelper.applyPressFeedback(binding.getRoot());
        }

        public void bind(@NonNull final Catalogue catalogue, @NonNull final OnCatalogueClickListener listener) {
            Context context = itemView.getContext();
            nameTextView.setText(catalogue.getName());

            Date createdAt = catalogue.getCreatedAt();
            if (createdAt != null) {
                String formattedDate = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                        .format(createdAt);
                subtitleTextView.setText(context.getString(R.string.home_created_date_format, formattedDate));
            } else {
                subtitleTextView.setText(R.string.home_tap_to_view_items);
            }

            if (catalogue.getImageUrl() != null && !catalogue.getImageUrl().isEmpty()) {
                coverImageView.setImageTintList(null);
                coverImageView.setPadding(0, 0, 0, 0);

                Glide.with(context)
                        .load(catalogue.getImageUrl())
                        .centerCrop()
                        .placeholder(R.drawable.ic_category)
                        .into(coverImageView);
            } else {
                Glide.with(context).clear(coverImageView);
                coverImageView.setImageResource(R.drawable.ic_category);

                int primaryColor = MaterialColors.getColor(
                        coverImageView,
                        androidx.appcompat.R.attr.colorPrimary,
                        ContextCompat.getColor(context, R.color.md_theme_primary)
                );
                coverImageView.setImageTintList(ColorStateList.valueOf(primaryColor));

                int paddingDp = 18;
                float density = context.getResources().getDisplayMetrics().density;
                int paddingPx = Math.round(paddingDp * density);
                coverImageView.setPadding(paddingPx, paddingPx, paddingPx, paddingPx);
            }

            binding.getRoot().setOnClickListener(v -> listener.onCatalogueClick(catalogue));
            optionsIcon.setOnClickListener(v -> listener.onOptionsClick(catalogue, v));
        }
    }
}
