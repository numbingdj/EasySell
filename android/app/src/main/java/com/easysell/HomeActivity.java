package com.easysell;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityHomeBinding;
import com.easysell.databinding.BottomSheetCatalogueActionsBinding;
import com.easysell.databinding.BottomSheetHomeFilterBinding;
import com.easysell.databinding.BottomSheetHomeOverflowBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.HomeStoreHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.ThemeHelper;
import com.easysell.viewmodel.HomeCatalogViewModel;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HomeActivity extends AppCompatActivity implements
        CatalogueAdapter.OnCatalogueClickListener,
        HomeHeaderAdapter.OnHeaderActionListener,
        HomeEmptyAdapter.OnEmptyActionListener {

    private static final String TAG = "HomeActivity";

    private ActivityHomeBinding binding;
    private FirebaseFirestore db;
    private HomeCatalogViewModel catalogViewModel;

    private HomeHeaderAdapter headerAdapter;
    private CatalogueAdapter catalogueAdapter;
    private HomeEmptyAdapter emptyAdapter;
    private final List<Catalogue> allCatalogues = new ArrayList<>();

    private ListenerRegistration catalogueListener;
    private ListenerRegistration requestCountListener;

    private FirebaseUser currentAccount;
    private String currentStoreHandle = "";
    private String subscribedNotificationsHandle = "";

    private String currentQuery = "";
    private CatalogueFilterHelper.SortOrder currentSortOrder = CatalogueFilterHelper.SortOrder.NEWEST;

    private boolean isRefreshingProfile = false;
    private boolean isRefreshingOrders = false;
    private boolean isRefreshingCatalogues = false;
    private boolean isSyncingBottomNav = false;

    private final ActivityResultLauncher<String> requestPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) {
                    Log.d(TAG, "Notification permission granted");
                    initNotifications();
                } else {
                    Toast.makeText(this, R.string.home_notifications_disabled, Toast.LENGTH_LONG).show();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityHomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.headerContainer);

        db = FirebaseFirestore.getInstance();
        catalogViewModel = new ViewModelProvider(this).get(HomeCatalogViewModel.class);

        askNotificationPermission();
        setupRecyclerView();
        setupSwipeRefresh();
        setupClickListeners();
        restoreCachedDashboardState();
        setupSearchInput();
        setupBottomNavigation();

        applyCatalogueFilterAndSort();
        handleNotificationIntent(getIntent());
    }

    private void restoreCachedDashboardState() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getUid() == null || catalogViewModel == null) {
            return;
        }
        String userId = user.getUid();
        currentQuery = catalogViewModel.getCachedQuery();
        currentSortOrder = catalogViewModel.getCachedSortOrder();
        if (!currentQuery.isEmpty() && binding.searchInput.getText() != null) {
            binding.searchInput.setText(currentQuery);
            binding.searchInput.setSelection(currentQuery.length());
            binding.clearSearchButton.setVisibility(View.VISIBLE);
        }
        if (catalogViewModel.hasCachedCatalogues(userId)) {
            allCatalogues.clear();
            allCatalogues.addAll(catalogViewModel.getCachedCatalogues());
            headerAdapter.setCategoriesCount(allCatalogues.size());
        }
        String cachedOrders = catalogViewModel.getCachedOrdersCountText(userId);
        if (cachedOrders != null) {
            headerAdapter.setOrdersCountText(cachedOrders);
        }
        Integer cachedRequests = catalogViewModel.getCachedPendingRequestCount(userId);
        if (cachedRequests != null) {
            headerAdapter.setRequestsCount(String.valueOf(cachedRequests), cachedRequests);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleNotificationIntent(intent);
    }

    private void handleNotificationIntent(Intent intent) {
        if (intent != null && intent.getExtras() != null) {
            String type = intent.getStringExtra("type");
            if (type == null) {
                return;
            }

            if ("order".equals(type)) {
                String orderId = intent.getStringExtra("orderId");
                String catalogueId = intent.getStringExtra("catalogueId");
                if (orderId != null) {
                    Intent orderIntent = new Intent(this, OrderDetailActivity.class);
                    orderIntent.putExtra("ORDER_ID", orderId);
                    if (catalogueId != null && !catalogueId.isEmpty()) {
                        orderIntent.putExtra("CATALOGUE_ID", catalogueId);
                    }
                    MotionHelper.startActivityTransition(this, orderIntent);
                }
            } else if ("user".equals(type)) {
                MotionHelper.startActivityTransition(this, new Intent(this, UserRequestsActivity.class));
            }
        }
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED) {
                initNotifications();
            } else {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        } else {
            initNotifications();
        }
    }

    private void initNotifications() {
        if (currentStoreHandle == null || currentStoreHandle.isEmpty()) {
            return;
        }
        if (currentStoreHandle.equals(subscribedNotificationsHandle)) {
            return;
        }
        subscribedNotificationsHandle = currentStoreHandle;

        String ordersTopic = HomeStoreHelper.buildOrdersTopic(currentStoreHandle);
        String usersTopic = HomeStoreHelper.buildNewUsersTopic(currentStoreHandle);
        if (ordersTopic.isEmpty() || usersTopic.isEmpty()) {
            return;
        }

        FirebaseMessaging.getInstance().subscribeToTopic(ordersTopic)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        Log.d(TAG, "Subscribed to " + ordersTopic);
                    } else {
                        Log.e(TAG, "Failed to subscribe to " + ordersTopic, task.getException());
                    }
                });

        FirebaseMessaging.getInstance().subscribeToTopic(usersTopic)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        Log.d(TAG, "Subscribed to " + usersTopic);
                    }
                });

        FirebaseMessaging.getInstance().unsubscribeFromTopic("admin_orders");
        FirebaseMessaging.getInstance().unsubscribeFromTopic("admin_new_users");

        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        Log.d("FCM_TOKEN", "Token: " + task.getResult());
                    }
                });
    }

    private void setupRecyclerView() {
        headerAdapter = new HomeHeaderAdapter(this);
        catalogueAdapter = new CatalogueAdapter(this);
        emptyAdapter = new HomeEmptyAdapter(this);

        ConcatAdapter concatAdapter = new ConcatAdapter(headerAdapter, catalogueAdapter, emptyAdapter);
        binding.homeRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        binding.homeRecyclerView.setAdapter(concatAdapter);
        MotionHelper.configureRecyclerItemAnimator(binding.homeRecyclerView);
        MotionHelper.scheduleRecyclerEntrance(binding.homeRecyclerView);

        binding.homeRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 6 && binding.fabAddCategory.isExtended()) {
                    binding.fabAddCategory.shrink();
                } else if (dy < -6 && !binding.fabAddCategory.isExtended()) {
                    binding.fabAddCategory.extend();
                }
            }
        });
    }

    private void setupSwipeRefresh() {
        int primaryColor = MaterialColors.getColor(
                binding.swipeRefresh,
                androidx.appcompat.R.attr.colorPrimary,
                ContextCompat.getColor(this, R.color.md_theme_primary)
        );
        binding.swipeRefresh.setColorSchemeColors(primaryColor);
        binding.swipeRefresh.setOnRefreshListener(this::refreshDashboard);
    }

    private void refreshDashboard() {
        currentAccount = FirebaseAuth.getInstance().getCurrentUser();
        if (currentAccount == null || currentAccount.getUid() == null) {
            isRefreshingProfile = false;
            isRefreshingOrders = false;
            isRefreshingCatalogues = false;
            binding.swipeRefresh.setRefreshing(false);
            signOutAndGoToLogin();
            return;
        }

        isRefreshingProfile = true;
        isRefreshingOrders = true;
        isRefreshingCatalogues = true;

        updateProfileUI(currentAccount);
        attachOrderCountListener();

        detachCatalogueListener();
        attachCatalogueListener();

        detachRequestCountListener();
        attachRequestCountListener();
    }

    private void updateSwipeRefreshState() {
        if (!isRefreshingProfile && !isRefreshingOrders && !isRefreshingCatalogues && binding != null) {
            binding.swipeRefresh.setRefreshing(false);
        }
    }

    private void setupClickListeners() {
        MotionHelper.applyPressFeedback(binding.fabAddCategory);
        binding.fabAddCategory.setOnClickListener(v ->
                MotionHelper.startActivityTransition(this, new Intent(HomeActivity.this, AddCatalogueActivity.class)));

        binding.profileIcon.setOnClickListener(v ->
                MotionHelper.startActivityTransition(this, new Intent(HomeActivity.this, ProfileActivity.class)));

        binding.previewIcon.setOnClickListener(v -> openStorefrontPreview());
        binding.moreActionsButton.setOnClickListener(v -> showOverflowBottomSheet());
        binding.filterIcon.setOnClickListener(v -> showFilterBottomSheet());
        binding.clearSearchButton.setOnClickListener(v -> binding.searchInput.setText(""));
    }

    private void setupSearchInput() {
        binding.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s == null ? "" : s.toString();
                if (currentQuery.trim().isEmpty()) {
                    MotionHelper.crossfade(null, binding.clearSearchButton);
                } else {
                    MotionHelper.crossfade(binding.clearSearchButton, null);
                }
                applyCatalogueFilterAndSort();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void applyCatalogueFilterAndSort() {
        if (catalogViewModel != null) {
            catalogViewModel.setFilterState(currentQuery, currentSortOrder);
        }
        List<Catalogue> filtered = CatalogueFilterHelper.filterAndSort(
                allCatalogues,
                currentQuery,
                currentSortOrder
        );
        catalogueAdapter.submitCatalogues(filtered);

        boolean hasActiveFilter = !currentQuery.trim().isEmpty()
                || currentSortOrder != CatalogueFilterHelper.SortOrder.NEWEST;
        String subtitle = getString(
                R.string.home_categories_subtitle_format,
                filtered.size(),
                getSortLabel(currentSortOrder)
        );
        headerAdapter.setCategoriesHeaderState(subtitle, hasActiveFilter);

        boolean isEmpty = filtered.isEmpty();
        boolean isFilteredEmpty = isEmpty && !allCatalogues.isEmpty();
        emptyAdapter.updateState(isEmpty, isFilteredEmpty);
        if (isEmpty && !isFilteredEmpty) {
            if (binding.fabAddCategory.isLaidOut()) {
                MotionHelper.crossfade(null, binding.fabAddCategory);
            } else {
                binding.fabAddCategory.setVisibility(View.GONE);
            }
        } else {
            if (binding.fabAddCategory.isLaidOut()) {
                MotionHelper.crossfade(binding.fabAddCategory, null);
            } else {
                binding.fabAddCategory.setVisibility(View.VISIBLE);
            }
        }
    }

    private String getSortLabel(CatalogueFilterHelper.SortOrder sortOrder) {
        if (sortOrder == null) {
            return getString(R.string.home_sort_newest);
        }
        switch (sortOrder) {
            case OLDEST:
                return getString(R.string.home_sort_oldest);
            case NAME_ASC:
                return getString(R.string.home_sort_name_asc);
            case NAME_DESC:
                return getString(R.string.home_sort_name_desc);
            case NEWEST:
            default:
                return getString(R.string.home_sort_newest);
        }
    }

    private void shareStoreUrl() {
        if (currentStoreHandle == null || currentStoreHandle.isEmpty()) {
            Toast.makeText(this, R.string.home_store_handle_missing_share, Toast.LENGTH_SHORT).show();
            return;
        }
        String url = HomeStoreHelper.buildStorefrontUrl(currentStoreHandle, BuildConfig.STOREFRONT_BASE_DOMAIN);
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.home_store_handle_missing_share, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.home_share_subject));
        shareIntent.putExtra(
                Intent.EXTRA_TEXT,
                getString(R.string.home_share_store_message, getString(R.string.app_name), url)
        );
        startActivity(Intent.createChooser(shareIntent, getString(R.string.home_share_chooser_title)));
    }

    private void updateProfileUI(FirebaseUser account) {
        if (account == null) {
            isRefreshingProfile = false;
            updateSwipeRefreshState();
            return;
        }

        db.collection("users").document(account.getUid()).get()
                .addOnSuccessListener(document -> {
                    isRefreshingProfile = false;
                    updateSwipeRefreshState();
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    if (document.exists()) {
                        String businessName = document.getString("businessName");
                        String ownerName = document.getString("ownerName");
                        String googleName = account.getDisplayName();

                        if (businessName != null && !businessName.isEmpty()) {
                            binding.profileName.setText(businessName);
                        } else if (ownerName != null && !ownerName.isEmpty()) {
                            binding.profileName.setText(ownerName);
                        } else {
                            binding.profileName.setText(
                                    googleName != null && !googleName.isEmpty()
                                            ? googleName
                                            : getString(R.string.home_default_seller_name)
                            );
                        }

                        String firestoreUrl = document.getString("profileImageUrl");
                        if (firestoreUrl != null && !firestoreUrl.isEmpty()) {
                            loadProfileImage(firestoreUrl);
                        } else if (account.getPhotoUrl() != null) {
                            loadProfileImage(account.getPhotoUrl().toString());
                        } else {
                            resetProfileImage();
                        }

                        String previousHandle = currentStoreHandle;
                        String handle = document.getString("storeHandle");
                        currentStoreHandle = (handle != null && !handle.trim().isEmpty()) ? handle.trim() : "";

                        if (!currentStoreHandle.equals(previousHandle)) {
                            detachRequestCountListener();
                            if (currentStoreHandle.isEmpty()) {
                                headerAdapter.setRequestsCount(getString(R.string.home_kpi_default_zero), 0);
                            }
                        }

                        headerAdapter.setStoreHandle(currentStoreHandle);
                        initNotifications();
                        if (requestCountListener == null && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                            attachRequestCountListener();
                        }
                    } else {
                        String googleName = account.getDisplayName();
                        binding.profileName.setText(
                                googleName != null && !googleName.isEmpty()
                                        ? googleName
                                        : getString(R.string.home_default_seller_name)
                        );
                        if (account.getPhotoUrl() != null) {
                            loadProfileImage(account.getPhotoUrl().toString());
                        } else {
                            resetProfileImage();
                        }
                        currentStoreHandle = "";
                        detachRequestCountListener();
                        headerAdapter.setStoreHandle("");
                        headerAdapter.setRequestsCount(getString(R.string.home_kpi_default_zero), 0);
                    }
                })
                .addOnFailureListener(e -> {
                    isRefreshingProfile = false;
                    updateSwipeRefreshState();
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Log.e(TAG, "Failed to fetch profile", e);
                    String googleName = account.getDisplayName();
                    binding.profileName.setText(
                            googleName != null && !googleName.isEmpty()
                                    ? googleName
                                    : getString(R.string.home_default_seller_name)
                    );
                });
    }

    private void loadProfileImage(String url) {
        binding.profileIcon.setImageTintList(null);
        binding.profileIcon.setPadding(0, 0, 0, 0);

        Glide.with(this)
                .load(url)
                .circleCrop()
                .placeholder(R.drawable.ic_person)
                .into(binding.profileIcon);
    }

    private void resetProfileImage() {
        Glide.with(this).clear(binding.profileIcon);
        binding.profileIcon.setImageResource(R.drawable.ic_person);
        int fallbackTint = MaterialColors.getColor(
                binding.profileIcon,
                com.google.android.material.R.attr.colorOnSurfaceVariant,
                ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant)
        );
        binding.profileIcon.setImageTintList(ColorStateList.valueOf(fallbackTint));
        int paddingPx = Math.round(12 * getResources().getDisplayMetrics().density);
        binding.profileIcon.setPadding(paddingPx, paddingPx, paddingPx, paddingPx);
    }

    private void setupBottomNavigation() {
        isSyncingBottomNav = true;
        binding.homeBottomNav.setSelectedItemId(R.id.nav_catalog);
        isSyncingBottomNav = false;

        binding.homeBottomNav.setOnItemSelectedListener(item -> {
            if (isSyncingBottomNav) {
                return true;
            }
            int itemId = item.getItemId();
            if (itemId == R.id.nav_catalog) {
                binding.homeRecyclerView.smoothScrollToPosition(0);
                return true;
            } else if (itemId == R.id.nav_orders) {
                onOrdersCardClick();
                return true;
            } else if (itemId == R.id.nav_payments) {
                openPaymentAdmin();
                return true;
            } else if (itemId == R.id.nav_store) {
                MotionHelper.startActivityTransition(this, new Intent(HomeActivity.this, ProfileActivity.class));
                return true;
            }
            return false;
        });

        binding.homeBottomNav.setOnItemReselectedListener(item -> {
            if (item.getItemId() == R.id.nav_catalog) {
                binding.homeRecyclerView.smoothScrollToPosition(0);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null && binding.homeBottomNav.getSelectedItemId() != R.id.nav_catalog) {
            isSyncingBottomNav = true;
            binding.homeBottomNav.setSelectedItemId(R.id.nav_catalog);
            isSyncingBottomNav = false;
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        currentAccount = FirebaseAuth.getInstance().getCurrentUser();
        if (currentAccount == null) {
            Log.w(TAG, "User not signed in onStart, redirecting to login.");
            signOutAndGoToLogin();
        } else {
            Log.d(TAG, "User " + currentAccount.getEmail() + " signed in. Loading data.");
            updateProfileUI(currentAccount);
            attachCatalogueListener();
            attachOrderCountListener();
            attachRequestCountListener();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        detachCatalogueListener();
        detachRequestCountListener();
        isRefreshingProfile = false;
        isRefreshingOrders = false;
        isRefreshingCatalogues = false;
        if (binding != null) {
            binding.swipeRefresh.setRefreshing(false);
        }
    }

    private void attachCatalogueListener() {
        if (currentAccount == null || currentAccount.getUid() == null) {
            isRefreshingCatalogues = false;
            updateSwipeRefreshState();
            return;
        }
        if (catalogueListener == null) {
            String userId = currentAccount.getUid();
            Log.d(TAG, "Attaching catalogue listener for userId: " + userId);

            Query query = db.collection("catalogues")
                    .whereEqualTo("userId", userId)
                    .orderBy("createdAt", Query.Direction.DESCENDING);

            catalogueListener = query.addSnapshotListener((snapshots, e) -> {
                isRefreshingCatalogues = false;
                updateSwipeRefreshState();

                if (e != null) {
                    Log.w(TAG, "Catalogue listen failed.", e);
                    return;
                }

                allCatalogues.clear();
                if (snapshots != null) {
                    allCatalogues.addAll(snapshots.toObjects(Catalogue.class));
                    headerAdapter.setCategoriesCount(snapshots.size());
                } else {
                    headerAdapter.setCategoriesCount(0);
                }
                if (catalogViewModel != null) {
                    catalogViewModel.setCatalogues(userId, allCatalogues);
                }
                applyCatalogueFilterAndSort();
            });
        } else {
            isRefreshingCatalogues = false;
            updateSwipeRefreshState();
        }
    }

    private void attachOrderCountListener() {
        if (currentAccount == null || currentAccount.getUid() == null) {
            isRefreshingOrders = false;
            updateSwipeRefreshState();
            return;
        }

        String userId = currentAccount.getUid();
        db.collectionGroup("orders")
                .whereEqualTo("sellerId", userId)
                .count()
                .get(AggregateSource.SERVER)
                .addOnSuccessListener(snapshot -> {
                    isRefreshingOrders = false;
                    updateSwipeRefreshState();
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    String countText = String.valueOf(snapshot.getCount());
                    if (catalogViewModel != null) {
                        catalogViewModel.setOrdersCountText(userId, countText);
                    }
                    headerAdapter.setOrdersCountText(countText);
                })
                .addOnFailureListener(e -> {
                    isRefreshingOrders = false;
                    updateSwipeRefreshState();
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Log.e(TAG, "Order count query failed.", e);
                    if (e instanceof FirebaseFirestoreException
                            && ((FirebaseFirestoreException) e).getCode()
                            == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        headerAdapter.setOrdersCountText(getString(R.string.home_kpi_error_bang));
                    } else {
                        headerAdapter.setOrdersCountText(getString(R.string.home_kpi_default_zero));
                    }
                });
    }

    private void attachRequestCountListener() {
        if (requestCountListener == null && currentStoreHandle != null && !currentStoreHandle.isEmpty()) {
            requestCountListener = db.collection("store_access_requests")
                    .whereEqualTo("storeHandle", currentStoreHandle)
                    .addSnapshotListener((snapshots, e) -> {
                        if (e != null) {
                            Log.w(TAG, "Request count listen failed.", e);
                            headerAdapter.setRequestsCount(getString(R.string.home_kpi_unavailable), 0);
                            return;
                        }

                        int pendingCount = 0;
                        if (snapshots != null) {
                            for (DocumentSnapshot doc : snapshots) {
                                if ("pending".equals(doc.getString("status"))) {
                                    pendingCount++;
                                }
                            }
                        }
                        if (catalogViewModel != null && currentAccount != null) {
                            catalogViewModel.setPendingRequestCount(currentAccount.getUid(), pendingCount);
                        }
                        headerAdapter.setRequestsCount(String.valueOf(pendingCount), pendingCount);
                    });
        }
    }

    private void detachCatalogueListener() {
        if (catalogueListener != null) {
            catalogueListener.remove();
            catalogueListener = null;
        }
    }

    private void detachRequestCountListener() {
        if (requestCountListener != null) {
            requestCountListener.remove();
            requestCountListener = null;
        }
    }

    @Override
    public void onCatalogueClick(Catalogue catalogue) {
        Intent intent = new Intent(this, CatalogueDetailActivity.class);
        intent.putExtra("CATALOGUE_ID", catalogue.getId());
        intent.putExtra("CATALOGUE_NAME", catalogue.getName());
        intent.putExtra("STORE_HANDLE", currentStoreHandle);
        MotionHelper.startActivityTransition(this, intent);
    }

    @Override
    public void onOptionsClick(Catalogue catalogue, View anchor) {
        showCatalogueActionsBottomSheet(catalogue);
    }

    private void showCatalogueActionsBottomSheet(Catalogue catalogue) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        BottomSheetCatalogueActionsBinding sheetBinding =
                BottomSheetCatalogueActionsBinding.inflate(getLayoutInflater());
        dialog.setContentView(sheetBinding.getRoot());
        EdgeToEdgeHelper.applyBottomInsetPadding(sheetBinding.getRoot());

        String title = catalogue.getName();
        if (title != null && !title.trim().isEmpty()) {
            sheetBinding.sheetCategoryTitle.setText(title);
        } else {
            sheetBinding.sheetCategoryTitle.setText(R.string.home_category_actions_title);
        }

        sheetBinding.actionOpenCategory.setOnClickListener(v -> {
            dialog.dismiss();
            onCatalogueClick(catalogue);
        });

        sheetBinding.actionDeleteCategory.setOnClickListener(v -> {
            dialog.dismiss();
            showDeleteCatalogueConfirmation(catalogue);
        });

        dialog.show();
    }

    private void showFilterBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        BottomSheetHomeFilterBinding sheetBinding =
                BottomSheetHomeFilterBinding.inflate(getLayoutInflater());
        dialog.setContentView(sheetBinding.getRoot());
        EdgeToEdgeHelper.applyBottomInsetPadding(sheetBinding.getRoot());

        switch (currentSortOrder) {
            case OLDEST:
                sheetBinding.radioSortOldest.setChecked(true);
                break;
            case NAME_ASC:
                sheetBinding.radioSortNameAsc.setChecked(true);
                break;
            case NAME_DESC:
                sheetBinding.radioSortNameDesc.setChecked(true);
                break;
            case NEWEST:
            default:
                sheetBinding.radioSortNewest.setChecked(true);
                break;
        }

        sheetBinding.sortRadioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.radio_sort_oldest) {
                currentSortOrder = CatalogueFilterHelper.SortOrder.OLDEST;
            } else if (checkedId == R.id.radio_sort_name_asc) {
                currentSortOrder = CatalogueFilterHelper.SortOrder.NAME_ASC;
            } else if (checkedId == R.id.radio_sort_name_desc) {
                currentSortOrder = CatalogueFilterHelper.SortOrder.NAME_DESC;
            } else {
                currentSortOrder = CatalogueFilterHelper.SortOrder.NEWEST;
            }
            applyCatalogueFilterAndSort();
            dialog.dismiss();
        });

        dialog.show();
    }

    private void showOverflowBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        BottomSheetHomeOverflowBinding sheetBinding =
                BottomSheetHomeOverflowBinding.inflate(getLayoutInflater());
        dialog.setContentView(sheetBinding.getRoot());
        EdgeToEdgeHelper.applyBottomInsetPadding(sheetBinding.getRoot());

        sheetBinding.actionShareStore.setOnClickListener(v -> {
            dialog.dismiss();
            shareStoreUrl();
        });

        sheetBinding.actionPaymentAdmin.setOnClickListener(v -> {
            dialog.dismiss();
            openPaymentAdmin();
        });

        sheetBinding.actionRewardsConfig.setOnClickListener(v -> {
            dialog.dismiss();
            MotionHelper.startActivityTransition(
                    this,
                    new Intent(HomeActivity.this, RewardsConfigActivity.class)
            );
        });

        String currentThemeMode = ThemeHelper.getSavedThemeMode(this);
        int themeLabelRes = R.string.home_overflow_theme_auto;
        if (ThemeHelper.MODE_LIGHT.equals(currentThemeMode)) {
            themeLabelRes = R.string.home_overflow_theme_light;
        } else if (ThemeHelper.MODE_DARK.equals(currentThemeMode)) {
            themeLabelRes = R.string.home_overflow_theme_dark;
        }
        sheetBinding.themeModeBadge.setText(themeLabelRes);
        sheetBinding.actionThemeMode.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            dialog.dismiss();
            showThemePickerDialog();
        });

        sheetBinding.actionSignOut.setOnClickListener(v -> {
            dialog.dismiss();
            showSignOutConfirmationDialog();
        });

        dialog.show();
    }

    private void showThemePickerDialog() {
        final String[] modes = {
                ThemeHelper.MODE_SYSTEM,
                ThemeHelper.MODE_LIGHT,
                ThemeHelper.MODE_DARK
        };
        final String[] labels = {
                getString(R.string.home_overflow_theme_auto),
                getString(R.string.home_overflow_theme_light),
                getString(R.string.home_overflow_theme_dark)
        };
        String current = ThemeHelper.getSavedThemeMode(this);
        int checkedIndex = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i].equals(current)) {
                checkedIndex = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.home_overflow_theme)
                .setSingleChoiceItems(labels, checkedIndex, (d, which) -> {
                    ThemeHelper.saveAndApplyThemeMode(this, modes[which]);
                    d.dismiss();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showDeleteCatalogueConfirmation(Catalogue catalogue) {
        String name = catalogue.getName() != null ? catalogue.getName() : "";
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.home_delete_category_title)
                .setMessage(getString(R.string.home_delete_category_message, name))
                .setPositiveButton(R.string.action_delete, (dialog, which) -> deleteCatalogue(catalogue))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void deleteCatalogue(Catalogue catalogue) {
        String catId = catalogue.getId();
        db.collection("products").whereEqualTo("catalogueId", catId).get()
                .addOnSuccessListener(productsSnap -> {
                    WriteBatch batch = db.batch();
                    for (DocumentSnapshot doc : productsSnap.getDocuments()) {
                        batch.delete(doc.getReference());
                    }
                    batch.delete(db.collection("catalogues").document(catId));
                    batch.commit()
                            .addOnSuccessListener(aVoid -> Toast.makeText(
                                    this,
                                    R.string.home_delete_category_success,
                                    Toast.LENGTH_SHORT
                            ).show())
                            .addOnFailureListener(e -> {
                                Toast.makeText(
                                        this,
                                        R.string.home_delete_category_error,
                                        Toast.LENGTH_SHORT
                                ).show();
                                Log.e(TAG, "Error deleting catalogue", e);
                            });
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, R.string.home_delete_category_error, Toast.LENGTH_SHORT).show();
                    Log.e(TAG, "Error querying catalogue products", e);
                });
    }

    private void openPaymentAdmin() {
        if (currentStoreHandle == null || currentStoreHandle.trim().isEmpty()) {
            Toast.makeText(this, R.string.home_store_handle_missing_payments, Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(this, PaymentAdminActivity.class);
        intent.putExtra("STORE_HANDLE", currentStoreHandle.trim().toLowerCase(Locale.ROOT));
        MotionHelper.startActivityTransition(this, intent);
    }

    private void openStorefrontPreview() {
        if (currentStoreHandle == null || currentStoreHandle.isEmpty()) {
            Toast.makeText(this, R.string.home_store_handle_missing_preview, Toast.LENGTH_LONG).show();
            return;
        }
        String url = HomeStoreHelper.buildStorefrontUrl(currentStoreHandle, BuildConfig.STOREFRONT_BASE_DOMAIN);
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.home_store_handle_missing_preview, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(browserIntent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.home_no_browser_found, Toast.LENGTH_SHORT).show();
        }
    }

    private void showSignOutConfirmationDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.home_sign_out_title)
                .setMessage(R.string.home_sign_out_message)
                .setPositiveButton(R.string.home_overflow_sign_out, (dialog, which) -> signOutAndGoToLogin())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @SuppressWarnings("deprecation") // Legacy GMS GoogleSignIn fallback cleanup during sign-out
    private void signOutAndGoToLogin() {
        detachCatalogueListener();
        detachRequestCountListener();

        String ordersTopic = HomeStoreHelper.buildOrdersTopic(currentStoreHandle);
        String usersTopic = HomeStoreHelper.buildNewUsersTopic(currentStoreHandle);
        if (!ordersTopic.isEmpty()) {
            FirebaseMessaging.getInstance().unsubscribeFromTopic(ordersTopic);
        }
        if (!usersTopic.isEmpty()) {
            FirebaseMessaging.getInstance().unsubscribeFromTopic(usersTopic);
        }

        try {
            com.google.android.gms.auth.api.signin.GoogleSignInOptions gso =
                    new com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                            com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .build();
            com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(this, gso).signOut();
        } catch (Exception ignored) {
        }

        FirebaseAuth.getInstance().signOut();
        SessionManager.getInstance().clear();
        if (catalogViewModel != null) {
            catalogViewModel.clearCache();
        }
        Toast.makeText(this, R.string.home_signed_out_toast, Toast.LENGTH_SHORT).show();

        Intent intent = new Intent(HomeActivity.this, SignInActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        MotionHelper.startActivityTransition(this, intent);
        finish();
    }

    // --- HomeHeaderAdapter.OnHeaderActionListener ---

    @Override
    public void onCategoriesCardClick() {
        if (catalogueAdapter.getItemCount() > 0) {
            binding.homeRecyclerView.smoothScrollToPosition(1);
        }
    }

    @Override
    public void onOrdersCardClick() {
        MotionHelper.startActivityTransition(this, new Intent(this, OrdersActivity.class));
    }

    @Override
    public void onRequestsCardClick() {
        MotionHelper.startActivityTransition(this, new Intent(this, UserRequestsActivity.class));
    }

    @Override
    public void onAnalyticsCardClick() {
        MotionHelper.startActivityTransition(this, new Intent(this, AnalyticsActivity.class));
    }

    @Override
    public void onPaymentAdminCardClick() {
        openPaymentAdmin();
    }

    @Override
    public void onRewardClaimsCardClick() {
        MotionHelper.startActivityTransition(this, new Intent(this, RewardClaimRequestsActivity.class));
    }

    @Override
    public void onShareStoreBannerClick() {
        if (currentStoreHandle == null || currentStoreHandle.isEmpty()) {
            MotionHelper.startActivityTransition(this, new Intent(this, EditProfileActivity.class));
        } else {
            shareStoreUrl();
        }
    }

    @Override
    public void onCopyStoreLinkClick() {
        if (currentStoreHandle == null || currentStoreHandle.isEmpty()) {
            MotionHelper.startActivityTransition(this, new Intent(this, EditProfileActivity.class));
            return;
        }
        String url = HomeStoreHelper.buildStorefrontUrl(currentStoreHandle, BuildConfig.STOREFRONT_BASE_DOMAIN);
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null && !url.isEmpty()) {
            clipboard.setPrimaryClip(ClipData.newPlainText("store_url", url));
            Toast.makeText(this, R.string.home_store_link_copied, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onResetFilterClick() {
        currentQuery = "";
        currentSortOrder = CatalogueFilterHelper.SortOrder.NEWEST;
        if (binding.searchInput.getText() != null && binding.searchInput.getText().length() > 0) {
            binding.searchInput.setText("");
        } else {
            applyCatalogueFilterAndSort();
        }
    }

    // --- HomeEmptyAdapter.OnEmptyActionListener ---

    @Override
    public void onNewCategoryClick() {
        MotionHelper.startActivityTransition(this, new Intent(this, AddCatalogueActivity.class));
    }
}
