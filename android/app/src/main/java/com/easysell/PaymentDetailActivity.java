package com.easysell;

import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityPaymentDetailBinding;
import com.easysell.databinding.DialogFullscreenPaymentProofBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.paymentadmin.model.PaymentOrderItem;
import com.easysell.paymentadmin.model.ReopenResult;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.ImageDownloadHelper;
import com.easysell.utils.MotionHelper;

import java.io.File;
import java.text.NumberFormat;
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
            getSupportActionBar().setTitle(R.string.payment_detail_title);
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
        MotionHelper.applyPressFeedback(
                binding.buttonReconcile,
                binding.buttonDispute,
                binding.buttonReopen,
                binding.buttonUnresolve,
                binding.buttonViewOrder,
                binding.buttonViewBucket,
                binding.imagePaymentProof
        );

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

        MotionHelper.crossfade(binding.progressBar, binding.contentScroll);
        MotionHelper.crossfade(null, binding.errorState);

        repository.getOrderById(orderId, new PaymentAdminRepository.ResultCallback<PaymentOrderItem>() {
            @Override
            public void onSuccess(PaymentOrderItem payment) {
                if (isFinishing() || isDestroyed()) return;
                currentPayment = payment;
                renderPaymentDetails();
                if (payment.bucketId != null && !payment.bucketId.isEmpty()) {
                    loadBucketDetails(payment.bucketId);
                } else {
                    MotionHelper.crossfade(binding.contentScroll, binding.progressBar);
                    updateActionButtonsVisibility();
                }
            }

            @Override
            public void onError(String message, String code) {
                if (isFinishing() || isDestroyed()) return;
                showError(message != null ? message : "Failed to load payment details.", false);
            }
        });
    }

    private void loadBucketDetails(String bucketId) {
        repository.getBucketById(bucketId, new PaymentAdminRepository.ResultCallback<BucketDto>() {
            @Override
            public void onSuccess(BucketDto bucket) {
                if (isFinishing() || isDestroyed()) return;
                currentBucket = bucket;
                renderBucketDetails();
                MotionHelper.crossfade(binding.contentScroll, binding.progressBar);
                updateActionButtonsVisibility();
            }

            @Override
            public void onError(String message, String code) {
                if (isFinishing() || isDestroyed()) return;
                MotionHelper.crossfade(binding.contentScroll, binding.progressBar);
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

        NumberFormat currency = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        binding.textAmount.setText(getString(
                R.string.payment_detail_amount_format,
                getString(R.string.payment_label_order_amount),
                currency.format(currentPayment.orderAmount),
                getString(R.string.payment_label_collect_amount),
                currency.format(currentPayment.uniquePayableAmount)
        ));

        if (currentPayment.utrNumber != null && !currentPayment.utrNumber.isEmpty()) {
            binding.textUtr.setText(getString(
                    R.string.payment_detail_utr_format,
                    getString(R.string.payment_label_utr),
                    currentPayment.utrNumber
            ));
        } else {
            binding.textUtr.setText(R.string.payment_detail_utr_default);
        }

        if (currentPayment.createdAt != null) {
            String dateStr = new SimpleDateFormat("MMM dd, yyyy hh:mm a", Locale.US)
                    .format(new Date(currentPayment.createdAt));
            binding.textCreatedAt.setText(getString(
                    R.string.payment_detail_created_format,
                    getString(R.string.payment_label_created),
                    dateStr
            ));
        } else {
            binding.textCreatedAt.setText(R.string.payment_detail_created_default);
        }

        String proofUrl = currentPayment.paymentProofUrl != null ? currentPayment.paymentProofUrl.trim() : "";
        if (!proofUrl.isEmpty()) {
            binding.textProofLabel.setVisibility(View.VISIBLE);
            binding.imagePaymentProof.setVisibility(View.VISIBLE);
            binding.textProofHint.setVisibility(View.VISIBLE);
            Glide.with(this)
                    .load(proofUrl)
                    .centerCrop()
                    .placeholder(R.drawable.ic_image_placeholder)
                    .error(R.drawable.ic_image_placeholder)
                    .into(binding.imagePaymentProof);

            binding.imagePaymentProof.setOnClickListener(v -> showFullscreenImageDialog(proofUrl));
        } else {
            binding.textProofLabel.setVisibility(View.GONE);
            binding.imagePaymentProof.setVisibility(View.GONE);
            binding.textProofHint.setVisibility(View.GONE);
        }
    }

    private void renderBucketDetails() {
        if (currentBucket == null) {
            binding.bucketCard.setVisibility(View.GONE);
            return;
        }

        binding.bucketCard.setVisibility(View.VISIBLE);
        binding.bucketUnavailable.setVisibility(View.GONE);

        binding.textBucketName.setText(currentBucket.vendorName != null ? currentBucket.vendorName : getString(R.string.payment_detail_bucket_title));
        binding.textBucketUpi.setText(currentBucket.vendorUpiId != null ? currentBucket.vendorUpiId : getString(R.string.common_dash));
        binding.textBucketId.setText(getString(R.string.payment_detail_bucket_id_format, currentBucket.bucketId));

        NumberFormat currency = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        binding.textBucketLimits.setText(getString(
                R.string.payment_detail_bucket_limits_format,
                getString(R.string.payment_bucket_label_limit),
                currency.format(currentBucket.limitAmount),
                getString(R.string.payment_bucket_label_reserved),
                currency.format(currentBucket.reservedAmount),
                getString(R.string.payment_bucket_label_collected),
                currency.format(currentBucket.collectedAmount)
        ));

        double usagePercent = currentBucket.limitAmount > 0
                ? ((currentBucket.reservedAmount + currentBucket.collectedAmount) / currentBucket.limitAmount) * 100
                : 0;
        double clampedUsed = Math.max(0, Math.min(100, usagePercent));
        double remainingPercent = Math.max(0, 100 - clampedUsed);
        MotionHelper.animateProgress(binding.progressBucketHealth, (int) Math.round(clampedUsed));

        int tintRes = clampedUsed >= 90 ? R.color.md_theme_error
                : (clampedUsed >= 70 ? R.color.md_theme_warning : R.color.md_theme_tertiary);
        binding.progressBucketHealth.setProgressTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this, tintRes)
        ));

        String healthText = String.format(Locale.US, "Health: %.0f%% used • %.0f%% free",
                clampedUsed, remainingPercent);
        binding.textBucketHealth.setText(healthText);
    }

    private void updateStatusBadge() {
        if (currentPayment == null) return;
        String status = currentPayment.paymentStatus;
        String statusText = status != null ? status.replace('_', ' ') : "UNKNOWN";
        binding.chipStatus.setText(statusText);

        int bgColorRes;
        int textColorRes;
        if ("UTR_SUBMITTED".equals(status)) {
            bgColorRes = R.color.md_theme_warningContainer;
            textColorRes = R.color.md_theme_onWarningContainer;
        } else if ("PAYMENT_UNDER_REVIEW".equals(status)) {
            bgColorRes = R.color.md_theme_infoContainer;
            textColorRes = R.color.md_theme_onInfoContainer;
        } else if ("RECONCILED".equals(status)) {
            bgColorRes = R.color.md_theme_tertiaryContainer;
            textColorRes = R.color.md_theme_onTertiaryContainer;
        } else if ("DISPUTED".equals(status)) {
            bgColorRes = R.color.md_theme_errorContainer;
            textColorRes = R.color.md_theme_onErrorContainer;
        } else {
            bgColorRes = R.color.md_theme_surfaceContainer;
            textColorRes = R.color.md_theme_onSurfaceVariant;
        }

        binding.chipStatus.setChipBackgroundColor(ColorStateList.valueOf(ContextCompat.getColor(this, bgColorRes)));
        binding.chipStatus.setTextColor(ContextCompat.getColor(this, textColorRes));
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
        MotionHelper.startActivityTransition(this, intent);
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
        MotionHelper.startActivityTransition(this, intent);
    }

    private void showError(String message, boolean isFatal) {
        binding.errorTitle.setText(message);
        if (isFatal) {
            binding.buttonRetry.setVisibility(View.GONE);
        } else {
            binding.buttonRetry.setVisibility(View.VISIBLE);
        }
        MotionHelper.crossfade(binding.errorState, binding.progressBar);
        MotionHelper.crossfade(null, binding.contentScroll);
    }

    private void showFullscreenImageDialog(String imageUrl) {
        Dialog dialog = new Dialog(this, R.style.Theme_EasySell_MediaViewer);
        DialogFullscreenPaymentProofBinding dialogBinding =
                DialogFullscreenPaymentProofBinding.inflate(getLayoutInflater());
        dialog.setContentView(dialogBinding.getRoot());
        dialog.setCancelable(true);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            WindowCompat.setDecorFitsSystemWindows(dialog.getWindow(), false);
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                    dialog.getWindow(), dialog.getWindow().getDecorView());
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        EdgeToEdgeHelper.applyTopInsetMargin(dialogBinding.buttonCloseIcon);
        EdgeToEdgeHelper.applyBottomInsetPadding(dialogBinding.bottomActionBar);

        Glide.with(this)
                .load(imageUrl)
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .into(dialogBinding.imageFullscreen);

        dialogBinding.buttonDownload.setOnClickListener(v ->
                ImageDownloadHelper.downloadImageAsync(this, imageUrl, "payment_proof", new ImageDownloadHelper.DownloadCallback() {
                    @Override
                    public void onSuccess(File file) {
                        Toast.makeText(PaymentDetailActivity.this, "Image downloaded: " + file.getAbsolutePath(), Toast.LENGTH_SHORT).show();
                        dialogBinding.buttonShare.setTag(file);
                    }

                    @Override
                    public void onError(String message) {
                        Toast.makeText(PaymentDetailActivity.this, "Download failed: " + message, Toast.LENGTH_SHORT).show();
                    }
                }));

        dialogBinding.buttonShare.setOnClickListener(v -> {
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

        dialogBinding.buttonClose.setOnClickListener(v -> dialog.dismiss());
        dialogBinding.buttonCloseIcon.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    private void shareImage(File imageFile) {
        if (imageFile == null || !imageFile.exists()) {
            Toast.makeText(this, "Image file not available for sharing", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            Uri imageUri = FileProvider.getUriForFile(this, getPackageName() + ".provider", imageFile);

            Intent shareIntent = new Intent();
            shareIntent.setAction(Intent.ACTION_SEND);
            shareIntent.putExtra(Intent.EXTRA_STREAM, imageUri);
            shareIntent.setType("image/jpeg");
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            startActivity(Intent.createChooser(shareIntent, "Share Payment Proof"));
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Failed to share image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}
