package com.easysell;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.cloudinary.android.MediaManager;
import com.cloudinary.android.callback.ErrorInfo;
import com.cloudinary.android.callback.UploadCallback;
import com.easysell.databinding.ActivityPaymentAdminBinding;
import com.easysell.databinding.DialogCollectionAccountBinding;
import com.easysell.paymentadmin.PaymentAdminHelper;
import com.easysell.paymentadmin.PaymentAdminHelper.HistoryFilter;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.AdminConfirmResult;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.paymentadmin.model.CreateBucketRequest;
import com.easysell.paymentadmin.model.PaymentOrderItem;
import com.easysell.paymentadmin.model.ReopenResult;
import com.easysell.paymentadmin.model.UpdateBucketRequest;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PaymentAdminActivity extends AppCompatActivity implements PaymentAdminOrderAdapter.ActionListener, PaymentAdminBucketLedgerAdapter.ActionListener {

    private enum QueueMode {
        PENDING,
        REVIEW,
        HISTORY,
        COLLECTION_ACCOUNTS
    }

    private enum SyncState {
        LIVE,
        SNAPSHOT_FALLBACK,
        ERROR
    }

    private static final String EXTRA_ENABLE_READ_FALLBACK = "ENABLE_PAYMENT_READ_FALLBACK";
    public static final String EXTRA_INITIAL_MODE = "INITIAL_PAYMENT_MODE";

    private static class TabPaginationState {
        boolean isLoading;
        Long nextCursor;
        final List<PaymentOrderItem> items = new ArrayList<>();

        void reset() {
            nextCursor = null;
            items.clear();
        }

        boolean hasMore() {
            return nextCursor != null;
        }
    }

    private ActivityPaymentAdminBinding binding;
    private PaymentAdminOrderAdapter orderAdapter;
    private PaymentAdminBucketLedgerAdapter bucketLedgerAdapter;
    private PaymentAdminRepository repository;

    private QueueMode currentMode = QueueMode.PENDING;
    private HistoryFilter currentHistoryFilter = HistoryFilter.ALL;
    private final TabPaginationState pendingState = new TabPaginationState();
    private final TabPaginationState reviewState = new TabPaginationState();
    private final TabPaginationState historyState = new TabPaginationState();
    private boolean isCollectionAccountLoading = false;
    private final List<String> historyFilterLabels = new ArrayList<>();
    private String storeHandleScope = "";
    private ListenerRegistration pendingOrdersListener;
    private ListenerRegistration reviewOrdersListener;
    private ListenerRegistration historyOrdersListener;
    private ListenerRegistration bucketListener;
    private boolean readFallbackEnabled = true;
    private SyncState syncState = SyncState.LIVE;
    private String syncStateDetail = "Realtime sync active.";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable loadingTimeoutRunnable;

    private Uri selectedQrImageUri;
    private AlertDialog createBucketDialog;
    private DialogCollectionAccountBinding createBucketDialogBinding;
    private boolean isCreateBucketInProgress = false;

    private Uri selectedEditQrImageUri;
    private String editBucketExistingQrUrl;
    private AlertDialog editBucketDialog;
    private DialogCollectionAccountBinding editBucketDialogBinding;
    private boolean isEditBucketInProgress = false;

    private interface QrStatusCallback {
        void onStatus(String message);
    }

    private final ActivityResultLauncher<String> qrImagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri == null) {
                    return;
                }

                selectedQrImageUri = uri;

                if (createBucketDialogBinding != null) {
                    createBucketDialogBinding.ivQrPreview.setVisibility(View.VISIBLE);
                    Glide.with(this)
                            .load(uri)
                            .centerCrop()
                            .into(createBucketDialogBinding.ivQrPreview);

                    createBucketDialogBinding.btnClearQr.setVisibility(View.VISIBLE);
                    setCreateBucketStatus("QR image selected. Scanning for UPI ID...");
                    tryExtractUpiIdFromQr(uri, createBucketDialogBinding.etUpiId, this::setCreateBucketStatus);
                }
                updateCreateBucketDialogControls();
            }
    );

    private final ActivityResultLauncher<String> editQrImagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri == null) {
                    return;
                }

                selectedEditQrImageUri = uri;

                if (editBucketDialogBinding != null) {
                    editBucketDialogBinding.ivQrPreview.setVisibility(View.VISIBLE);
                    Glide.with(this)
                            .load(uri)
                            .centerCrop()
                            .into(editBucketDialogBinding.ivQrPreview);

                    editBucketDialogBinding.btnClearQr.setVisibility(View.VISIBLE);
                    setEditBucketStatus("New QR image selected. Scanning for UPI ID...");
                    tryExtractUpiIdFromQr(uri, editBucketDialogBinding.etUpiId, this::setEditBucketStatus);
                }
                updateEditBucketDialogControls();
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityPaymentAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        storeHandleScope = String.valueOf(getIntent().getStringExtra("STORE_HANDLE") == null
                ? ""
                : getIntent().getStringExtra("STORE_HANDLE")).trim().toLowerCase(Locale.ROOT);
        if (storeHandleScope.isEmpty()) {
            Toast.makeText(this, "Store scope missing. Open Collection Accounts from Home.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        repository = new PaymentAdminRepository();
        readFallbackEnabled = getIntent().getBooleanExtra(EXTRA_ENABLE_READ_FALLBACK, true);
        applyInitialModeFromIntent();

        // Feature flag: direct Firestore reads — when enabled we prefer FIRESTORE_ONLY.
        if (com.easysell.config.FeatureFlags.DIRECT_FIRESTORE_READS) {
            repository.setRealtimeReadMode(PaymentAdminRepository.RealtimeReadMode.FIRESTORE_ONLY);
        } else {
            repository.setRealtimeReadMode(
                readFallbackEnabled
                    ? PaymentAdminRepository.RealtimeReadMode.FIRESTORE_THEN_API_SNAPSHOT
                    : PaymentAdminRepository.RealtimeReadMode.FIRESTORE_ONLY
            );
        }
        orderAdapter = new PaymentAdminOrderAdapter(this);
        bucketLedgerAdapter = new PaymentAdminBucketLedgerAdapter(this);

        binding.recyclerView.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerView.setAdapter(orderAdapter);
        binding.recyclerView.setHasFixedSize(true);
        MotionHelper.configureRecyclerItemAnimator(binding.recyclerView);
        MotionHelper.scheduleRecyclerEntrance(binding.recyclerView);

        setupHistoryFilter();
        setupBottomNavigation();
        setupButtons();
        binding.swipeRefresh.setOnRefreshListener(this::loadInitial);
        updateRealtimeCounterChips();
        renderSyncStateBanner();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Always restart listeners when the activity becomes visible.
        // This fixes the "partial data after returning from another screen" bug.
        loadInitial();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Detach all realtime listeners when the activity goes to background.
        // They will be re-attached in onResume, guaranteeing a fresh snapshot.
        stopRealtimeOrderListeners();
        if (bucketListener != null) {
            bucketListener.remove();
            bucketListener = null;
        }
        // Cancel any pending timeout and handler callbacks
        if (loadingTimeoutRunnable != null) {
            handler.removeCallbacks(loadingTimeoutRunnable);
            loadingTimeoutRunnable = null;
        }
        handler.removeCallbacksAndMessages(null);
    }

    private void applyInitialModeFromIntent() {
        String initialMode = getIntent().getStringExtra(EXTRA_INITIAL_MODE);
        if (initialMode == null || initialMode.trim().isEmpty()) {
            return;
        }

        String normalized = initialMode.trim().toUpperCase(Locale.ROOT);
        if ("REVIEW".equals(normalized) || "UTR_SUBMITTED".equals(normalized) || "PAYMENT_UNDER_REVIEW".equals(normalized)) {
            currentMode = QueueMode.REVIEW;
        } else if ("HISTORY".equals(normalized) || "RECONCILED".equals(normalized) || "DISPUTED".equals(normalized)
                || "CANCELLED_BY_BUYER".equals(normalized) || "EXPIRED".equals(normalized)) {
            currentMode = QueueMode.HISTORY;
        } else if ("COLLECTION_ACCOUNTS".equals(normalized) || "BUCKETS".equals(normalized)) {
            currentMode = QueueMode.COLLECTION_ACCOUNTS;
        } else {
            currentMode = QueueMode.PENDING;
        }
    }

    private void setupHistoryFilter() {
        historyFilterLabels.add("All");
        historyFilterLabels.add("Reconciled");
        historyFilterLabels.add("Disputed");
        historyFilterLabels.add("Cancelled");
        historyFilterLabels.add("Expired");

        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(this, R.layout.spinner_dropdown_item, historyFilterLabels);
        binding.spinnerHistoryFilter.setAdapter(filterAdapter);
        binding.spinnerHistoryFilter.setText(historyFilterLabels.get(0), false);
        binding.spinnerHistoryFilter.setOnItemClickListener((parent, view, position, id) -> {
            HistoryFilter selected = PaymentAdminHelper.mapHistoryFilterPosition(position);
            if (selected != currentHistoryFilter) {
                currentHistoryFilter = selected;
                applyHistoryFilter();
            }
        });
    }

    private boolean isBottomNavInitialized = false;

    private void setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_pending) {
                currentMode = QueueMode.PENDING;
            } else if (id == R.id.nav_review) {
                currentMode = QueueMode.REVIEW;
            } else if (id == R.id.nav_history) {
                currentMode = QueueMode.HISTORY;
            } else {
                currentMode = QueueMode.COLLECTION_ACCOUNTS;
            }
            // Skip the initial programmatic selection — onResume will handle the first load.
            if (isBottomNavInitialized) {
                loadInitial();
            }
            return true;
        });

        if (currentMode == QueueMode.REVIEW) {
            binding.bottomNavigation.setSelectedItemId(R.id.nav_review);
        } else if (currentMode == QueueMode.HISTORY) {
            binding.bottomNavigation.setSelectedItemId(R.id.nav_history);
        } else if (currentMode == QueueMode.COLLECTION_ACCOUNTS) {
            binding.bottomNavigation.setSelectedItemId(R.id.nav_buckets);
        } else {
            binding.bottomNavigation.setSelectedItemId(R.id.nav_pending);
        }
        isBottomNavInitialized = true;
    }

    private void setupButtons() {
        binding.buttonRefresh.setOnClickListener(v -> triggerFullRefresh());
        binding.buttonLoadMore.setOnClickListener(v -> loadMore());
        binding.buttonCreateBucket.setOnClickListener(v -> showCreateCollectionAccountDialog());
        binding.buttonRetrySync.setOnClickListener(v -> triggerFullRefresh());
        binding.buttonEmptyAction.setOnClickListener(v -> triggerFullRefresh());

        MotionHelper.applyPressFeedback(
                binding.chipPendingCard,
                binding.chipReviewCard,
                binding.chipHistoryCard,
                binding.buttonCreateBucket
        );

        binding.chipPendingCard.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (currentMode != QueueMode.PENDING) {
                binding.bottomNavigation.setSelectedItemId(R.id.nav_pending);
            }
        });
        binding.chipReviewCard.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (currentMode != QueueMode.REVIEW) {
                binding.bottomNavigation.setSelectedItemId(R.id.nav_review);
            }
        });
        binding.chipHistoryCard.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (currentMode != QueueMode.HISTORY) {
                binding.bottomNavigation.setSelectedItemId(R.id.nav_history);
            }
        });
    }

    private void loadInitial() {
        if (currentMode == QueueMode.COLLECTION_ACCOUNTS) {
            // Stop order listeners — they're irrelevant in this tab
            stopRealtimeOrderListeners();
            loadCollectionAccountsData();
            return;
        }

        // Stop bucket listener — it's irrelevant in order tabs
        if (bucketListener != null) {
            bucketListener.remove();
            bucketListener = null;
        }

        // Always restart listeners. The old approach of checking listener nullability
        // caused stale data when listeners were half-alive after returning from
        // another activity. Fresh listeners guarantee a complete snapshot.
        startRealtimeOrderListeners();
    }

    private void loadMore() {
        binding.buttonLoadMore.setVisibility(View.GONE);
        Toast.makeText(this, "Realtime sync is active. Latest items load automatically.", Toast.LENGTH_SHORT).show();
    }

    private void startRealtimeOrderListeners() {
        // Detach existing listeners and avoid race conditions
        stopRealtimeOrderListeners();
        setSyncState(SyncState.LIVE, "Realtime sync active.");

        // Reset pagination state for all tabs
        pendingState.reset();
        reviewState.reset();
        historyState.reset();

        MotionHelper.startShimmer(binding.skeletonLoading.getRoot());
        binding.swipeRefresh.setRefreshing(true);
        updateModeUi();

        // Safety timeout: if the active query hasn't settled in 8s, force-complete loading
        if (loadingTimeoutRunnable != null) {
            handler.removeCallbacks(loadingTimeoutRunnable);
        }
        loadingTimeoutRunnable = () -> {
            boolean activeLoading = false;
            if (currentMode == QueueMode.PENDING) activeLoading = pendingState.isLoading;
            if (currentMode == QueueMode.REVIEW) activeLoading = reviewState.isLoading;
            if (currentMode == QueueMode.HISTORY) activeLoading = historyState.isLoading;
            if (activeLoading) {
                pendingState.isLoading = false;
                reviewState.isLoading = false;
                historyState.isLoading = false;
                MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                binding.swipeRefresh.setRefreshing(false);
                renderCurrentOrderModeFromState();
                updateRealtimeCounterChips();
            }
        };
        handler.postDelayed(loadingTimeoutRunnable, 8000);

        // Attach only the listener for the active tab to reduce reads and memory pressure
        switch (currentMode) {
            case PENDING:
                pendingState.isLoading = true;
                pendingOrdersListener = repository.subscribePendingOrders(storeHandleScope, new PaymentAdminRepository.ResultCallback<List<PaymentOrderItem>>() {
                    @Override
                    public void onSuccess(List<PaymentOrderItem> data) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            updateStateFromRealtime(pendingState, data);
                            updateTabBadge(R.id.nav_pending, pendingState.items.size());
                            onOrderStreamUpdated(QueueMode.PENDING);
                        });
                    }

                    @Override
                    public void onError(String message, String code) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            pendingState.isLoading = false;
                            onOrderStreamError(QueueMode.PENDING, message, code);
                        });
                    }
                });
                break;

            case REVIEW:
                reviewState.isLoading = true;
                reviewOrdersListener = repository.subscribeReviewOrders(storeHandleScope, new PaymentAdminRepository.ResultCallback<List<PaymentOrderItem>>() {
                    @Override
                    public void onSuccess(List<PaymentOrderItem> data) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            updateStateFromRealtime(reviewState, data);
                            updateTabBadge(R.id.nav_review, reviewState.items.size());
                            onOrderStreamUpdated(QueueMode.REVIEW);
                        });
                    }

                    @Override
                    public void onError(String message, String code) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            reviewState.isLoading = false;
                            onOrderStreamError(QueueMode.REVIEW, message, code);
                        });
                    }
                });
                break;

            case HISTORY:
                historyState.isLoading = true;
                historyOrdersListener = repository.subscribeHistoryOrders(storeHandleScope, new PaymentAdminRepository.ResultCallback<List<PaymentOrderItem>>() {
                    @Override
                    public void onSuccess(List<PaymentOrderItem> data) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            updateStateFromRealtime(historyState, data);
                            updateTabBadge(R.id.nav_history, historyState.items.size());
                            onOrderStreamUpdated(QueueMode.HISTORY);
                        });
                    }

                    @Override
                    public void onError(String message, String code) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            historyState.isLoading = false;
                            onOrderStreamError(QueueMode.HISTORY, message, code);
                        });
                    }
                });
                break;

            default:
                // No-op for COLLECTION_ACCOUNTS — handled elsewhere
                break;
        }
    }

    private void stopRealtimeOrderListeners() {
        if (pendingOrdersListener != null) {
            pendingOrdersListener.remove();
            pendingOrdersListener = null;
        }
        if (reviewOrdersListener != null) {
            reviewOrdersListener.remove();
            reviewOrdersListener = null;
        }
        if (historyOrdersListener != null) {
            historyOrdersListener.remove();
            historyOrdersListener = null;
        }
    }

    private void updateStateFromRealtime(TabPaginationState state, List<PaymentOrderItem> data) {
        state.isLoading = false;
        state.nextCursor = null;
        state.items.clear();
        if (data != null) {
            state.items.addAll(data);
        }
    }

    private void onOrderStreamUpdated(QueueMode updatedMode) {
        updateRealtimeCounterChips();

        if (currentMode == updatedMode) {
            renderCurrentOrderModeFromState();
        }

        finishOrderLoadingIfSettled();
    }

    private void onOrderStreamError(QueueMode mode, String message, String code) {
        if (PaymentAdminRepository.CODE_REALTIME_FALLBACK_ACTIVE.equals(code)) {
            setSyncState(SyncState.SNAPSHOT_FALLBACK, message);
            if (currentMode == mode) {
                renderCurrentOrderModeFromState();
            }
            finishOrderLoadingIfSettled();
            return;
        }

        setSyncState(SyncState.ERROR, message);

        if (currentMode == mode) {
            handleApiError(code, message);
            renderCurrentOrderModeFromState();
        }

        finishOrderLoadingIfSettled();
    }

    private void renderCurrentOrderModeFromState() {
        updateModeUi();

        if (currentMode == QueueMode.PENDING) {
            orderAdapter.setItems(new ArrayList<>(pendingState.items));
            renderOrderEmptyState(pendingState.items, "No pending payment submissions.");
            return;
        }

        if (currentMode == QueueMode.REVIEW) {
            orderAdapter.setItems(new ArrayList<>(reviewState.items));
            renderOrderEmptyState(reviewState.items, "No orders under payment review.");
            return;
        }

        if (currentMode == QueueMode.HISTORY) {
            applyHistoryFilter();
        }
    }

    private void loadCollectionAccountsData() {
        if (bucketListener != null) {
            bucketListener.remove();
            bucketListener = null;
        }

        setSyncState(SyncState.LIVE, "Realtime sync active.");
        isCollectionAccountLoading = true;
        updateModeUi();
        MotionHelper.startShimmer(binding.skeletonLoading.getRoot());

        bucketListener = repository.subscribeBuckets(storeHandleScope, new PaymentAdminRepository.ResultCallback<List<BucketDto>>() {
            @Override
            public void onSuccess(List<BucketDto> buckets) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    isCollectionAccountLoading = false;
                    MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                    binding.swipeRefresh.setRefreshing(false);

                    List<BucketDto> safeBuckets = buckets != null ? buckets : new ArrayList<>();
                    bucketLedgerAdapter.setData(safeBuckets);
                    renderBucketEmptyState(safeBuckets);
                    updateTabBadge(R.id.nav_buckets, PaymentAdminHelper.countActiveBuckets(safeBuckets));
                });
            }

            @Override
            public void onError(String message, String code) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    isCollectionAccountLoading = false;
                    MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                    binding.swipeRefresh.setRefreshing(false);

                    if (PaymentAdminRepository.CODE_REALTIME_FALLBACK_ACTIVE.equals(code)) {
                        setSyncState(SyncState.SNAPSHOT_FALLBACK, message);
                        return;
                    }

                    setSyncState(SyncState.ERROR, message);
                    handleApiError(code, message);
                    renderBucketEmptyState(Collections.emptyList());
                });
            }
        });
    }

    private void openBucketOrders(BucketDto bucket) {
        if (bucket == null || bucket.bucketId == null || bucket.bucketId.trim().isEmpty()) {
            Toast.makeText(this, "Invalid collection account.", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(this, BucketOrdersActivity.class);
        intent.putExtra(BucketOrdersActivity.EXTRA_STORE_HANDLE, storeHandleScope);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_ID, bucket.bucketId);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_VENDOR_NAME, bucket.vendorName);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_VENDOR_UPI, bucket.vendorUpiId);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_LIMIT_AMOUNT, bucket.limitAmount);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_RESERVED_AMOUNT, bucket.reservedAmount);
        intent.putExtra(BucketOrdersActivity.EXTRA_BUCKET_COLLECTED_AMOUNT, bucket.collectedAmount);
        MotionHelper.startActivityTransition(this, intent);
    }

    private void updateModeUi() {
        boolean isHistory = currentMode == QueueMode.HISTORY;
        boolean isCollectionAccounts = currentMode == QueueMode.COLLECTION_ACCOUNTS;

        binding.historyFilterLayout.setVisibility(isHistory ? View.VISIBLE : View.GONE);
        binding.layoutBucketLedgerControls.setVisibility(isCollectionAccounts ? View.VISIBLE : View.GONE);
        binding.buttonLoadMore.setVisibility(View.GONE);
        binding.swipeRefresh.setEnabled(true);
        hideEmptyState();
        updateCounterChipSelection();

        if (isCollectionAccounts) {
            binding.recyclerView.setAdapter(bucketLedgerAdapter);
        } else {
            binding.recyclerView.setAdapter(orderAdapter);
        }
    }

    private void updateCounterChipSelection() {
        boolean allFull = currentMode == QueueMode.COLLECTION_ACCOUNTS;
        boolean pendingActive = currentMode == QueueMode.PENDING;
        boolean reviewActive = currentMode == QueueMode.REVIEW;
        boolean historyActive = currentMode == QueueMode.HISTORY;

        float density = getResources().getDisplayMetrics().density;
        int stroke1dp = Math.round(density);
        int stroke15dp = Math.max(stroke1dp + 1, Math.round(1.5f * density));
        int outlineVariant = ContextCompat.getColor(this, R.color.md_theme_outlineVariant);
        int primary = ContextCompat.getColor(this, R.color.md_theme_primary);
        int primaryContainer = ContextCompat.getColor(this, R.color.md_theme_primaryContainer);
        int onPrimaryContainer = ContextCompat.getColor(this, R.color.md_theme_onPrimaryContainer);
        int surfaceLowest = ContextCompat.getColor(this, R.color.md_theme_surfaceContainerLowest);
        int onSurfaceVariant = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant);

        binding.chipPendingCard.setCardBackgroundColor(pendingActive ? primaryContainer : surfaceLowest);
        binding.chipPendingCard.setStrokeWidth(pendingActive ? stroke15dp : stroke1dp);
        binding.chipPendingCard.setStrokeColor(pendingActive ? primary : outlineVariant);
        binding.textChipPendingCount.setTextColor(pendingActive ? onPrimaryContainer : onSurfaceVariant);
        binding.chipPendingCard.setAlpha((allFull || pendingActive) ? 1f : 0.85f);

        binding.chipReviewCard.setCardBackgroundColor(reviewActive ? primaryContainer : surfaceLowest);
        binding.chipReviewCard.setStrokeWidth(reviewActive ? stroke15dp : stroke1dp);
        binding.chipReviewCard.setStrokeColor(reviewActive ? primary : outlineVariant);
        binding.textChipReviewCount.setTextColor(reviewActive ? onPrimaryContainer : onSurfaceVariant);
        binding.chipReviewCard.setAlpha((allFull || reviewActive) ? 1f : 0.85f);

        binding.chipHistoryCard.setCardBackgroundColor(historyActive ? primaryContainer : surfaceLowest);
        binding.chipHistoryCard.setStrokeWidth(historyActive ? stroke15dp : stroke1dp);
        binding.chipHistoryCard.setStrokeColor(historyActive ? primary : outlineVariant);
        binding.textChipHistoryCount.setTextColor(historyActive ? onPrimaryContainer : onSurfaceVariant);
        binding.chipHistoryCard.setAlpha((allFull || historyActive) ? 1f : 0.85f);
    }

    private void updateRealtimeCounterChips() {
        binding.textChipPendingCount.setText(getString(R.string.payment_chip_pending_format, pendingState.items.size()));
        binding.textChipReviewCount.setText(getString(R.string.payment_chip_review_format, reviewState.items.size()));
        binding.textChipHistoryCount.setText(getString(R.string.payment_chip_history_format, historyState.items.size()));
    }

    private void triggerFullRefresh() {
        binding.swipeRefresh.setRefreshing(true);
        loadInitial();
    }

    private void finishOrderLoadingIfSettled() {
        if (!pendingState.isLoading && !reviewState.isLoading && !historyState.isLoading) {
            // Cancel the safety timeout — all streams settled naturally
            if (loadingTimeoutRunnable != null) {
                handler.removeCallbacks(loadingTimeoutRunnable);
                loadingTimeoutRunnable = null;
            }
            MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
            binding.progressBar.setVisibility(View.GONE);
            binding.swipeRefresh.setRefreshing(false);
        }
    }

    private void setSyncState(SyncState newState, String detail) {
        syncState = newState;
        if (detail != null && !detail.trim().isEmpty()) {
            syncStateDetail = detail.trim();
        } else if (newState == SyncState.LIVE) {
            syncStateDetail = "Realtime sync active.";
        } else if (newState == SyncState.SNAPSHOT_FALLBACK) {
            syncStateDetail = "Realtime unavailable. Showing API snapshot mode.";
        } else {
            syncStateDetail = "Could not connect to live updates.";
        }
        renderSyncStateBanner();
    }

    private void renderSyncStateBanner() {
        if (syncState == SyncState.LIVE) {
            MotionHelper.crossfade(null, binding.layoutSyncState);
            return;
        }

        int bgColorRes = syncState == SyncState.ERROR ? R.color.md_theme_errorContainer : R.color.md_theme_warningContainer;
        int titleColorRes = syncState == SyncState.ERROR ? R.color.md_theme_onErrorContainer : R.color.md_theme_onWarningContainer;
        int subtitleColorRes = R.color.md_theme_onSurfaceVariant;
        String title = syncState == SyncState.ERROR
                ? "Connection issue"
                : "Realtime paused";
        String actionText = syncState == SyncState.ERROR ? "Retry" : "Retry live sync";

        binding.layoutSyncState.setCardBackgroundColor(ContextCompat.getColor(this, bgColorRes));
        binding.textSyncStateTitle.setText(title);
        binding.textSyncStateTitle.setTextColor(ContextCompat.getColor(this, titleColorRes));
        binding.textSyncStateSubtitle.setText(syncStateDetail);
        binding.textSyncStateSubtitle.setTextColor(ContextCompat.getColor(this, subtitleColorRes));
        binding.buttonRetrySync.setText(actionText);
        MotionHelper.crossfade(binding.layoutSyncState, null);
    }

    private void renderOrderEmptyState(List<PaymentOrderItem> items, String title) {
        if (items != null && !items.isEmpty()) {
            hideEmptyState();
            return;
        }

        if (syncState == SyncState.SNAPSHOT_FALLBACK) {
            showEmptyState(
                    title,
                    "Live updates are unavailable. This screen is showing a one-shot API snapshot.",
                    "Retry live sync"
            );
            return;
        }

        if (syncState == SyncState.ERROR) {
            showEmptyState(
                    title,
                    "Unable to load data right now. Check your connection and retry.",
                    "Retry"
            );
            return;
        }

        showEmptyState(title, "Pull down to refresh or tap Refresh.", null);
    }

    private void renderBucketEmptyState(List<BucketDto> buckets) {
        if (buckets != null && !buckets.isEmpty()) {
            hideEmptyState();
            return;
        }

        if (syncState == SyncState.SNAPSHOT_FALLBACK) {
            showEmptyState(
                    "No collection accounts found.",
                    "Live updates are unavailable. You are seeing a one-shot API snapshot.",
                    "Retry live sync"
            );
            return;
        }

        if (syncState == SyncState.ERROR) {
            showEmptyState(
                    "Collection accounts unavailable.",
                    "Could not fetch collection accounts. Check your internet and retry.",
                    "Retry"
            );
            return;
        }

        showEmptyState(
                "No collection accounts yet.",
                "Add your first collection account to start routing incoming payments.",
                null
        );
    }

    private void showEmptyState(String title, String subtitle, String actionLabel) {
        binding.textEmpty.setText(title);
        binding.textEmptyHint.setText(subtitle);
        binding.textEmptyHint.setVisibility(subtitle == null || subtitle.trim().isEmpty() ? View.GONE : View.VISIBLE);

        if (actionLabel == null || actionLabel.trim().isEmpty()) {
            binding.buttonEmptyAction.setVisibility(View.GONE);
        } else {
            binding.buttonEmptyAction.setVisibility(View.VISIBLE);
            binding.buttonEmptyAction.setText(actionLabel);
        }
        MotionHelper.crossfade(binding.layoutEmptyState, binding.recyclerView);
    }

    private void hideEmptyState() {
        MotionHelper.crossfade(binding.recyclerView, binding.layoutEmptyState);
    }

    private void applyHistoryFilter() {
        List<PaymentOrderItem> filtered = PaymentAdminHelper.filterHistoryOrders(historyState.items, currentHistoryFilter);
        orderAdapter.setItems(filtered);
        String title = currentHistoryFilter == HistoryFilter.ALL
                ? "No historical payment records yet."
                : "No records for this history filter.";
        renderOrderEmptyState(filtered, title);
    }

    private void updateTabBadge(int itemId, int count) {
        if (count <= 0) {
            binding.bottomNavigation.removeBadge(itemId);
            return;
        }
        BadgeDrawable badge = binding.bottomNavigation.getOrCreateBadge(itemId);
        badge.setNumber(count);
        badge.setVisible(true);
    }

    private void showCreateCollectionAccountDialog() {
        if (isCollectionAccountLoading || isCreateBucketInProgress || isEditBucketInProgress) return;

        selectedQrImageUri = null;
        DialogCollectionAccountBinding dialogBinding = DialogCollectionAccountBinding.inflate(getLayoutInflater());
        createBucketDialogBinding = dialogBinding;

        ArrayAdapter<String> qrTypeAdapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_dropdown_item,
                new String[]{"UPI", "BANK"}
        );
        dialogBinding.etQrType.setAdapter(qrTypeAdapter);
        dialogBinding.etQrType.setText(getString(R.string.payment_qr_type_upi), false);

        dialogBinding.btnSelectQr.setOnClickListener(v -> {
            if (isCreateBucketInProgress) return;
            qrImagePickerLauncher.launch("image/*");
        });

        dialogBinding.btnClearQr.setOnClickListener(v -> {
            if (isCreateBucketInProgress) return;
            clearSelectedQrImage();
        });

        createBucketDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_bucket_add_title)
                .setView(dialogBinding.getRoot())
                .setPositiveButton(R.string.dialog_bucket_create_action, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        createBucketDialog.setOnShowListener(dialog -> {
            Button create = createBucketDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (create != null) {
                create.setOnClickListener(v -> submitCreateCollectionAccount(dialogBinding));
            }
            updateCreateBucketDialogControls();
        });

        createBucketDialog.setOnDismissListener(dialog -> clearCreateBucketDialogReferences());
        createBucketDialog.show();
    }

    private interface QrUploadCallback {
        void onSuccess(String qrImageUrl);

        void onFailure(String message);
    }

    private void submitCreateCollectionAccount(DialogCollectionAccountBinding dialogBinding) {
        String vendor = dialogBinding.etVendorName.getText() != null ? dialogBinding.etVendorName.getText().toString().trim() : "";
        String upi = dialogBinding.etUpiId.getText() != null ? dialogBinding.etUpiId.getText().toString().trim() : "";
        String limit = dialogBinding.etLimitAmount.getText() != null ? dialogBinding.etLimitAmount.getText().toString().trim() : "";
        String pri = dialogBinding.etPriority.getText() != null ? dialogBinding.etPriority.getText().toString().trim() : "";
        String qrTypeRaw = dialogBinding.etQrType.getText() != null ? dialogBinding.etQrType.getText().toString().trim() : "";

        dialogBinding.tilVendorName.setError(null);
        dialogBinding.tilUpiId.setError(null);
        dialogBinding.tilPriority.setError(null);
        dialogBinding.tilLimitAmount.setError(null);

        if (vendor.isEmpty() || upi.isEmpty() || limit.isEmpty() || pri.isEmpty()) {
            if (vendor.isEmpty()) dialogBinding.tilVendorName.setError("Required");
            if (upi.isEmpty()) dialogBinding.tilUpiId.setError("Required");
            if (pri.isEmpty()) dialogBinding.tilPriority.setError("Required");
            if (limit.isEmpty()) dialogBinding.tilLimitAmount.setError("Required");
            Toast.makeText(this, "Vendor, payment handle, priority and limit are required.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (selectedQrImageUri == null) {
            Toast.makeText(this, "Select a QR image before creating this account.", Toast.LENGTH_SHORT).show();
            return;
        }

        String normalizedQrType = qrTypeRaw.isEmpty() ? "UPI" : qrTypeRaw.toUpperCase(Locale.ROOT);
        if (!"UPI".equals(normalizedQrType) && !"BANK".equals(normalizedQrType)) {
            Toast.makeText(this, "Payment type must be UPI or BANK.", Toast.LENGTH_SHORT).show();
            return;
        }

        int parsedPriority;
        double parsedLimit;
        try {
            parsedPriority = Integer.parseInt(pri);
            parsedLimit = Double.parseDouble(limit);
        } catch (NumberFormatException ex) {
            Toast.makeText(this, "Invalid priority or limit amount.", Toast.LENGTH_SHORT).show();
            return;
        }

        setCreateBucketBusy(true);
        setCreateBucketStatus("Uploading QR image...");
        binding.progressBar.setVisibility(View.VISIBLE);

        uploadImageToCloudinary(selectedQrImageUri, new QrUploadCallback() {
            @Override
            public void onSuccess(String qrImageUrl) {
                CreateBucketRequest req = new CreateBucketRequest();
                req.vendorName = vendor;
                req.vendorUpiId = upi;
                req.qrImageUrl = qrImageUrl;
                req.qrType = normalizedQrType;
                req.priority = parsedPriority;
                req.limitAmount = parsedLimit;

                setCreateBucketStatus("Creating collection account...");

                repository.createBucket(req, new PaymentAdminRepository.ResultCallback<BucketDto>() {
                    @Override
                    public void onSuccess(BucketDto data) {
                        handler.post(() -> {
                            setCreateBucketBusy(false);
                            binding.progressBar.setVisibility(View.GONE);
                            Toast.makeText(PaymentAdminActivity.this, "Collection account created", Toast.LENGTH_SHORT).show();
                            if (createBucketDialog != null && createBucketDialog.isShowing()) {
                                createBucketDialog.dismiss();
                            }
                            loadCollectionAccountsData();
                        });
                    }

                    @Override
                    public void onError(String message, String code) {
                        handler.post(() -> {
                            setCreateBucketBusy(false);
                            binding.progressBar.setVisibility(View.GONE);
                            setCreateBucketStatus("Could not create account. Please retry.");
                            handleApiError(code, message);
                        });
                    }
                });
            }

            @Override
            public void onFailure(String message) {
                handler.post(() -> {
                    setCreateBucketBusy(false);
                    binding.progressBar.setVisibility(View.GONE);
                    setCreateBucketStatus("Upload failed. Please retry.");
                    Toast.makeText(PaymentAdminActivity.this, message, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showEditCollectionAccountDialog(BucketDto bucket) {
        if (bucket == null || bucket.bucketId == null || bucket.bucketId.trim().isEmpty()) return;
        if (isCollectionAccountLoading || isCreateBucketInProgress || isEditBucketInProgress) return;

        selectedEditQrImageUri = null;
        editBucketExistingQrUrl = bucket.qrImageUrl != null ? bucket.qrImageUrl.trim() : "";

        DialogCollectionAccountBinding dialogBinding = DialogCollectionAccountBinding.inflate(getLayoutInflater());
        editBucketDialogBinding = dialogBinding;

        dialogBinding.etVendorName.setText(bucket.vendorName != null ? bucket.vendorName : "");
        dialogBinding.etUpiId.setText(bucket.vendorUpiId != null ? bucket.vendorUpiId : "");

        dialogBinding.btnSelectQr.setText(R.string.dialog_bucket_replace_qr);
        dialogBinding.btnClearQr.setText(R.string.dialog_bucket_remove_new_qr);
        dialogBinding.btnClearQr.setVisibility(View.GONE);

        if (!editBucketExistingQrUrl.isEmpty()) {
            dialogBinding.ivQrPreview.setVisibility(View.VISIBLE);
            Glide.with(this)
                    .load(editBucketExistingQrUrl)
                    .centerCrop()
                    .into(dialogBinding.ivQrPreview);
        } else {
            dialogBinding.ivQrPreview.setVisibility(View.GONE);
        }

        String existingQrType = bucket.qrType != null && !bucket.qrType.trim().isEmpty()
                ? bucket.qrType.trim().toUpperCase(Locale.ROOT)
                : "UPI";
        ArrayAdapter<String> qrTypeAdapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_dropdown_item,
                new String[]{"UPI", "BANK"}
        );
        dialogBinding.etQrType.setAdapter(qrTypeAdapter);
        dialogBinding.etQrType.setText(existingQrType, false);

        dialogBinding.etPriority.setText(String.valueOf(bucket.priority));
        dialogBinding.etLimitAmount.setText(String.format(Locale.US, "%.2f", bucket.limitAmount));

        if (editBucketExistingQrUrl.isEmpty()) {
            setEditBucketStatus("No existing QR image. Select one before saving.");
        } else {
            setEditBucketStatus("Using current QR image. Select a new one to replace it.");
        }

        dialogBinding.btnSelectQr.setOnClickListener(v -> {
            if (isEditBucketInProgress) return;
            editQrImagePickerLauncher.launch("image/*");
        });

        dialogBinding.btnClearQr.setOnClickListener(v -> {
            if (isEditBucketInProgress) return;
            clearSelectedEditQrImage();
        });

        editBucketDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_bucket_edit_title)
                .setView(dialogBinding.getRoot())
                .setPositiveButton(R.string.action_save, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        editBucketDialog.setOnShowListener(dialog -> {
            Button save = editBucketDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (save != null) {
                save.setOnClickListener(v -> submitEditCollectionAccount(bucket, dialogBinding));
            }
            updateEditBucketDialogControls();
        });

        editBucketDialog.setOnDismissListener(dialog -> clearEditBucketDialogReferences());
        editBucketDialog.show();
    }

    private void submitEditCollectionAccount(BucketDto bucket, DialogCollectionAccountBinding dialogBinding) {
        String bucketId = bucket != null && bucket.bucketId != null ? bucket.bucketId.trim() : "";
        if (bucketId.isEmpty()) {
            Toast.makeText(this, "Invalid collection account selected.", Toast.LENGTH_SHORT).show();
            return;
        }

        String vendor = dialogBinding.etVendorName.getText() != null ? dialogBinding.etVendorName.getText().toString().trim() : "";
        String upi = dialogBinding.etUpiId.getText() != null ? dialogBinding.etUpiId.getText().toString().trim() : "";
        String limit = dialogBinding.etLimitAmount.getText() != null ? dialogBinding.etLimitAmount.getText().toString().trim() : "";
        String pri = dialogBinding.etPriority.getText() != null ? dialogBinding.etPriority.getText().toString().trim() : "";
        String qrTypeRaw = dialogBinding.etQrType.getText() != null ? dialogBinding.etQrType.getText().toString().trim() : "";

        dialogBinding.tilVendorName.setError(null);
        dialogBinding.tilUpiId.setError(null);
        dialogBinding.tilPriority.setError(null);
        dialogBinding.tilLimitAmount.setError(null);

        if (vendor.isEmpty() || upi.isEmpty() || limit.isEmpty() || pri.isEmpty()) {
            if (vendor.isEmpty()) dialogBinding.tilVendorName.setError("Required");
            if (upi.isEmpty()) dialogBinding.tilUpiId.setError("Required");
            if (pri.isEmpty()) dialogBinding.tilPriority.setError("Required");
            if (limit.isEmpty()) dialogBinding.tilLimitAmount.setError("Required");
            Toast.makeText(this, "Vendor, payment handle, priority and limit are required.", Toast.LENGTH_SHORT).show();
            return;
        }

        String normalizedQrType = qrTypeRaw.isEmpty() ? "UPI" : qrTypeRaw.toUpperCase(Locale.ROOT);
        if (!"UPI".equals(normalizedQrType) && !"BANK".equals(normalizedQrType)) {
            Toast.makeText(this, "Payment type must be UPI or BANK.", Toast.LENGTH_SHORT).show();
            return;
        }

        int parsedPriority;
        double parsedLimit;
        try {
            parsedPriority = Integer.parseInt(pri);
            parsedLimit = Double.parseDouble(limit);
        } catch (NumberFormatException ex) {
            Toast.makeText(this, "Invalid priority or limit amount.", Toast.LENGTH_SHORT).show();
            return;
        }

        String existingQrUrl = editBucketExistingQrUrl != null ? editBucketExistingQrUrl.trim() : "";
        if (selectedEditQrImageUri == null && existingQrUrl.isEmpty()) {
            Toast.makeText(this, "Select a QR image before saving this account.", Toast.LENGTH_SHORT).show();
            return;
        }

        setEditBucketBusy(true);
        binding.progressBar.setVisibility(View.VISIBLE);

        if (selectedEditQrImageUri != null) {
            setEditBucketStatus("Uploading new QR image...");
            uploadImageToCloudinary(selectedEditQrImageUri, new QrUploadCallback() {
                @Override
                public void onSuccess(String qrImageUrl) {
                    persistEditedBucket(bucketId, vendor, upi, qrImageUrl, normalizedQrType, parsedPriority, parsedLimit);
                }

                @Override
                public void onFailure(String message) {
                    handler.post(() -> {
                        setEditBucketBusy(false);
                        binding.progressBar.setVisibility(View.GONE);
                        setEditBucketStatus("Upload failed. Please retry.");
                        Toast.makeText(PaymentAdminActivity.this, message, Toast.LENGTH_LONG).show();
                    });
                }
            });
            return;
        }

        setEditBucketStatus("Saving collection account...");
        persistEditedBucket(bucketId, vendor, upi, existingQrUrl, normalizedQrType, parsedPriority, parsedLimit);
    }

    private void persistEditedBucket(
            String bucketId,
            String vendorName,
            String vendorUpiId,
            String qrImageUrl,
            String qrType,
            int priority,
            double limitAmount
    ) {
        UpdateBucketRequest request = new UpdateBucketRequest();
        request.vendorName = vendorName;
        request.vendorUpiId = vendorUpiId;
        request.qrImageUrl = qrImageUrl;
        request.qrType = qrType;
        request.priority = priority;
        request.limitAmount = limitAmount;

        repository.updateBucket(bucketId, request, new PaymentAdminRepository.ResultCallback<BucketDto>() {
            @Override
            public void onSuccess(BucketDto data) {
                handler.post(() -> {
                    setEditBucketBusy(false);
                    binding.progressBar.setVisibility(View.GONE);
                    Toast.makeText(PaymentAdminActivity.this, "Collection account updated", Toast.LENGTH_SHORT).show();
                    if (editBucketDialog != null && editBucketDialog.isShowing()) {
                        editBucketDialog.dismiss();
                    }
                    loadCollectionAccountsData();
                });
            }

            @Override
            public void onError(String message, String code) {
                handler.post(() -> {
                    setEditBucketBusy(false);
                    binding.progressBar.setVisibility(View.GONE);
                    setEditBucketStatus("Could not update account. Please retry.");
                    handleApiError(code, message);
                });
            }
        });
    }

    private void uploadImageToCloudinary(Uri imageUri, QrUploadCallback callback) {
        MediaManager.get().upload(imageUri)
                .unsigned(BuildConfig.CLOUDINARY_UPLOAD_PRESET)
                .option("resource_type", "image")
                .callback(new UploadCallback() {
                    @Override
                    public void onStart(String requestId) {
                    }

                    @Override
                    public void onProgress(String requestId, long bytes, long totalBytes) {
                    }

                    @Override
                    public void onSuccess(String requestId, Map resultData) {
                        Object value = resultData.get("secure_url");
                        String uploadedUrl = value != null ? String.valueOf(value).trim() : "";
                        if (uploadedUrl.isEmpty()) {
                            callback.onFailure("Upload completed without a valid image URL.");
                            return;
                        }
                        callback.onSuccess(uploadedUrl);
                    }

                    @Override
                    public void onError(String requestId, ErrorInfo error) {
                        String message = error != null && error.getDescription() != null
                                ? error.getDescription()
                                : "Image upload failed.";
                        callback.onFailure(message);
                    }

                    @Override
                    public void onReschedule(String requestId, ErrorInfo error) {
                    }
                })
                .dispatch();
    }

    private void tryExtractUpiIdFromQr(Uri uri, EditText upiInput, QrStatusCallback statusCallback) {
        InputImage image;
        try {
            image = InputImage.fromFilePath(this, uri);
        } catch (IOException e) {
            if (statusCallback != null) {
                statusCallback.onStatus("Could not read QR image. Enter UPI ID manually.");
            }
            return;
        }

        BarcodeScanner scanner = BarcodeScanning.getClient();
        scanner.process(image)
                .addOnSuccessListener(barcodes -> {
                    String extractedUpiId = extractUpiIdFromBarcodes(barcodes);
                    if (extractedUpiId == null) {
                        if (statusCallback != null) {
                            statusCallback.onStatus("Could not detect a UPI ID from QR. Enter UPI ID manually.");
                        }
                        return;
                    }

                    if (upiInput == null) {
                        return;
                    }

                    String existingUpi = upiInput.getText().toString().trim();
                    if (existingUpi.isEmpty()) {
                        upiInput.setText(extractedUpiId);
                        if (statusCallback != null) {
                            statusCallback.onStatus("UPI detected and auto-filled from QR.");
                        }
                        return;
                    }

                    if (!existingUpi.equalsIgnoreCase(extractedUpiId)) {
                        if (statusCallback != null) {
                            statusCallback.onStatus("UPI detected from QR, keeping your current manual UPI value.");
                        }
                    } else {
                        if (statusCallback != null) {
                            statusCallback.onStatus("UPI detected from QR.");
                        }
                    }
                })
                .addOnFailureListener(error -> {
                    if (statusCallback != null) {
                        statusCallback.onStatus("Could not scan QR. Enter UPI ID manually.");
                    }
                })
                .addOnCompleteListener(task -> scanner.close());
    }

    private String extractUpiIdFromBarcodes(List<Barcode> barcodes) {
        if (barcodes == null || barcodes.isEmpty()) return null;

        for (Barcode barcode : barcodes) {
            String extracted = extractUpiIdFromRawValue(barcode != null ? barcode.getRawValue() : null);
            if (extracted != null) {
                return extracted;
            }
        }

        return null;
    }

    private String extractUpiIdFromRawValue(String rawValue) {
        if (rawValue == null) return null;

        String text = rawValue.trim();
        if (text.isEmpty()) return null;

        if (text.startsWith("upi://pay")) {
            String pa = Uri.parse(text).getQueryParameter("pa");
            if (PaymentAdminHelper.isValidUpiId(pa)) {
                return pa.trim();
            }
        }

        String[] queryTokens = text.split("[?&]");
        for (String token : queryTokens) {
            if (token == null || !token.startsWith("pa=")) continue;
            String candidate = Uri.decode(token.substring(3));
            if (PaymentAdminHelper.isValidUpiId(candidate)) {
                return candidate.trim();
            }
        }

        if (PaymentAdminHelper.isValidUpiId(text)) {
            return text;
        }

        return null;
    }

    private void clearSelectedQrImage() {
        selectedQrImageUri = null;
        if (createBucketDialogBinding != null) {
            createBucketDialogBinding.ivQrPreview.setImageDrawable(null);
            createBucketDialogBinding.ivQrPreview.setVisibility(View.GONE);
            createBucketDialogBinding.btnClearQr.setVisibility(View.GONE);
        }
        setCreateBucketStatus("No QR image selected.");
        updateCreateBucketDialogControls();
    }

    private void setCreateBucketStatus(String message) {
        if (createBucketDialogBinding == null) return;
        String text = message != null ? message.trim() : "";
        if (text.isEmpty()) {
            createBucketDialogBinding.tvQrStatus.setVisibility(View.GONE);
            createBucketDialogBinding.tvQrStatus.setText("");
            return;
        }
        createBucketDialogBinding.tvQrStatus.setVisibility(View.VISIBLE);
        createBucketDialogBinding.tvQrStatus.setText(text);
    }

    private void setCreateBucketBusy(boolean busy) {
        isCreateBucketInProgress = busy;
        updateCreateBucketDialogControls();
    }

    private void updateCreateBucketDialogControls() {
        if (createBucketDialog != null) {
            Button positive = createBucketDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) {
                positive.setEnabled(!isCreateBucketInProgress);
            }

            Button negative = createBucketDialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (negative != null) {
                negative.setEnabled(!isCreateBucketInProgress);
            }

            createBucketDialog.setCancelable(!isCreateBucketInProgress);
            createBucketDialog.setCanceledOnTouchOutside(!isCreateBucketInProgress);
        }

        if (createBucketDialogBinding != null) {
            boolean enabled = !isCreateBucketInProgress;
            createBucketDialogBinding.btnSelectQr.setEnabled(enabled);
            createBucketDialogBinding.btnClearQr.setEnabled(enabled);
            createBucketDialogBinding.btnClearQr.setVisibility(selectedQrImageUri == null ? View.GONE : View.VISIBLE);
            createBucketDialogBinding.etVendorName.setEnabled(enabled);
            createBucketDialogBinding.etUpiId.setEnabled(enabled);
            createBucketDialogBinding.etQrType.setEnabled(enabled);
            createBucketDialogBinding.etPriority.setEnabled(enabled);
            createBucketDialogBinding.etLimitAmount.setEnabled(enabled);
        }
    }

    private void clearCreateBucketDialogReferences() {
        createBucketDialog = null;
        createBucketDialogBinding = null;
        selectedQrImageUri = null;
        isCreateBucketInProgress = false;
    }

    private void clearSelectedEditQrImage() {
        selectedEditQrImageUri = null;

        if (editBucketDialogBinding != null) {
            if (editBucketExistingQrUrl != null && !editBucketExistingQrUrl.trim().isEmpty()) {
                editBucketDialogBinding.ivQrPreview.setVisibility(View.VISIBLE);
                Glide.with(this)
                        .load(editBucketExistingQrUrl)
                        .centerCrop()
                        .into(editBucketDialogBinding.ivQrPreview);
            } else {
                editBucketDialogBinding.ivQrPreview.setImageDrawable(null);
                editBucketDialogBinding.ivQrPreview.setVisibility(View.GONE);
            }
            editBucketDialogBinding.btnClearQr.setVisibility(View.GONE);
        }

        if (editBucketExistingQrUrl != null && !editBucketExistingQrUrl.trim().isEmpty()) {
            setEditBucketStatus("Reverted to existing QR image.");
        } else {
            setEditBucketStatus("No QR image selected.");
        }

        updateEditBucketDialogControls();
    }

    private void setEditBucketStatus(String message) {
        if (editBucketDialogBinding == null) return;
        String text = message != null ? message.trim() : "";
        if (text.isEmpty()) {
            editBucketDialogBinding.tvQrStatus.setVisibility(View.GONE);
            editBucketDialogBinding.tvQrStatus.setText("");
            return;
        }
        editBucketDialogBinding.tvQrStatus.setVisibility(View.VISIBLE);
        editBucketDialogBinding.tvQrStatus.setText(text);
    }

    private void setEditBucketBusy(boolean busy) {
        isEditBucketInProgress = busy;
        updateEditBucketDialogControls();
    }

    private void updateEditBucketDialogControls() {
        if (editBucketDialog != null) {
            Button positive = editBucketDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positive != null) {
                positive.setEnabled(!isEditBucketInProgress);
            }

            Button negative = editBucketDialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (negative != null) {
                negative.setEnabled(!isEditBucketInProgress);
            }

            editBucketDialog.setCancelable(!isEditBucketInProgress);
            editBucketDialog.setCanceledOnTouchOutside(!isEditBucketInProgress);
        }

        if (editBucketDialogBinding != null) {
            boolean enabled = !isEditBucketInProgress;
            editBucketDialogBinding.btnSelectQr.setEnabled(enabled);
            editBucketDialogBinding.btnClearQr.setEnabled(enabled);
            editBucketDialogBinding.btnClearQr.setVisibility(selectedEditQrImageUri == null ? View.GONE : View.VISIBLE);
            editBucketDialogBinding.etVendorName.setEnabled(enabled);
            editBucketDialogBinding.etUpiId.setEnabled(enabled);
            editBucketDialogBinding.etQrType.setEnabled(enabled);
            editBucketDialogBinding.etPriority.setEnabled(enabled);
            editBucketDialogBinding.etLimitAmount.setEnabled(enabled);
        }
    }

    private void clearEditBucketDialogReferences() {
        editBucketDialog = null;
        editBucketDialogBinding = null;
        selectedEditQrImageUri = null;
        editBucketExistingQrUrl = null;
        isEditBucketInProgress = false;
    }

    @Override
    public void onEditBucket(BucketDto bucket) {
        showEditCollectionAccountDialog(bucket);
    }

    @Override
    public void onOpenBucketOrders(BucketDto bucket) {
        openBucketOrders(bucket);
    }

    @Override
    public void onToggleBucketStatus(BucketDto bucket) {
        if (bucket == null || bucket.bucketId == null) return;
        String current = bucket.status != null ? bucket.status.toUpperCase(Locale.ROOT) : "";
        String target = "ACTIVE".equals(current) ? "PAUSED" : "ACTIVE";

        binding.progressBar.setVisibility(View.VISIBLE);
        repository.updateBucketStatus(bucket.bucketId, target, new PaymentAdminRepository.ResultCallback<BucketDto>() {
            @Override
            public void onSuccess(BucketDto data) {
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentAdminActivity.this, "Collection account status updated: " + target, Toast.LENGTH_SHORT).show();
                loadCollectionAccountsData();
            }

            @Override
            public void onError(String message, String code) {
                binding.progressBar.setVisibility(View.GONE);
                handleApiError(code, message);
            }
        });
    }

    @Override
    public void onReconcile(PaymentOrderItem item) {
        confirm(item, "RECONCILE");
    }

    @Override
    public void onDispute(PaymentOrderItem item) {
        confirm(item, "DISPUTE");
    }

    @Override
    public void onReopen(PaymentOrderItem item) {
        if (item == null || item.orderId == null) return;
        binding.progressBar.setVisibility(View.VISIBLE);
        repository.reopenOrder(item.orderId, new PaymentAdminRepository.ResultCallback<ReopenResult>() {
            @Override
            public void onSuccess(ReopenResult data) {
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentAdminActivity.this, "Order reopened", Toast.LENGTH_SHORT).show();
                loadInitial();
            }

            @Override
            public void onError(String message, String code) {
                binding.progressBar.setVisibility(View.GONE);
                handleApiError(code, message);
            }
        });
    }

    @Override
    public void onUnresolve(PaymentOrderItem item) {
        if (item == null || item.orderId == null) return;
        binding.progressBar.setVisibility(View.VISIBLE);
        repository.unresolveOrder(item.orderId, new PaymentAdminRepository.ResultCallback<ReopenResult>() {
            @Override
            public void onSuccess(ReopenResult data) {
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentAdminActivity.this, "Order moved back to review", Toast.LENGTH_SHORT).show();
                loadInitial();
            }

            @Override
            public void onError(String message, String code) {
                binding.progressBar.setVisibility(View.GONE);
                handleApiError(code, message);
            }
        });
    }

    @Override
    public void onOrderClick(PaymentOrderItem item) {
        if (item == null || item.orderId == null || item.orderId.trim().isEmpty()) {
            return;
        }

        Intent intent = new Intent(this, PaymentDetailActivity.class);
        intent.putExtra(PaymentDetailActivity.EXTRA_ORDER_ID, item.orderId);
        intent.putExtra(PaymentDetailActivity.EXTRA_STORE_HANDLE, storeHandleScope);
        if (item.bucketId != null && !item.bucketId.trim().isEmpty()) {
            intent.putExtra(PaymentDetailActivity.EXTRA_BUCKET_ID, item.bucketId);
        }
        MotionHelper.startActivityTransition(this, intent);
    }

    private void confirm(PaymentOrderItem item, String action) {
        if (item == null || item.orderId == null) return;
        binding.progressBar.setVisibility(View.VISIBLE);
        repository.confirmOrder(item.orderId, action, new PaymentAdminRepository.ResultCallback<AdminConfirmResult>() {
            @Override
            public void onSuccess(AdminConfirmResult data) {
                binding.progressBar.setVisibility(View.GONE);
                Toast.makeText(PaymentAdminActivity.this, "Order updated: " + action, Toast.LENGTH_SHORT).show();
                loadInitial();
            }

            @Override
            public void onError(String message, String code) {
                binding.progressBar.setVisibility(View.GONE);
                handleApiError(code, message);
            }
        });
    }

    private void handleApiError(String code, String fallbackMessage) {
        String friendly = PaymentAdminHelper.mapErrorCode(code, fallbackMessage);
        Toast.makeText(this, friendly, Toast.LENGTH_LONG).show();

        if ("UNAUTHORIZED".equals(code) || "FORBIDDEN".equals(code)) {
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(this, SignInActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        // Listeners are already stopped in onStop(), but guard against edge cases.
        stopRealtimeOrderListeners();
        if (bucketListener != null) {
            bucketListener.remove();
            bucketListener = null;
        }
        handler.removeCallbacksAndMessages(null);
        if (createBucketDialog != null && createBucketDialog.isShowing()) {
            createBucketDialog.dismiss();
        }
        if (editBucketDialog != null && editBucketDialog.isShowing()) {
            editBucketDialog.dismiss();
        }
        clearCreateBucketDialogReferences();
        clearEditBucketDialogReferences();
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
