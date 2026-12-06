package com.easysell;

import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityFullScreenImageBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;

public class FullScreenImageActivity extends AppCompatActivity {

    public static final String EXTRA_IMAGE_URL = "extra_image_url";
    public static final String EXTRA_LEGACY_IMAGE_URL = "image_url";
    public static final String EXTRA_LIGHT_BACKING = "extra_light_backing";
    private ActivityFullScreenImageBinding binding;
    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;
    private float scaleFactor = 1.0f;
    private float translateX = 0f;
    private float translateY = 0f;
    private float lastTouchX;
    private float lastTouchY;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableDarkMedia(this);
        binding = ActivityFullScreenImageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetMargin(binding.btnClose);
        MotionHelper.applyPressFeedback(binding.btnClose);

        binding.btnClose.setOnClickListener(v -> finish());

        String imageUrl = getIntent().getStringExtra(EXTRA_IMAGE_URL);
        if (imageUrl == null || imageUrl.isEmpty()) {
            imageUrl = getIntent().getStringExtra(EXTRA_LEGACY_IMAGE_URL);
        }
        boolean lightBacking = getIntent().getBooleanExtra(EXTRA_LIGHT_BACKING, false);
        if (lightBacking) {
            binding.fullScreenImageView.setBackgroundResource(R.drawable.bg_signature_paper);
            int pad = getResources().getDimensionPixelSize(R.dimen.spacing_lg);
            binding.fullScreenImageView.setPadding(pad, pad, pad, pad);
        }
        if (imageUrl != null && !imageUrl.isEmpty()) {
            Glide.with(this)
                    .load(imageUrl)
                    .placeholder(R.color.media_viewer_surface)
                    .error(R.drawable.ic_image_placeholder)
                    .fitCenter()
                    .into(binding.fullScreenImageView);
            MotionHelper.revealView(binding.fullScreenImageView, 0);
        } else {
            Toast.makeText(this, R.string.product_media_error_url, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                scaleFactor *= detector.getScaleFactor();
                scaleFactor = Math.max(0.8f, Math.min(scaleFactor, 5.0f));
                binding.fullScreenImageView.setScaleX(scaleFactor);
                binding.fullScreenImageView.setScaleY(scaleFactor);
                return true;
            }
        });

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                resetOrZoomImage();
                return true;
            }
        });
    }

    private void resetOrZoomImage() {
        float targetScale = scaleFactor > 1.2f ? 1.0f : 2.2f;
        scaleFactor = targetScale;
        translateX = 0f;
        translateY = 0f;
        if (MotionHelper.areAnimationsEnabled(this)) {
            binding.fullScreenImageView.animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .translationX(0f)
                    .translationY(0f)
                    .setDuration(200)
                    .start();
        } else {
            binding.fullScreenImageView.setScaleX(targetScale);
            binding.fullScreenImageView.setScaleY(targetScale);
            binding.fullScreenImageView.setTranslationX(0f);
            binding.fullScreenImageView.setTranslationY(0f);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        gestureDetector.onTouchEvent(event);
        scaleDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                activePointerId = event.getPointerId(0);
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                break;

            case MotionEvent.ACTION_MOVE:
                if (activePointerId != MotionEvent.INVALID_POINTER_ID && !scaleDetector.isInProgress()) {
                    int pointerIndex = event.findPointerIndex(activePointerId);
                    if (pointerIndex >= 0) {
                        float x = event.getX(pointerIndex);
                        float y = event.getY(pointerIndex);
                        translateX += (x - lastTouchX);
                        translateY += (y - lastTouchY);
                        binding.fullScreenImageView.setTranslationX(translateX);
                        binding.fullScreenImageView.setTranslationY(translateY);
                        lastTouchX = x;
                        lastTouchY = y;
                    }
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                break;

            case MotionEvent.ACTION_POINTER_UP:
                int pointerIndex = event.getActionIndex();
                int pointerId = event.getPointerId(pointerIndex);
                if (pointerId == activePointerId) {
                    int newIndex = pointerIndex == 0 ? 1 : 0;
                    lastTouchX = event.getX(newIndex);
                    lastTouchY = event.getY(newIndex);
                    activePointerId = event.getPointerId(newIndex);
                }
                break;
        }
        return true;
    }
}
