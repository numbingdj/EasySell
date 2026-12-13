package com.easysell;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.easysell.databinding.ActivityCatalogueDetailBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CatalogueDetailActivity extends AppCompatActivity implements ProductAdapter.OnProductActionClickListener {

    private static final String TAG = "CatalogueDetail";
    private ActivityCatalogueDetailBinding binding;
    private FirebaseFirestore db;
    private ProductAdapter adapter;
    private String catalogueId;
    private String catalogueName;
    private String storeHandle;
    private ListenerRegistration productListener;
    private SharedPreferences prefs;
    private final List<Product> allProducts = new ArrayList<>();
    private String currentProductQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableLight(this);
        binding = ActivityCatalogueDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.productsRecyclerView);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.emptyStateContainer);
        EdgeToEdgeHelper.applyBottomInsetMargin(binding.fabAddProduct);

        catalogueId = getIntent().getStringExtra("CATALOGUE_ID");
        catalogueName = getIntent().getStringExtra("CATALOGUE_NAME");
        storeHandle = getIntent().getStringExtra("STORE_HANDLE");

        if (storeHandle == null) {
            storeHandle = "";
        }

        if (catalogueId == null) {
            Toast.makeText(this, R.string.catalog_error_missing_id, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(
                    catalogueName != null ? catalogueName : getString(R.string.catalog_default_title)
            );
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        db = FirebaseFirestore.getInstance();
        setupRecyclerView();

        prefs = getSharedPreferences("AdminPrefs", MODE_PRIVATE);
        boolean compactView = prefs.getBoolean("catalog_compact_view", false);
        adapter.setCompactMode(compactView);
        updateViewToggleIcon(compactView);

        MotionHelper.applyPressFeedback(
                binding.fabAddProduct,
                binding.btnPreviewCatalogue,
                binding.btnShareCatalogue,
                binding.buttonAddFirstProduct,
                binding.btnToggleViewMode
        );

        binding.btnToggleViewMode.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            boolean nextCompact = !adapter.isCompactMode();
            prefs.edit().putBoolean("catalog_compact_view", nextCompact).apply();
            adapter.setCompactMode(nextCompact);
            updateViewToggleIcon(nextCompact);
            if (MotionHelper.areAnimationsEnabled(this)) {
                android.transition.TransitionManager.beginDelayedTransition(binding.productsRecyclerView);
            }
            binding.productsRecyclerView.setAdapter(adapter);
        });

        binding.fabAddProduct.setOnClickListener(v -> navigateToAddProduct(null));
        binding.buttonAddFirstProduct.setOnClickListener(v -> navigateToAddProduct(null));
        binding.btnShareCatalogue.setOnClickListener(v -> shareCatalogue());
        binding.btnPreviewCatalogue.setOnClickListener(v -> previewCatalogue());

        setupSearchFilter();
    }

    private void setupSearchFilter() {
        binding.catalogSearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                currentProductQuery = s != null ? s.toString().trim() : "";
                binding.catalogClearSearchButton.setVisibility(
                        currentProductQuery.isEmpty() ? View.GONE : View.VISIBLE
                );
                applyProductFilter();
            }
        });

        binding.catalogClearSearchButton.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            binding.catalogSearchInput.setText("");
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        loadProducts();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (productListener != null) {
            productListener.remove();
            productListener = null;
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

    private void setupRecyclerView() {
        adapter = new ProductAdapter(this);
        binding.productsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        binding.productsRecyclerView.setAdapter(adapter);
        MotionHelper.configureRecyclerItemAnimator(binding.productsRecyclerView);
        MotionHelper.scheduleRecyclerEntrance(binding.productsRecyclerView);
    }

    private void loadProducts() {
        if (productListener != null) {
            productListener.remove();
        }

        Query query = db.collection("products")
                .whereEqualTo("catalogueId", catalogueId)
                .orderBy("createdAt", Query.Direction.DESCENDING);

        productListener = query.addSnapshotListener((value, error) -> {
            if (error != null) {
                Log.w(TAG, "Listen failed.", error);
                Toast.makeText(this, R.string.catalog_error_loading_products, Toast.LENGTH_SHORT).show();
                return;
            }
            List<Product> products = value != null ? value.toObjects(Product.class) : new ArrayList<>();
            allProducts.clear();
            allProducts.addAll(products);

            if (MotionHelper.areAnimationsEnabled(this)) {
                MotionHelper.animateIntCount(binding.textTotalProductsCount, allProducts.size());
            } else {
                binding.textTotalProductsCount.setText(String.valueOf(allProducts.size()));
            }
            binding.catalogSearchCard.setVisibility(allProducts.isEmpty() ? View.GONE : View.VISIBLE);
            applyProductFilter();
        });
    }

    private void applyProductFilter() {
        List<Product> filtered;
        if (currentProductQuery.isEmpty()) {
            filtered = new ArrayList<>(allProducts);
        } else {
            String queryLower = currentProductQuery.toLowerCase(Locale.ROOT);
            filtered = new ArrayList<>();
            for (Product product : allProducts) {
                String title = product.getTitle() != null ? product.getTitle().toLowerCase(Locale.ROOT) : "";
                String sku = product.getSku() != null ? product.getSku().toLowerCase(Locale.ROOT) : "";
                if (title.contains(queryLower) || sku.contains(queryLower)) {
                    filtered.add(product);
                }
            }
        }

        adapter.submitProducts(filtered);

        if (filtered.isEmpty()) {
            boolean hasQuery = !currentProductQuery.isEmpty();
            binding.emptyTitleText.setText(
                    hasQuery ? R.string.catalog_empty_search_title : R.string.catalog_no_products
            );
            binding.emptySubtitleText.setText(
                    hasQuery ? R.string.catalog_empty_search_subtitle : R.string.catalog_no_products_subtitle
            );
            binding.buttonAddFirstProduct.setVisibility(hasQuery ? View.GONE : View.VISIBLE);
            MotionHelper.crossfade(binding.emptyStateContainer, binding.productsRecyclerView);
            binding.fabAddProduct.setVisibility(allProducts.isEmpty() ? View.GONE : View.VISIBLE);
        } else {
            MotionHelper.crossfade(binding.productsRecyclerView, binding.emptyStateContainer);
            binding.fabAddProduct.setVisibility(View.VISIBLE);
        }
    }

    private void updateViewToggleIcon(boolean compact) {
        binding.btnToggleViewMode.setIconResource(
                compact ? R.drawable.ic_grid_view : R.drawable.ic_view_list
        );
    }

    private void shareCatalogue() {
        if (catalogueId == null) {
            return;
        }

        if (storeHandle == null || storeHandle.isEmpty()) {
            Toast.makeText(this, R.string.catalog_error_set_handle_share, Toast.LENGTH_LONG).show();
            return;
        }

        String customDomain = prefs.getString("customDomain", "");
        boolean preferCustom = prefs.getBoolean("prefer_custom_domain", false);
        String deepLink;
        if (preferCustom && customDomain != null && !customDomain.isEmpty()) {
            deepLink = "https://" + customDomain + "/catalogue/" + catalogueId;
        } else {
            deepLink = "https://" + storeHandle + "." + BuildConfig.STOREFRONT_BASE_DOMAIN + "/catalogue/" + catalogueId;
        }
        String resolvedName = catalogueName != null ? catalogueName : getString(R.string.catalog_default_title);
        String messageBody = getString(
                R.string.catalog_share_message,
                resolvedName,
                getString(R.string.app_name),
                deepLink
        );

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.catalog_share_subject, resolvedName));
        shareIntent.putExtra(Intent.EXTRA_TEXT, messageBody);

        try {
            startActivity(Intent.createChooser(shareIntent, getString(R.string.catalog_share_chooser)));
        } catch (Exception e) {
            Toast.makeText(this, R.string.catalog_error_no_share_app, Toast.LENGTH_SHORT).show();
        }
    }

    private void previewCatalogue() {
        if (catalogueId == null) {
            return;
        }

        if (storeHandle == null || storeHandle.isEmpty()) {
            Toast.makeText(this, R.string.catalog_error_set_handle_preview, Toast.LENGTH_LONG).show();
            return;
        }

        String customDomain = prefs.getString("customDomain", "");
        boolean preferCustom = prefs.getBoolean("prefer_custom_domain", false);
        String url;
        if (preferCustom && customDomain != null && !customDomain.isEmpty()) {
            url = "https://" + customDomain + "/catalogue/" + catalogueId;
        } else {
            url = "https://" + storeHandle + "." + BuildConfig.STOREFRONT_BASE_DOMAIN + "/catalogue/" + catalogueId;
        }

        try {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(browserIntent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.catalog_error_no_browser, Toast.LENGTH_SHORT).show();
            Log.e(TAG, "Error opening browser", e);
        }
    }

    private void navigateToAddProduct(String productId) {
        Intent intent = new Intent(this, AddProductActivity.class);
        intent.putExtra("CATALOGUE_ID", catalogueId);
        if (productId != null) {
            intent.putExtra("PRODUCT_ID", productId);
        }
        MotionHelper.startActivityTransition(this, intent);
    }

    @Override
    public void onEditClick(Product product) {
        navigateToAddProduct(product.getId());
    }

    @Override
    public void onVisibilityToggleClick(Product product) {
        DocumentReference productRef = db.collection("products").document(product.getId());
        boolean newVisibility = !product.isVisibleInCatalogue();

        productRef.update("visibleInCatalogue", newVisibility)
                .addOnSuccessListener(aVoid -> Toast.makeText(
                        this,
                        newVisibility ? R.string.product_now_visible : R.string.product_now_hidden,
                        Toast.LENGTH_SHORT
                ).show())
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error updating visibility", e);
                    Toast.makeText(this, R.string.product_error_visibility, Toast.LENGTH_SHORT).show();
                });
    }

    @Override
    public void onDeleteClick(Product product) {
        showDeleteProductConfirmation(product);
    }

    private void showDeleteProductConfirmation(Product product) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.product_delete_title)
                .setMessage(getString(R.string.product_delete_message, product.getTitle()))
                .setPositiveButton(R.string.action_delete, (dialog, which) ->
                        db.collection("products").document(product.getId()).delete()
                                .addOnSuccessListener(aVoid -> Toast.makeText(
                                        this,
                                        R.string.product_deleted_success,
                                        Toast.LENGTH_SHORT
                                ).show())
                                .addOnFailureListener(e -> {
                                    Log.e(TAG, "Error deleting product", e);
                                    Toast.makeText(this, R.string.product_error_delete, Toast.LENGTH_SHORT).show();
                                }))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    public void onItemClick(Product product) {
        Intent intent = new Intent(this, ProductDetailSellerActivity.class);
        intent.putExtra("PRODUCT_ID", product.getId());
        MotionHelper.startActivityTransition(this, intent);
    }
}
