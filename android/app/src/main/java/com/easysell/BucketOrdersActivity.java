package com.easysell;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.easysell.databinding.ActivityBucketOrdersBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.utils.EdgeToEdgeHelper;
import com.google.firebase.firestore.ListenerRegistration;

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
            getSupportActionBar().setTitle("Collection Account Orders");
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
        binding.recyclerBucketOrders.setItemAnimator(null); // Prevent flicker during full reloads

        binding.buttonRetry.setOnClickListener(v -> loadBucketOrders());
        showBucketSummary();
        // Don't call loadBucketOrders() here — onStart() handles the first load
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

        binding.progressBar.setVisibility(View.VISIBLE);
        bucketOrdersListener = repository.subscribeBucketOrders(storeHandle, bucketId, new PaymentAdminRepository.ResultCallback<List<Order>>() {
            @Override
            public void onSuccess(List<Order> data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.progressBar.setVisibility(View.GONE);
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
                    adapter.notifyDataSetChanged();
                    updateEmptyState();
                });
            }

            @Override
            public void onError(String message, String code) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.progressBar.setVisibility(View.GONE);
                    binding.emptyState.setVisibility(View.VISIBLE);
                    binding.recyclerBucketOrders.setVisibility(View.GONE);
                    binding.emptyTitle.setText(message != null ? message : "Unable to load orders.");
                    binding.emptyHint.setText(code != null ? code : "");
                });
            }
        });
    }

    private void showBucketSummary() {
        binding.textBucketTitle.setText(bucketVendorName.isEmpty() ? "Collection Account" : bucketVendorName);
        if (bucketVendorUpi.isEmpty()) {
            binding.textBucketSubtitle.setText(bucketId);
        } else {
            binding.textBucketSubtitle.setText(bucketVendorUpi + " • " + bucketId);
        }
        binding.textBucketMeta.setText(String.format(Locale.getDefault(), "Limit %.2f • Reserved %.2f • Collected %.2f", bucketLimitAmount, bucketReservedAmount, bucketCollectedAmount));
    }

    private void refreshBucketSummary() {
        if (bucketId.isEmpty()) return;

        repository.getBucketById(bucketId, new PaymentAdminRepository.ResultCallback<BucketDto>() {
            @Override
            public void onSuccess(BucketDto bucket) {
                if (bucket == null) return;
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

    private void updateEmptyState() {
        boolean empty = orders.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recyclerBucketOrders.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            binding.emptyTitle.setText("No orders found for this collection account");
            binding.emptyHint.setText("When buyers pay into this account, the orders will appear here.");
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
        startActivity(intent);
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