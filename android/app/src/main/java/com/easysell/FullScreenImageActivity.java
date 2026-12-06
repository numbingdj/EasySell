package com.easysell;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityFullScreenImageBinding;
import com.easysell.utils.EdgeToEdgeHelper;

public class FullScreenImageActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_URL = "extra_image_url";
    private ActivityFullScreenImageBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableDarkMedia(this);
        binding = ActivityFullScreenImageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        String imageUrl = getIntent().getStringExtra(EXTRA_IMAGE_URL);

        if (imageUrl != null && !imageUrl.isEmpty()) {
            Glide.with(this)
                    .load(imageUrl)
                    .fitCenter()
                    .into(binding.fullScreenImageView);
        } else {
            Toast.makeText(this, "Error: Image URL not found.", Toast.LENGTH_SHORT).show();
            finish();
        }

        binding.fullScreenImageView.setOnClickListener(v -> finish());
    }
}
