package com.easysell;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.easysell.databinding.ActivityOrdersBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.SearchFilterHelper;
import com.easysell.utils.SellerTabNavHelper;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class OrdersActivity extends AppCompatActivity implements OrderAdapter.OnOrderClickListener {

    private static final String TAG = "OrdersActivity";
    private ActivityOrdersBinding binding;
    private FirebaseFirestore db;
    private OrderAdapter adapter;
    private ListenerRegistration ordersListener;
    private String currentSellerId;
    private String currentStatusFilter = "All";
    private String currentSearchQuery = "";
    private final List<Order> loadedOrders = new ArrayList<>();
    private final String[] baseTabLabels = { "All", "Placed", "Processing", "Shipped", "Delivered", "Cancelled" };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableLight(this);
        binding = ActivityOrdersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        db = FirebaseFirestore.getInstance();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "User not signed in.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        currentSellerId = user.getUid();

        setupRecyclerView();
        setupSearchInput();
        setupTabs();
        SellerTabNavHelper.setup(
                this,
                binding.bottomNavInclude.sellerBottomNav,
                R.id.nav_orders,
                null,
                () -> binding.ordersRecyclerView.smoothScrollToPosition(0)
        );
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null) {
            SellerTabNavHelper.syncSelected(binding.bottomNavInclude.sellerBottomNav, R.id.nav_orders);
        }
    }

    private void setupSearchInput() {
        MotionHelper.bindSearchInput(
                binding.ordersSearchInput,
                binding.ordersClearSearch,
                null,
                query -> {
                    currentSearchQuery = query;
                    renderFilteredOrders();
                }
        );
    }

    private void setupRecyclerView() {
        adapter = new OrderAdapter(new ArrayList<>(), this);
        binding.ordersRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        binding.ordersRecyclerView.setAdapter(adapter);
        MotionHelper.configureRecyclerItemAnimator(binding.ordersRecyclerView);
        MotionHelper.scheduleRecyclerEntrance(binding.ordersRecyclerView);
    }

    private void setupTabs() {
        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                MotionHelper.hapticTap(binding.tabLayout);
                int position = tab.getPosition();
                currentStatusFilter = (position >= 0 && position < baseTabLabels.length)
                        ? baseTabLabels[position]
                        : "All";
                attachOrdersListener();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        attachOrdersListener();
    }

    @Override
    protected void onStop() {
        super.onStop();
        detachOrdersListener();
    }

    private void attachOrdersListener() {
        if (currentSellerId == null) {
            return;
        }

        detachOrdersListener();

        MotionHelper.startShimmer(binding.skeletonLoading.getRoot());
        MotionHelper.crossfade(null, binding.ordersRecyclerView);
        MotionHelper.crossfade(null, binding.emptyOrdersView);

        Query query = db.collectionGroup("orders")
                .whereEqualTo("sellerId", currentSellerId);

        if (!"All".equals(currentStatusFilter)) {
            query = query.whereEqualTo("status", currentStatusFilter);
        }

        query = query.orderBy("orderDate", Query.Direction.DESCENDING);

        ordersListener = query.addSnapshotListener(new EventListener<QuerySnapshot>() {
            @Override
            public void onEvent(@Nullable QuerySnapshot snapshots,
                                @Nullable FirebaseFirestoreException e) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                if (e != null) {
                    Log.w(TAG, "Orders listen failed.", e);
                    if (e.getCode() == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        Log.e(TAG, "INDEX MISSING: Check Logcat for link.");
                        Toast.makeText(OrdersActivity.this, "Setup required: Check logs for Index link.",
                                Toast.LENGTH_LONG).show();
                    }
                    binding.emptyText.setText(R.string.orders_load_error);
                    MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
                    MotionHelper.crossfade(binding.emptyOrdersView, binding.ordersRecyclerView);
                    return;
                }

                List<Order> newOrders = new ArrayList<>();
                if (snapshots != null && !snapshots.isEmpty()) {
                    for (int i = 0; i < snapshots.size(); i++) {
                        Order order = snapshots.getDocuments().get(i).toObject(Order.class);
                        if (order != null) {
                            order.setId(snapshots.getDocuments().get(i).getId());
                            newOrders.add(order);
                        }
                    }
                }

                loadedOrders.clear();
                loadedOrders.addAll(newOrders);
                updateActiveTabCount(newOrders.size());
                renderFilteredOrders();
            }
        });
    }

    private void updateActiveTabCount(int count) {
        int selectedPos = binding.tabLayout.getSelectedTabPosition();
        for (int i = 0; i < binding.tabLayout.getTabCount() && i < baseTabLabels.length; i++) {
            TabLayout.Tab tab = binding.tabLayout.getTabAt(i);
            if (tab != null) {
                if (i == selectedPos) {
                    tab.setText(getString(R.string.orders_tab_count_format, baseTabLabels[i], count));
                } else {
                    tab.setText(baseTabLabels[i]);
                }
            }
        }
    }

    private void renderFilteredOrders() {
        List<Order> filtered = SearchFilterHelper.filterOrders(loadedOrders, currentSearchQuery);

        adapter.submitList(filtered);
        MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());

        if (!filtered.isEmpty()) {
            MotionHelper.crossfade(binding.ordersRecyclerView, binding.emptyOrdersView);
        } else {
            if (!currentSearchQuery.isEmpty()) {
                binding.emptyText.setText(getString(R.string.orders_empty_search, currentSearchQuery));
            } else {
                binding.emptyText.setText(getString(R.string.orders_empty_filtered, currentStatusFilter));
            }
            MotionHelper.crossfade(binding.emptyOrdersView, binding.ordersRecyclerView);
        }
    }

    private void detachOrdersListener() {
        if (ordersListener != null) {
            ordersListener.remove();
            ordersListener = null;
        }
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onOrderClick(Order order) {
        if (order == null) {
            return;
        }
        Intent intent = new Intent(this, OrderDetailActivity.class);
        intent.putExtra("ORDER_ID", order.getId());
        intent.putExtra("CATALOGUE_ID", order.getCatalogueId());
        MotionHelper.startActivityTransition(this, intent);
    }
}
