package com.easysell;

import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.easysell.databinding.ActivityProductDetailSellerBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayoutMediator;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ProductDetailSellerActivity extends AppCompatActivity {

    private static final String TAG = "ProductDetailSeller";
    private ActivityProductDetailSellerBinding binding;
    private FirebaseFirestore db;
    private String productId;
    private Product currentProduct;
    private TabLayoutMediator tabLayoutMediator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableLight(this);
        binding = ActivityProductDetailSellerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.nestedScrollView);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        productId = getIntent().getStringExtra("PRODUCT_ID");
        if (productId == null || productId.isEmpty()) {
            Toast.makeText(this, R.string.product_detail_error_missing_id, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        MotionHelper.applyPressFeedback(binding.visibilityCard);

        db = FirebaseFirestore.getInstance();
        loadProductDetails();
        setupVisibilitySwitchListener();
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.product_detail_seller_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.action_edit_product) {
            navigateToEditProduct();
            return true;
        } else if (itemId == R.id.action_delete_product) {
            confirmAndDeleteProduct();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void loadProductDetails() {
        DocumentReference productRef = db.collection("products").document(productId);
        productRef.addSnapshotListener(this, (snapshot, error) -> {
            if (error != null) {
                Log.w(TAG, "Listen failed.", error);
                Toast.makeText(this, R.string.product_detail_error_loading, Toast.LENGTH_SHORT).show();
                return;
            }

            if (snapshot != null && snapshot.exists()) {
                currentProduct = snapshot.toObject(Product.class);
                if (currentProduct != null) {
                    currentProduct.setId(snapshot.getId());
                    populateUI(currentProduct);
                } else {
                    Toast.makeText(this, R.string.product_detail_error_parse, Toast.LENGTH_SHORT).show();
                }
            } else {
                Log.d(TAG, "Current data: null");
                Toast.makeText(this, R.string.product_error_not_found, Toast.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    private void populateUI(@NonNull Product product) {
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(product.getTitle());
        }

        binding.visibilitySwitch.setOnCheckedChangeListener(null);
        binding.visibilitySwitch.setChecked(product.isVisibleInCatalogue());
        setupVisibilitySwitchListener();

        if (product.getMedia() != null && !product.getMedia().isEmpty()) {
            binding.mediaViewPager.setVisibility(View.VISIBLE);
            binding.mediaEmptyPlaceholder.setVisibility(View.GONE);
            MediaPagerAdapter pagerAdapter = new MediaPagerAdapter(this, product.getMedia());
            binding.mediaViewPager.setAdapter(pagerAdapter);

            if (tabLayoutMediator != null) {
                tabLayoutMediator.detach();
            }
            tabLayoutMediator = new TabLayoutMediator(
                    binding.mediaTabIndicator,
                    binding.mediaViewPager,
                    (tab, position) -> {
                    }
            );
            tabLayoutMediator.attach();
            binding.mediaTabIndicator.setVisibility(product.getMedia().size() > 1 ? View.VISIBLE : View.GONE);
        } else {
            binding.mediaViewPager.setVisibility(View.GONE);
            binding.mediaEmptyPlaceholder.setVisibility(View.VISIBLE);
            binding.mediaTabIndicator.setVisibility(View.GONE);
        }

        String na = getString(R.string.product_detail_na);
        binding.productTitleDetail.setText(product.getTitle());
        binding.productDescriptionDetail.setText(
                product.getDescription() != null && !product.getDescription().isEmpty()
                        ? product.getDescription()
                        : na
        );
        binding.productSkuDetail.setText(
                product.getSku() != null && !product.getSku().isEmpty()
                        ? product.getSku()
                        : na
        );
        binding.productTagsDetail.setText(
                product.getTags() != null && !product.getTags().isEmpty()
                        ? String.join(", ", product.getTags())
                        : na
        );

        NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        binding.productPriceDetail.setText(currencyFormat.format(product.getPrice()));
        binding.productPriceUnitDetail.setText(product.getPriceUnit() != null ? product.getPriceUnit() : "");

        boolean isOnSale = product.getDiscountedPrice() > 0 && product.getDiscountedPrice() < product.getPrice();
        binding.discountedPriceLabel.setVisibility(isOnSale ? View.VISIBLE : View.GONE);
        binding.productDiscountedPriceDetail.setVisibility(isOnSale ? View.VISIBLE : View.GONE);
        binding.productPriceDetail.setPaintFlags(
                isOnSale
                        ? (binding.productPriceDetail.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG)
                        : (binding.productPriceDetail.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG))
        );
        binding.productPriceDetail.setTextColor(ContextCompat.getColor(
                this,
                isOnSale ? R.color.md_theme_onSurfaceVariant : R.color.md_theme_primary
        ));

        if (isOnSale) {
            double percentage = ((product.getPrice() - product.getDiscountedPrice()) / product.getPrice()) * 100;
            String discountText = getString(
                    R.string.product_detail_discount_format,
                    currencyFormat.format(product.getDiscountedPrice()),
                    percentage
            );
            binding.productDiscountedPriceDetail.setText(discountText);
        }

        boolean hasVariants = product.isHasVariants();
        binding.stockStatusLabel.setVisibility(hasVariants ? View.GONE : View.VISIBLE);
        binding.stockStatusDetail.setVisibility(hasVariants ? View.GONE : View.VISIBLE);
        binding.moqDetailLabel.setVisibility(hasVariants ? View.GONE : View.VISIBLE);
        binding.moqDetail.setVisibility(hasVariants ? View.GONE : View.VISIBLE);

        if (!hasVariants) {
            String stockText;
            if (!product.isInStock()) {
                stockText = getString(R.string.product_detail_out_of_stock);
            } else if (product.getAvailableQuantity() >= 0) {
                stockText = getString(R.string.product_detail_in_stock_available, product.getAvailableQuantity());
            } else {
                stockText = getString(R.string.product_detail_in_stock_simple);
            }
            binding.stockStatusDetail.setText(stockText);
            binding.moqDetail.setText(String.valueOf(product.getMinOrderQty()));
        }

        String yes = getString(R.string.product_detail_yes);
        String no = getString(R.string.product_detail_no);
        binding.backorderDetail.setText(
                getString(R.string.product_detail_allow_backorders, product.isAllowBackorders() ? yes : no)
        );
        binding.hideOosDetail.setText(
                getString(R.string.product_detail_hide_oos, product.isHideWhenOutOfStock() ? yes : no)
        );

        if (hasVariants && product.getVariants() != null && !product.getVariants().isEmpty()) {
            binding.variantsDetailCard.setVisibility(View.VISIBLE);
            populateVariants(product.getVariants());
        } else {
            binding.variantsDetailCard.setVisibility(View.GONE);
        }

        String weightUnit = product.getWeightUnit() != null ? product.getWeightUnit() : "";
        binding.weightDetail.setText(
                getString(R.string.product_detail_weight_format, product.getWeight(), weightUnit).trim()
        );
        binding.taxRateDetail.setText(getString(R.string.product_detail_tax_format, product.getTaxRate()));

        if (product.getCustomFields() != null && !product.getCustomFields().isEmpty()) {
            binding.customFieldsDetailCard.setVisibility(View.VISIBLE);
            populateCustomFields(product.getCustomFields());
        } else {
            binding.customFieldsDetailCard.setVisibility(View.GONE);
        }
    }

    private void populateVariants(@NonNull List<ProductVariant> variants) {
        binding.variantsDetailContainer.removeAllViews();
        NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        int spacingSm = getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        int spacingMd = getResources().getDimensionPixelSize(R.dimen.spacing_md);
        int onSurfaceColor = ContextCompat.getColor(this, R.color.md_theme_onSurface);
        int secondaryColor = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant);
        int dividerColor = ContextCompat.getColor(this, R.color.md_theme_outlineVariant);
        String na = getString(R.string.product_detail_na);

        for (int i = 0; i < variants.size(); i++) {
            ProductVariant variant = variants.get(i);
            LinearLayout variantLayout = new LinearLayout(this);
            variantLayout.setOrientation(LinearLayout.VERTICAL);
            variantLayout.setPadding(0, spacingSm, 0, spacingMd);

            TextView nameView = new TextView(this);
            StringBuilder nameBuilder = new StringBuilder();
            if (variant.getOptions() != null) {
                for (String value : variant.getOptions().values()) {
                    if (nameBuilder.length() > 0) {
                        nameBuilder.append(" / ");
                    }
                    nameBuilder.append(value);
                }
            }
            nameView.setText(nameBuilder.toString());
            nameView.setTextAppearance(R.style.TextAppearance_EasySell_TitleSmall);
            nameView.setTextColor(onSurfaceColor);
            variantLayout.addView(nameView);

            TextView priceView = new TextView(this);
            String sign = variant.getPriceModifier() >= 0 ? "+" : "";
            priceView.setText(getString(
                    R.string.product_detail_variant_price_adj,
                    sign,
                    currencyFormat.format(variant.getPriceModifier())
            ));
            priceView.setTextAppearance(R.style.TextAppearance_EasySell_Numeric_Small);
            priceView.setTextColor(secondaryColor);
            priceView.setPadding(0, spacingSm / 2, 0, 0);
            variantLayout.addView(priceView);

            TextView skuView = new TextView(this);
            String sku = variant.getSkuOverride() != null && !variant.getSkuOverride().isEmpty()
                    ? variant.getSkuOverride()
                    : na;
            skuView.setText(getString(R.string.product_detail_variant_sku, sku));
            skuView.setTextAppearance(R.style.TextAppearance_EasySell_BodyMedium);
            skuView.setTextColor(secondaryColor);
            variantLayout.addView(skuView);

            TextView stockView = new TextView(this);
            String stockStatus = variant.isInStock()
                    ? getString(R.string.product_detail_in_stock_simple)
                    : getString(R.string.product_detail_out_of_stock);
            if (variant.getQuantity() >= 0) {
                stockView.setText(getString(
                        R.string.product_detail_variant_stock_qty,
                        stockStatus,
                        variant.getQuantity()
                ));
            } else {
                stockView.setText(getString(R.string.product_detail_variant_stock_simple, stockStatus));
            }
            stockView.setTextAppearance(R.style.TextAppearance_EasySell_Numeric_Small);
            stockView.setTextColor(secondaryColor);
            variantLayout.addView(stockView);

            if (i < variants.size() - 1) {
                View divider = new View(this);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        Math.max(1, getResources().getDimensionPixelSize(R.dimen.card_stroke_width))
                );
                params.setMargins(0, spacingMd, 0, 0);
                divider.setLayoutParams(params);
                divider.setBackgroundColor(dividerColor);
                variantLayout.addView(divider);
            }

            binding.variantsDetailContainer.addView(variantLayout);
        }
    }

    private void populateCustomFields(@NonNull Map<String, String> customFields) {
        binding.customFieldsDetailContainer.removeAllViews();
        int spacingXs = getResources().getDimensionPixelSize(R.dimen.spacing_xs);
        int spacingSm = getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        int onSurfaceColor = ContextCompat.getColor(this, R.color.md_theme_onSurface);
        int secondaryColor = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant);

        for (Map.Entry<String, String> entry : customFields.entrySet()) {
            LinearLayout fieldLayout = new LinearLayout(this);
            fieldLayout.setOrientation(LinearLayout.HORIZONTAL);
            fieldLayout.setPadding(0, spacingXs, 0, spacingXs);

            TextView keyView = new TextView(this);
            keyView.setText(entry.getKey());
            keyView.setTextAppearance(R.style.TextAppearance_EasySell_LabelMedium);
            keyView.setTextColor(secondaryColor);
            LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
            );
            keyParams.setMarginEnd(spacingSm);
            keyView.setLayoutParams(keyParams);
            fieldLayout.addView(keyView);

            TextView valueView = new TextView(this);
            valueView.setText(entry.getValue());
            valueView.setTextAppearance(R.style.TextAppearance_EasySell_BodyMedium);
            valueView.setTextColor(onSurfaceColor);
            LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1.4f
            );
            valueView.setLayoutParams(valueParams);
            fieldLayout.addView(valueView);

            binding.customFieldsDetailContainer.addView(fieldLayout);
        }
    }

    private void setupVisibilitySwitchListener() {
        binding.visibilitySwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (currentProduct == null || !buttonView.isPressed()) {
                return;
            }
            updateProductVisibility(isChecked);
        });
    }

    private void updateProductVisibility(boolean isVisible) {
        DocumentReference productRef = db.collection("products").document(productId);
        productRef.update("visibleInCatalogue", isVisible)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(
                            this,
                            isVisible ? R.string.product_now_visible : R.string.product_now_hidden,
                            Toast.LENGTH_SHORT
                    ).show();
                    if (currentProduct != null) {
                        currentProduct.setVisibleInCatalogue(isVisible);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error updating visibility", e);
                    Toast.makeText(this, R.string.product_error_visibility, Toast.LENGTH_SHORT).show();
                    binding.visibilitySwitch.setOnCheckedChangeListener(null);
                    binding.visibilitySwitch.setChecked(!isVisible);
                    setupVisibilitySwitchListener();
                });
    }

    private void navigateToEditProduct() {
        if (currentProduct == null) {
            return;
        }
        Intent intent = new Intent(this, AddProductActivity.class);
        intent.putExtra("CATALOGUE_ID", currentProduct.getCatalogueId());
        intent.putExtra("PRODUCT_ID", productId);
        MotionHelper.startActivityTransition(this, intent);
    }

    private void confirmAndDeleteProduct() {
        if (currentProduct == null) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.product_delete_title)
                .setMessage(getString(R.string.product_delete_message, currentProduct.getTitle()))
                .setPositiveButton(R.string.action_delete, (dialog, which) -> deleteProduct())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void deleteProduct() {
        DocumentReference productRef = db.collection("products").document(productId);
        productRef.delete()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, R.string.product_deleted_success, Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error deleting product", e);
                    Toast.makeText(this, R.string.product_error_delete, Toast.LENGTH_SHORT).show();
                });
    }
}
