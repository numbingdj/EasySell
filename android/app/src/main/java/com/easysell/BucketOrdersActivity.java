package com.easysell;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.easysell.databinding.ActivityBucketOrdersBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.SearchFilterHelper;
import com.google.android.material.color.MaterialColors;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class BucketOrdersActivity extends AppCompatActivity implements OrderAdapter.OnOrderClickListener {

    public static final String EXTRA_STORE_HANDLE = "EXTRA_STORE_HANDLE";
    public static final String EXTRA_BUCKET_ID = "EXTRA_BUCKET_ID";
    public static final String EXTRA_BUCKET_VENDOR_NAME = "EXTRA_BUCKET_VENDOR_NAME";
    public static final String EXTRA_BUCKET_VENDOR_UPI = "EXTRA_BUCKET_VENDOR_UPI";
    public static final String EXTRA_BUCKET_LIMIT_AMOUNT = "EXTRA_BUCKET_LIMIT_AMOUNT";
    public static final String EXTRA_BUCKET_RESERVED_AMOUNT = "EXTRA_BUCKET_RESERVED_AMOUNT";
    public static final String EXTRA_BUCKET_COLLECTED_AMOUNT = "EXTRA_BUCKET_COLLECTED_AMOUNT";

    private ActivityBucketOrdersBinding binding;
    private final List<Order> orders = new ArrayList<>();
    private String currentSearchQuery = "";
    private OrderAdapter adapter;
    private PaymentAdminRepository repository;
    private ListenerRegistration bucketOrdersListener;
    private String storeHandle;
    private String bucketId;
    private String bucketVendorName;
    private String bucketVendorUpi;
    private double bucketLimitAmount;
    private double bucketReservedAmount;
    private double bucketCollectedAmount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityBucketOrdersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.recyclerBucketOrders);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.bucket_orders_title);
        }

        storeHandle = normalize(getIntent().getStringExtra(EXTRA_STORE_HANDLE));
        bucketId = normalize(getIntent().getStringExtra(EXTRA_BUCKET_ID));
        bucketVendorName = normalize(getIntent().getStringExtra(EXTRA_BUCKET_VENDOR_NAME));
        bucketVendorUpi = normalize(getIntent().getStringExtra(EXTRA_BUCKET_VENDOR_UPI));
        bucketLimitAmount = getIntent().getDoubleExtra(EXTRA_BUCKET_LIMIT_AMOUNT, 0d);
        bucketReservedAmount = getIntent().getDoubleExtra(EXTRA_BUCKET_RESERVED_AMOUNT, 0d);
        bucketCollectedAmount = getIntent().getDoubleExtra(EXTRA_BUCKET_COLLECTED_AMOUNT, 0d);

        repository = new PaymentAdminRepository();
        adapter = new OrderAdapter(orders, this);

        binding.recyclerBucketOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerBucketOrders.setAdapter(adapter);
        binding.recyclerBucketOrders.setHasFixedSize(true);
        MotionHelper.configureRecyclerItemAnimator(binding.recyclerBucketOrders);

        binding.swipeRefresh.setColorSchemeColors(MaterialColors.getColor(
                binding.swipeRefresh, androidx.appcompat.R.attr.colorPrimary));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            refreshBucketSummary();
            loadBucketOrders();
        });

        MotionHelper.bindSearchInput(
                binding.searchBar.searchInput,
                binding.searchBar.clearSearch,
                getString(R.string.bucket_orders_search_hint),
                query -> {
                    currentSearchQuery = query;
                    renderFilteredOrders();
                }
        );

        binding.buttonRetry.setOnClickListener(v -> loadBucketOrders());
        showBucketSummary();
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshBucketSummary();
        loadBucketOrders();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (bucketOrdersListener != null) {
            bucketOrdersListener.remove();
            bucketOrdersListener = null;
        }
    }

    private void loadBucketOrders() {
        if (bucketOrdersListener != null) {
            bucketOrdersListener.remove();
            bucketOrdersListener = null;
        }

        if (storeHandle.isEmpty() || bucketId.isEmpty()) {
            Toast.makeText(this, "Missing collection account scope.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (!binding.swipeRefresh.isRefreshing()) {
            MotionHelper.startShimmer(binding.skeletonLoading.getRoot());
        }
        MotionHelper.crossfade(null, binding.recyclerBucketOrders);
        MotionHelper.crossfade(null, binding.emptyState);

        bucketOrdersListener = repository.subscribeBucketOrders(storeHandle, bucketId, new PaymentAdminRepository.ResultCallback<List<Order>>() {
            @Override
            public void onSuccess(List<Order> data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    orders.clear();
                    if (data != null) {
                        String filterOrderId = getIntent().getStringExtra("FILTER_ORDER_ID");
                        if (filterOrderId != null && !filterOrderId.isEmpty()) {
                            for (Order o : data) {
                                if (filterOrderId.equals(o.getId())) {
                                    orders.add(o);
                                    break;
                                }
                            }
                        } else {
                            orders.addAll(data);
                        }
                    }
                    renderFilteredOrders();
                });
            }

            @Override
            public void onError(String message, String code) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.swipeRefresh.setRefreshing(false);
                    MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                    binding.emptyTitle.setText(message != null ? message : getString(R.string.orders_load_error));
                    binding.emptyHint.setText(code != null ? code : "");
                    MotionHelper.crossfade(binding.emptyState, binding.recyclerBucketOrders);
                });
            }
        });
    }

    private void showBucketSummary() {
        binding.textBucketTitle.setText(bucketVendorName.isEmpty() ? getString(R.string.payment_detail_bucket_title) : bucketVendorName);
        if (bucketVendorUpi.isEmpty()) {
            binding.textBucketSubtitle.setText(bucketId);
        } else {
            binding.textBucketSubtitle.setText(
                    getString(R.string.bucket_orders_subtitle_format, bucketVendorUpi, bucketId)
            );
        }
        NumberFormat currency = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        binding.textBucketMeta.setText(getString(
                R.string.bucket_orders_meta_format,
                getString(R.string.payment_bucket_label_limit),
                currency.format(bucketLimitAmount),
                getString(R.string.payment_bucket_label_reserved),
                currency.format(bucketReservedAmount),
                getString(R.string.payment_bucket_label_collected),
                currency.format(bucketCollectedAmount)
        ));
    }

    private void refreshBucketSummary() {
        if (bucketId.isEmpty()) return;

        repository.getBucketById(bucketId, new PaymentAdminRepository.ResultCallback<BucketDto>() {
            @Override
            public void onSuccess(BucketDto bucket) {
                if (bucket == null || isFinishing() || isDestroyed()) return;
                bucketVendorName = normalize(bucket.vendorName);
                bucketVendorUpi = normalize(bucket.vendorUpiId);
                bucketLimitAmount = bucket.limitAmount;
                bucketReservedAmount = bucket.reservedAmount;
                bucketCollectedAmount = bucket.collectedAmount;
                showBucketSummary();
            }

            @Override
            public void onError(String message, String code) {
                // Keep existing summary values if refresh fails.
            }
        });
    }

    private void renderFilteredOrders() {
        List<Order> filtered = SearchFilterHelper.filterOrders(orders, currentSearchQuery);
        adapter.submitList(filtered);
        binding.swipeRefresh.setRefreshing(false);
        MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
        if (filtered.isEmpty()) {
            if (!currentSearchQuery.isEmpty()) {
                binding.emptyTitle.setText(getString(R.string.bucket_orders_search_empty, currentSearchQuery));
                binding.emptyHint.setText("");
            } else {
                binding.emptyTitle.setText(R.string.bucket_orders_empty_title);
                binding.emptyHint.setText(R.string.bucket_orders_empty_hint);
            }
            MotionHelper.crossfade(binding.emptyState, binding.recyclerBucketOrders);
        } else {
            MotionHelper.crossfade(binding.recyclerBucketOrders, binding.emptyState);
        }
    }

    private String normalize(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    @Override
    public void onOrderClick(Order order) {
        if (order == null || order.getId() == null || order.getId().trim().isEmpty()) {
            return;
        }

        Intent intent = new Intent(this, OrderDetailActivity.class);
        intent.putExtra("ORDER_ID", order.getId());
        intent.putExtra("IS_PAYMENT_ORDER", true);
        MotionHelper.startActivityTransition(this, intent);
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
