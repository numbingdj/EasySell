package com.easysell;

import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityPaymentDetailBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.paymentadmin.model.PaymentOrderItem;
import com.easysell.paymentadmin.model.ReopenResult;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.ImageDownloadHelper;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class PaymentDetailActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_ID = "EXTRA_ORDER_ID";
    public static final String EXTRA_STORE_HANDLE = "EXTRA_STORE_HANDLE";
    public static final String EXTRA_BUCKET_ID = "EXTRA_BUCKET_ID";

    private ActivityPaymentDetailBinding binding;
    private PaymentAdminRepository repository;
    private String orderId;
    private String storeHandle;
    private String bucketId;
    private PaymentOrderItem currentPayment;
    private BucketDto currentBucket;
    private boolean isActionInProgress = false;
    

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityPaymentDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.contentScroll);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Payment Details");
        }

        orderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        storeHandle = getIntent().getStringExtra(EXTRA_STORE_HANDLE);
        bucketId = getIntent().getStringExtra(EXTRA_BUCKET_ID);

        repository = new PaymentAdminRepository();

        setupClickListeners();
        loadPaymentDetails();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void setupClickListeners() {
        binding.buttonReconcile.setOnClickListener(v -> performAction("RECONCILE"));
        binding.buttonDispute.setOnClickListener(v -> performAction("DISPUTE"));
        binding.buttonReopen.setOnClickListener(v -> performReopen());
        binding.buttonUnresolve.setOnClickListener(v -> performUnresolve());
        binding.buttonViewOrder.setOnClickListener(v -> openOrderDetail());
        binding.buttonViewBucket.setOnClickListener(v -> openBucketOrders());
        binding.buttonRetry.setOnClickListener(v -> loadPaymentDetails());
    }

    private void loadPaymentDetails() {
        if (orderId == null || orderId.isEmpty()) {
            showError("Order ID is missing.", true);
            return;
        }

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.contentScroll.setVisibility(View.GONE);
        binding.errorState.setVisibility(View.GONE);

        repository.getOrderById(orderId, new PaymentAdminRepository.ResultCallback<PaymentOrderItem>() {
            @Override
            public void onSuccess(PaymentOrderItem payment) {
                currentPayment = payment;
                renderPaymentDetails();
                if (payment.bucketId != null && !payment.bucketId.isEmpty()) {
                    loadBucketDetails(payment.bucketId);
                } else {
                    binding.progressBar.setVisibility(View.GONE);
                    binding.contentScroll.setVisibility(View.VISIBLE);
                    updateActionButtonsVisibility();
                }
            }

            @Override
            public void onError(String message, String code) {
                showError(message != null ? message : "Failed to load payment details.", false);
            }
        });
    }

    private void loadBucketDetails(String bucketId) {
        repository.getBucketById(bucketId, new PaymentAdminRepository.ResultCallback<BucketDto>() {
            @Override
            public void onSuccess(BucketDto bucket) {
                currentBucket = bucket;
                renderBucketDetails();
                binding.progressBar.setVisibility(View.GONE);
                binding.contentScroll.setVisibility(View.VISIBLE);
                updateActionButtonsVisibility();
            }

            @Override
            public void onError(String message, String code) {
                binding.progressBar.setVisibility(View.GONE);
                binding.contentScroll.setVisibility(View.VISIBLE);
                binding.bucketCard.setVisibility(View.GONE);
                binding.bucketUnavailable.setVisibility(View.VISIBLE);
                updateActionButtonsVisibility();
            }
        });
    }

    private void renderPaymentDetails() {
        if (currentPayment == null) return;

        binding.textOrderId.setText(currentPayment.orderId);
        updateStatusBadge();

        binding.textAmount.setText(String.format(Locale.US, "Amount: ₹%.2f | Collect: ₹%.2f",
                currentPayment.orderAmount,
                currentPayment.uniquePayableAmount));

        if (currentPayment.utrNumber != null && !currentPayment.utrNumber.isEmpty()) {
            binding.textUtr.setText("Payment Reference: " + currentPayment.utrNumber);
        } else {
            binding.textUtr.setText("Payment Reference: -");
        }

        if (currentPayment.createdAt != null) {
            String dateStr = new SimpleDateFormat("MMM dd, yyyy hh:mm a", Locale.US)
                    .format(new Date(currentPayment.createdAt));
            binding.textCreatedAt.setText("Created: " + dateStr);
        } else {
            binding.textCreatedAt.setText("Created: -");
        }

        String proofUrl = currentPayment.paymentProofUrl != null ? currentPayment.paymentProofUrl.trim() : "";
        if (!proofUrl.isEmpty()) {
            binding.textProofLabel.setVisibility(View.VISIBLE);
            binding.imagePaymentProof.setVisibility(View.VISIBLE);
            Glide.with(this)
                    .load(proofUrl)
                    .placeholder(R.drawable.ic_image_placeholder)
                    .error(R.drawable.ic_image_placeholder)
                    .into(binding.imagePaymentProof);
            
            // Add click listener to show fullscreen viewer
            binding.imagePaymentProof.setOnClickListener(v -> showFullscreenImageDialog(proofUrl));
        } else {
            binding.textProofLabel.setVisibility(View.GONE);
            binding.imagePaymentProof.setVisibility(View.GONE);
        }
    }

    private void renderBucketDetails() {
        if (currentBucket == null) {
            binding.bucketCard.setVisibility(View.GONE);
            return;
        }

        binding.bucketCard.setVisibility(View.VISIBLE);
        binding.bucketUnavailable.setVisibility(View.GONE);

        binding.textBucketName.setText(currentBucket.vendorName != null ? currentBucket.vendorName : "Collection Account");
        binding.textBucketUpi.setText(currentBucket.vendorUpiId != null ? currentBucket.vendorUpiId : "-");
        binding.textBucketId.setText("ID: " + currentBucket.bucketId);

        String limitsText = String.format(Locale.US,
                "Limit: ₹%.2f | Reserved: ₹%.2f | Collected: ₹%.2f",
                currentBucket.limitAmount,
                currentBucket.reservedAmount,
                currentBucket.collectedAmount);
        binding.textBucketLimits.setText(limitsText);

        double usagePercent = currentBucket.limitAmount > 0
                ? ((currentBucket.reservedAmount + currentBucket.collectedAmount) / currentBucket.limitAmount) * 100
                : 0;
        double clampedUsed = Math.max(0, Math.min(100, usagePercent));
        double remainingPercent = Math.max(0, 100 - clampedUsed);
        binding.progressBucketHealth.setProgress((int) clampedUsed);

        String healthText = String.format(Locale.US, "Health: %.0f%% used • %.0f%% free",
                clampedUsed, remainingPercent);
        binding.textBucketHealth.setText(healthText);
    }

    private void updateStatusBadge() {
        if (currentPayment == null) return;
        String statusText = currentPayment.paymentStatus != null ? currentPayment.paymentStatus.replace('_', ' ') : "UNKNOWN";
        binding.chipStatus.setText(statusText);
        int bgColor = getStatusColor(currentPayment.paymentStatus);
        binding.chipStatus.setChipBackgroundColor(android.content.res.ColorStateList.valueOf(bgColor));
    }

    private int getStatusColor(String status) {
        if (status == null) return getColor(R.color.md_theme_onSurfaceVariant);

        switch (status) {
            case "UTR_SUBMITTED":
                return getColor(R.color.md_theme_warning);
            case "PAYMENT_UNDER_REVIEW":
                return getColor(R.color.md_theme_info);
            case "RECONCILED":
                return getColor(R.color.md_theme_tertiary);
            case "DISPUTED":
                return getColor(R.color.md_theme_error);
            case "CANCELLED_BY_BUYER":
            case "EXPIRED":
                return getColor(R.color.md_theme_onSurfaceVariant);
            default:
                return getColor(R.color.md_theme_onSurfaceVariant);
        }
    }

    private void updateActionButtonsVisibility() {
        if (currentPayment == null) {
            hideAllActionButtons();
            return;
        }

        String status = currentPayment.paymentStatus;
        boolean isReconcileEligible = "UTR_SUBMITTED".equals(status) || "PAYMENT_UNDER_REVIEW".equals(status);
        boolean isReopenEligible = "DISPUTED".equals(status);
        boolean isUnresolveEligible = "RECONCILED".equals(status);

        binding.buttonReconcile.setVisibility(isReconcileEligible ? View.VISIBLE : View.GONE);
        binding.buttonDispute.setVisibility(isReconcileEligible ? View.VISIBLE : View.GONE);
        binding.buttonReopen.setVisibility(isReopenEligible ? View.VISIBLE : View.GONE);
        binding.buttonUnresolve.setVisibility(isUnresolveEligible ? View.VISIBLE : View.GONE);
    }

    private void hideAllActionButtons() {
        binding.buttonReconcile.setVisibility(View.GONE);
        binding.buttonDispute.setVisibility(View.GONE);
        binding.buttonReopen.setVisibility(View.GONE);
        binding.buttonUnresolve.setVisibility(View.GONE);
    }

    private void performAction(String action) {
        if (currentPayment == null || isActionInProgress) return;

        isActionInProgress = true;
        binding.progressBar.setVisibility(View.VISIBLE);

        repository.confirmOrder(currentPayment.orderId, action, new PaymentAdminRepository.ResultCallback<com.easysell.paymentadmin.model.AdminConfirmResult>() {
            @Override
            public void onSuccess(com.easysell.paymentadmin.model.AdminConfirmResult data) {
                if (isFinishing() || isDestroyed()) return;
                isActionInProgress = false;
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentDetailActivity.this, action + " successful", Toast.LENGTH_SHORT).show();
                loadPaymentDetails();
            }

            @Override
            public void onError(String message, String code) {
                if (isFinishing() || isDestroyed()) return;
                isActionInProgress = false;
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentDetailActivity.this,
                        message != null ? message : action + " failed",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void performReopen() {
        if (currentPayment == null || isActionInProgress) return;

        isActionInProgress = true;
        binding.progressBar.setVisibility(View.VISIBLE);

        repository.reopenOrder(currentPayment.orderId, new PaymentAdminRepository.ResultCallback<ReopenResult>() {
            @Override
            public void onSuccess(ReopenResult data) {
                if (isFinishing() || isDestroyed()) return;
                isActionInProgress = false;
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentDetailActivity.this, "Order reopened", Toast.LENGTH_SHORT).show();
                loadPaymentDetails();
            }

            @Override
            public void onError(String message, String code) {
                if (isFinishing() || isDestroyed()) return;
                isActionInProgress = false;
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentDetailActivity.this,
                        message != null ? message : "Reopen failed",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void performUnresolve() {
        if (currentPayment == null || isActionInProgress) return;

        isActionInProgress = true;
        binding.progressBar.setVisibility(View.VISIBLE);

        repository.unresolveOrder(currentPayment.orderId, new PaymentAdminRepository.ResultCallback<ReopenResult>() {
            @Override
            public void onSuccess(ReopenResult data) {
                if (isFinishing() || isDestroyed()) return;
                isActionInProgress = false;
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentDetailActivity.this, "Order moved back to review", Toast.LENGTH_SHORT).show();
                loadPaymentDetails();
            }

            @Override
            public void onError(String message, String code) {
                if (isFinishing() || isDestroyed()) return;
                isActionInProgress = false;
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentDetailActivity.this,
                        message != null ? message : "Unresolve failed",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void openOrderDetail() {
        if (currentPayment == null || currentPayment.orderId == null) return;

        Intent intent = new Intent(this, OrderDetailActivity.class);
        intent.putExtra("ORDER_ID", currentPayment.orderId);
        intent.putExtra("IS_PAYMENT_ORDER", true);
        startActivity(intent);
    }

    private void openBucketOrders() {
        if (currentBucket == null || currentBucket.bucketId == null) {
            Toast.makeText(this, "Collection account details unavailable.", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, BucketOrdersActivity.class);
        intent.putExtra(BucketOrdersActivity.EXTRA_STORE_HANDLE, storeHandle != null ? storeHandle : "");
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_ID, currentBucket.bucketId);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_VENDOR_NAME, currentBucket.vendorName != null ? currentBucket.vendorName : "");
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_VENDOR_UPI, currentBucket.vendorUpiId != null ? currentBucket.vendorUpiId : "");
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_LIMIT_AMOUNT, currentBucket.limitAmount);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_RESERVED_AMOUNT, currentBucket.reservedAmount);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_COLLECTED_AMOUNT, currentBucket.collectedAmount);
        startActivity(intent);
    }

    private void showError(String message, boolean isFatal) {
        binding.progressBar.setVisibility(View.GONE);
        binding.contentScroll.setVisibility(View.GONE);
        binding.errorState.setVisibility(View.VISIBLE);
        binding.errorTitle.setText(message);
        if (isFatal) {
            binding.buttonRetry.setVisibility(View.GONE);
        }
    }

    private void showFullscreenImageDialog(String imageUrl) {
        // Create dialog with Material 3 dark media viewer theme
        Dialog dialog = new Dialog(this, R.style.Theme_EasySell_MediaViewer);
        dialog.setContentView(R.layout.dialog_fullscreen_payment_proof);
        dialog.setCancelable(true);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            WindowCompat.setDecorFitsSystemWindows(dialog.getWindow(), false);
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                    dialog.getWindow(), dialog.getWindow().getDecorView());
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        // Get views from dialog
        ImageView imageFullscreen = dialog.findViewById(R.id.imageFullscreen);
        MaterialButton buttonDownload = dialog.findViewById(R.id.buttonDownload);
        MaterialButton buttonShare = dialog.findViewById(R.id.buttonShare);
        MaterialButton buttonClose = dialog.findViewById(R.id.buttonClose);
        MaterialButton buttonCloseIcon = dialog.findViewById(R.id.buttonCloseIcon);
        View bottomActionBar = dialog.findViewById(R.id.bottomActionBar);

        EdgeToEdgeHelper.applyTopInsetMargin(buttonCloseIcon);
        EdgeToEdgeHelper.applyBottomInsetPadding(bottomActionBar);

        // Load image with Glide
        Glide.with(this)
                .load(imageUrl)
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .into(imageFullscreen);

        // Download button handler (async)
        buttonDownload.setOnClickListener(v -> {
            ImageDownloadHelper.downloadImageAsync(this, imageUrl, "payment_proof", new ImageDownloadHelper.DownloadCallback() {
                @Override
                public void onSuccess(File file) {
                    Toast.makeText(PaymentDetailActivity.this, "Image downloaded: " + file.getAbsolutePath(), Toast.LENGTH_SHORT).show();
                    buttonShare.setTag(file);
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(PaymentDetailActivity.this, "Download failed: " + message, Toast.LENGTH_SHORT).show();
                }
            });
        });

        // Share button handler (download first if needed)
        buttonShare.setOnClickListener(v -> {
            File fileToShare = (File) v.getTag();
            if (fileToShare != null && fileToShare.exists()) {
                shareImage(fileToShare);
                return;
            }

            ImageDownloadHelper.downloadImageAsync(this, imageUrl, "payment_proof", new ImageDownloadHelper.DownloadCallback() {
                @Override
                public void onSuccess(File file) {
                    shareImage(file);
                }

                @Override
                public void onError(String message) {
                    Toast.makeText(PaymentDetailActivity.this, "Download failed: " + message, Toast.LENGTH_SHORT).show();
                }
            });
        });

        // Close button handlers
        buttonClose.setOnClickListener(v -> dialog.dismiss());
        buttonCloseIcon.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    // Permission flow removed; downloads use app-specific external files dir and run async

    private void shareImage(File imageFile) {
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(this, "Image file not available for sharing", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            // Get URI using FileProvider
            Uri imageUri = FileProvider.getUriForFile(this, getPackageName() + ".provider", imageFile);

            // Create share intent
            Intent shareIntent = new Intent();
            shareIntent.setAction(Intent.ACTION_SEND);
            shareIntent.putExtra(Intent.EXTRA_STREAM, imageUri);
            shareIntent.setType("image/jpeg");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            // Launch share chooser
            startActivity(Intent.createChooser(shareIntent, "Share Payment Proof"));
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to share image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}
