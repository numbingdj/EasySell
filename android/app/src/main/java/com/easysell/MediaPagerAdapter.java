package com.easysell;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ItemMediaDetailBinding;
import com.easysell.utils.MotionHelper;

import java.util.List;

public class MediaPagerAdapter extends RecyclerView.Adapter<MediaPagerAdapter.MediaViewHolder> {

    private static final String TAG = "MediaPagerAdapter";
    private final Context context;
    private final List<MediaItem> mediaItems;

    public MediaPagerAdapter(Context context, List<MediaItem> mediaItems) {
        this.context = context;
        this.mediaItems = mediaItems;
    }

    @NonNull
    @Override
    public MediaViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMediaDetailBinding binding = ItemMediaDetailBinding.inflate(
                LayoutInflater.from(context),
                parent,
                false
        );
        return new MediaViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull MediaViewHolder holder, int position) {
        holder.bind(mediaItems.get(position));
    }

    @Override
    public int getItemCount() {
        return mediaItems != null ? mediaItems.size() : 0;
    }

    static class MediaViewHolder extends RecyclerView.ViewHolder {
        private final ItemMediaDetailBinding binding;

        MediaViewHolder(@NonNull ItemMediaDetailBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull MediaItem item) {
            Context itemContext = itemView.getContext();
            itemView.setOnClickListener(null);
            itemView.setClickable(false);

            if ("video".equals(item.getType())) {
                binding.videoPlayIcon.setVisibility(View.VISIBLE);
                Glide.with(itemContext)
                        .load(item.getUrl())
                        .placeholder(R.color.md_theme_surfaceContainerHigh)
                        .error(R.drawable.ic_image_placeholder)
                        .fitCenter()
                        .into(binding.mediaImageView);

                itemView.setClickable(true);
                itemView.setOnClickListener(v -> {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    Uri videoUri = Uri.parse(item.getUrl());
                    intent.setDataAndType(videoUri, "video/*");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

                    try {
                        itemContext.startActivity(intent);
                    } catch (ActivityNotFoundException ex) {
                        Toast.makeText(itemContext, R.string.product_detail_no_video_app, Toast.LENGTH_SHORT).show();
                        Log.e(TAG, "ActivityNotFoundException for video URL: " + item.getUrl(), ex);
                    }
                });
            } else {
                binding.videoPlayIcon.setVisibility(View.GONE);
                Glide.with(itemContext)
                        .load(item.getUrl())
                        .placeholder(R.color.md_theme_surfaceContainerHigh)
                        .error(R.drawable.ic_image_placeholder)
                        .fitCenter()
                        .into(binding.mediaImageView);

                itemView.setClickable(true);
                itemView.setOnClickListener(v -> {
                    Intent intent = new Intent(itemContext, FullScreenImageActivity.class);
                    intent.putExtra(FullScreenImageActivity.EXTRA_IMAGE_URL, item.getUrl());
                    if (itemContext instanceof Activity) {
                        MotionHelper.startActivityTransition((Activity) itemContext, intent);
                    } else {
                        itemContext.startActivity(intent);
                    }
                });
            }
        }
    }
}
