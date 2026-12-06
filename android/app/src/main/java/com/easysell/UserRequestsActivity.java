package com.easysell;

import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.easysell.databinding.ActivityUserRequestsBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.SearchFilterHelper;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class UserRequestsActivity extends AppCompatActivity implements UserRequestAdapter.OnRequestActionListener {

    private static final String TAG = "UserRequestsActivity";
    private ActivityUserRequestsBinding binding;
    private FirebaseFirestore db;
    private UserRequestAdapter adapter;
    private final List<UserRequest> requestList = new ArrayList<>();
    private String currentFilterStatus = "pending"; // Default tab
    private String currentSearchQuery = "";
    private String currentStoreHandle = "";
    private int queryGen = 0; // prevents stale callbacks from overwriting

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityUserRequestsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.recyclerRequests);

        // Setup Toolbar
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        db = FirebaseFirestore.getInstance();
        adapter = new UserRequestAdapter(requestList, this);

        binding.recyclerRequests.setLayoutManager(new LinearLayoutManager(this));
        binding.recyclerRequests.setAdapter(adapter);
        MotionHelper.configureRecyclerItemAnimator(binding.recyclerRequests);
        MotionHelper.scheduleRecyclerEntrance(binding.recyclerRequests);

        binding.swipeRefresh.setColorSchemeColors(MaterialColors.getColor(
                binding.swipeRefresh, androidx.appcompat.R.attr.colorPrimary));
        binding.swipeRefresh.setOnRefreshListener(() -> {
            if (currentStoreHandle.isEmpty()) {
                fetchStoreHandleAndLoad();
            } else {
                loadRequests(currentFilterStatus);
            }
        });

        MotionHelper.bindSearchInput(
                binding.searchBar.searchInput,
                binding.searchBar.clearSearch,
                getString(R.string.req_search_hint),
                query -> {
                    currentSearchQuery = query;
                    renderFilteredRequests();
                }
        );

        // Fetch seller's store handle before loading requests
        fetchStoreHandleAndLoad();

        // Handle Tab Selection
        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                MotionHelper.hapticTap(binding.tabLayout);
                int position = tab.getPosition();
                switch (position) {
                    case 0:
                        currentFilterStatus = "pending";
                        break;
                    case 1:
                        currentFilterStatus = "approved";
                        break;
                    case 2:
                        currentFilterStatus = "rejected";
                        break;
                }
                loadRequests(currentFilterStatus);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }

    private void showLoadingState() {
        if (!binding.swipeRefresh.isRefreshing()) {
            MotionHelper.startShimmer(binding.skeletonLoading.getRoot());
        }
        MotionHelper.crossfade(null, binding.recyclerRequests);
        MotionHelper.crossfade(null, binding.emptyView);
    }

    private void showContentState() {
        binding.swipeRefresh.setRefreshing(false);
        MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
        MotionHelper.crossfade(binding.recyclerRequests, binding.emptyView);
    }

    private void showEmptyState() {
        binding.swipeRefresh.setRefreshing(false);
        MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
        MotionHelper.crossfade(binding.emptyView, binding.recyclerRequests);
    }

    private void fetchStoreHandleAndLoad() {
        showLoadingState();
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            finish();
            return;
        }
        String currentUserId = FirebaseAuth.getInstance().getCurrentUser().getUid();

        db.collection("users").document(currentUserId).get().addOnSuccessListener(doc -> {
            if (isFinishing() || isDestroyed()) return;
            String handle = doc.exists() ? doc.getString("storeHandle") : null;
            if (handle != null && !handle.trim().isEmpty()) {
                currentStoreHandle = handle.trim().toLowerCase(Locale.ROOT);
                loadRequests("pending");
            } else {
                binding.emptyViewText.setText(R.string.requests_store_handle_missing);
                binding.emptyViewSubtitle.setText(R.string.req_empty_subtitle_missing_handle);
                showEmptyState();
            }
        }).addOnFailureListener(e -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, R.string.requests_profile_load_error, Toast.LENGTH_SHORT).show();
            Log.e(TAG, "Error fetching store handle", e);
            binding.emptyViewText.setText(R.string.requests_profile_load_error);
            binding.emptyViewSubtitle.setText(R.string.req_empty_subtitle_missing_handle);
            showEmptyState();
        });
    }

    private void loadRequests(String status) {
        if (currentStoreHandle == null || currentStoreHandle.isEmpty())
            return;

        final int gen = ++queryGen;
        showLoadingState();

        db.collection("store_access_requests")
                .whereEqualTo("storeHandle", currentStoreHandle)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (isFinishing() || isDestroyed() || gen != queryGen) return;

                    requestList.clear();

                    if (!queryDocumentSnapshots.isEmpty()) {
                        for (DocumentSnapshot doc : queryDocumentSnapshots) {
                            UserRequest req = doc.toObject(UserRequest.class);
                            if (req != null) {
                                if (req.getUid() == null) {
                                    String docId = doc.getId();
                                    if (docId.contains("_"))
                                        req.setUid(docId.split("_")[0]);
                                }

                                // IN-MEMORY FILTERING
                                if (status.equals(req.getStatus())) {
                                    requestList.add(req);
                                }
                            }
                        }

                        // IN-MEMORY SORTING (DESCENDING by createdAt)
                        requestList.sort((r1, r2) -> {
                            if (r1.getCreatedAt() == null && r2.getCreatedAt() == null)
                                return 0;
                            if (r1.getCreatedAt() == null)
                                return 1;
                            if (r2.getCreatedAt() == null)
                                return -1;
                            return r2.getCreatedAt().compareTo(r1.getCreatedAt());
                        });
                    }

                    renderFilteredRequests();
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed() || gen != queryGen) return;
                    Log.e(TAG, "Error loading requests", e);
                    Toast.makeText(this, R.string.requests_data_load_error, Toast.LENGTH_SHORT).show();
                    binding.emptyViewText.setText(R.string.requests_data_load_error);
                    showEmptyState();
                });
    }

    private void renderFilteredRequests() {
        List<UserRequest> filtered = SearchFilterHelper.filterUserRequests(requestList, currentSearchQuery);
        adapter.updateList(filtered, currentFilterStatus);
        if (filtered.isEmpty()) {
            if (!currentSearchQuery.isEmpty()) {
                binding.emptyViewText.setText(getString(R.string.req_search_empty, currentSearchQuery));
                binding.emptyViewSubtitle.setText("");
                showEmptyState();
            } else {
                showEmptyView(currentFilterStatus);
            }
        } else {
            showContentState();
        }
    }

    private void showEmptyView(String status) {
        if ("pending".equals(status)) {
            binding.emptyViewText.setText(R.string.requests_empty_pending);
            binding.emptyViewSubtitle.setText(R.string.req_empty_subtitle_pending);
        } else if ("approved".equals(status)) {
            binding.emptyViewText.setText(R.string.requests_empty_approved);
            binding.emptyViewSubtitle.setText(R.string.req_empty_subtitle_approved);
        } else {
            binding.emptyViewText.setText(R.string.requests_empty_rejected);
            binding.emptyViewSubtitle.setText(R.string.req_empty_subtitle_rejected);
        }
        showEmptyState();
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
    public void onApprove(UserRequest request) {
        updateStatus(request, "approved");
    }

    @Override
    public void onReject(UserRequest request) {
        updateStatus(request, "rejected");
    }

    private void updateStatus(UserRequest request, String newStatus) {
        if (request.getUid() == null || currentStoreHandle.isEmpty())
            return;

        Toast.makeText(this, R.string.requests_updating, Toast.LENGTH_SHORT).show();

        String docId = request.getUid() + "_" + currentStoreHandle;

        db.collection("store_access_requests").document(docId)
                .update("status", newStatus)
                .addOnSuccessListener(aVoid -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(
                            this,
                            getString(R.string.requests_user_status_updated, newStatus),
                            Toast.LENGTH_SHORT
                    ).show();
                    loadRequests(currentFilterStatus);
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(
                            this,
                            getString(R.string.requests_action_failed, e.getMessage()),
                            Toast.LENGTH_SHORT
                    ).show();
                });
    }
}
