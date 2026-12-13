package com.easysell;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.ArrayRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.cloudinary.android.MediaManager;
import com.cloudinary.android.callback.ErrorInfo;
import com.cloudinary.android.callback.UploadCallback;
import com.easysell.databinding.ActivityAddProductBinding;
import com.easysell.databinding.ItemMediaPreviewBinding;
import com.easysell.databinding.LayoutCustomFieldRowBinding;
import com.easysell.databinding.LayoutGeneratedVariantRowBinding;
import com.easysell.databinding.LayoutPriceSlabRowBinding;
import com.easysell.databinding.LayoutVariantOptionRowBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.ProductFormHelper;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class AddProductActivity extends AppCompatActivity {

    private static final String TAG = "AddProductActivity";
    private static final int DEFAULT_QUANTITY = -1;

    private ActivityAddProductBinding binding;
    private FirebaseFirestore db;
    private String catalogueId;

    private final List<Uri> selectedMediaUris = new ArrayList<>();
    private final List<MediaItem> existingMediaItems = new ArrayList<>();

    private ShapeableImageView targetVariantImageView;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private String productIdToEdit = null;
    private Date existingCreatedAt = null;
    private boolean existingVisibleInCatalogue = true;
    private int currentProgressStep = 0;
    private final Map<ProductVariant, Uri> pendingVariantImageUris = new IdentityHashMap<>();

    private static final class VariantRowTag {
        final LayoutGeneratedVariantRowBinding binding;
        final Map<String, String> options;

        VariantRowTag(LayoutGeneratedVariantRowBinding binding, Map<String, String> options) {
            this.binding = binding;
            this.options = options;
        }
    }

    private final ActivityResultLauncher<Intent> mediaPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    if (result.getData().getClipData() != null) {
                        ClipData clipData = result.getData().getClipData();
                        for (int i = 0; i < clipData.getItemCount(); i++) {
                            selectedMediaUris.add(clipData.getItemAt(i).getUri());
                        }
                    } else if (result.getData().getData() != null) {
                        selectedMediaUris.add(result.getData().getData());
                    }
                    updateMediaPreview();
                }
            });

    private final ActivityResultLauncher<String> variantImagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null && targetVariantImageView != null) {
                    applyVariantPhotoStyle(targetVariantImageView);
                    Glide.with(this)
                            .load(uri)
                            .centerCrop()
                            .placeholder(R.color.md_theme_surfaceContainerHigh)
                            .into(targetVariantImageView);
                    targetVariantImageView.setTag(uri);
                    targetVariantImageView = null;
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableLight(this);
        binding = ActivityAddProductBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(binding.wizardFooter);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        db = FirebaseFirestore.getInstance();
        catalogueId = getIntent().getStringExtra("CATALOGUE_ID");
        productIdToEdit = getIntent().getStringExtra("PRODUCT_ID");

        if (catalogueId == null) {
            Toast.makeText(this, R.string.catalog_error_missing_id, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setupUI();
        updateProgressSteps(1);
        checkInventoryTrackingSetting();

        if (productIdToEdit != null && !productIdToEdit.isEmpty()) {
            binding.toolbar.setTitle(R.string.product_edit_title);
            fetchAndPopulateProductData(productIdToEdit);
        } else {
            binding.toolbar.setTitle(R.string.product_add_title);
            binding.mediaContent.setVisibility(View.VISIBLE);
            binding.mediaArrow.setRotation(180f);
            binding.inventoryContent.setVisibility(View.VISIBLE);
            binding.inventoryArrow.setRotation(180f);
        }
    }

    private void checkInventoryTrackingSetting() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }

        db.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Boolean inventoryTracking = doc.getBoolean("inventoryTracking");
                        if (inventoryTracking != null && !inventoryTracking) {
                            binding.inventoryCard.setVisibility(View.GONE);
                            binding.inStockSwitch.setChecked(true);
                            binding.quantityEditText.setText("");
                            binding.allowBackordersSwitch.setChecked(false);
                            binding.hideWhenOutOfStockSwitch.setChecked(false);
                        }
                    }
                });
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    private void setupUI() {
        setupExpandableCard(binding.mediaHeader, binding.mediaContent, binding.mediaArrow);
        setupExpandableCard(binding.basicInfoHeader, binding.basicInfoContent, binding.basicInfoArrow);
        setupExpandableCard(binding.pricingHeader, binding.pricingContent, binding.pricingArrow);
        setupExpandableCard(binding.inventoryHeader, binding.inventoryContent, binding.inventoryArrow);
        setupExpandableCard(binding.shippingHeader, binding.shippingContent, binding.shippingArrow);
        setupExpandableCard(binding.customFieldsHeader, binding.customFieldsContent, binding.customFieldsArrow);
        setupExpandableCard(binding.variantsHeader, binding.variantsContent, binding.variantsArrow);

        binding.productMoqEditText.setText("1");
        binding.inStockSwitch.setChecked(true);

        binding.hasVariantsSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            toggleVariantMode(isChecked);
        });
        binding.variantsManagementContainer.setVisibility(View.GONE);

        setupSpinners();
        setupClickListeners();
        setupDiscountCalculation();
        setupProgressTracking();

        MotionHelper.applyPressFeedback(
                binding.buttonSelectMedia,
                binding.buttonGenerateVariants,
                binding.buttonSaveProduct,
                binding.buttonWizardNext,
                binding.buttonWizardBack
        );
    }

    private void updateProgressSteps(int targetStep) {
        if (targetStep == currentProgressStep) {
            return;
        }
        currentProgressStep = targetStep;

        binding.stepBadgeText.setText(getString(R.string.product_step_badge, targetStep, 3));

        int activeColor = ContextCompat.getColor(this, R.color.md_theme_primary);
        int inactiveColor = ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant);
        int connectorActive = ContextCompat.getColor(this, R.color.md_theme_primary);
        int connectorInactive = ContextCompat.getColor(this, R.color.md_theme_outlineVariant);

        boolean step1Active = targetStep >= 1;
        boolean step2Active = targetStep >= 2;
        boolean step3Active = targetStep >= 3;

        binding.progressStep1.setBackgroundResource(step1Active ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);
        binding.progressStep2.setBackgroundResource(step2Active ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);
        binding.progressStep3.setBackgroundResource(step3Active ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);

        binding.progressLabel1.setTextColor(step1Active ? activeColor : inactiveColor);
        binding.progressLabel2.setTextColor(step2Active ? activeColor : inactiveColor);
        binding.progressLabel3.setTextColor(step3Active ? activeColor : inactiveColor);

        binding.progressConnector1.setBackgroundColor(step2Active ? connectorActive : connectorInactive);
        binding.progressConnector2.setBackgroundColor(step3Active ? connectorActive : connectorInactive);

        // Show only the active wizard step container with smooth crossfade
        View targetView = targetStep == 1 ? binding.wizardStep1Container
                : (targetStep == 2 ? binding.wizardStep2Container : binding.wizardStep3Container);
        View otherA = targetStep == 1 ? binding.wizardStep2Container : binding.wizardStep1Container;
        View otherB = targetStep == 3 ? binding.wizardStep2Container : binding.wizardStep3Container;
        MotionHelper.crossfade(targetView, otherA);
        MotionHelper.crossfade(null, otherB);

        if (targetStep == 1) {
            MotionHelper.crossfade(null, binding.buttonWizardBack);
        } else {
            MotionHelper.crossfade(binding.buttonWizardBack, null);
        }
        if (targetStep == 3) {
            MotionHelper.crossfade(binding.saveButtonContainer, binding.buttonWizardNext);
        } else {
            MotionHelper.crossfade(binding.buttonWizardNext, binding.saveButtonContainer);
        }

        binding.mainScrollView.post(() -> binding.mainScrollView.smoothScrollTo(0, 0));

        if (MotionHelper.areAnimationsEnabled(this)) {
            View activeDot = targetStep == 1 ? binding.progressStep1
                    : (targetStep == 2 ? binding.progressStep2 : binding.progressStep3);
            activeDot.animate().cancel();
            activeDot.setScaleX(0.88f);
            activeDot.setScaleY(0.88f);
            activeDot.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
        }
    }

    private void setupProgressTracking() {
        TextWatcher essentialWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (binding.productTitleLayout.getError() != null) {
                    binding.productTitleLayout.setError(null);
                }
                if (binding.productPriceLayout.getError() != null) {
                    binding.productPriceLayout.setError(null);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };

        binding.productTitleEditText.addTextChangedListener(essentialWatcher);
        binding.productPriceEditText.addTextChangedListener(essentialWatcher);
    }

    private boolean validateEssentialsStep() {
        binding.productTitleLayout.setError(null);
        binding.productPriceLayout.setError(null);

        String title = binding.productTitleEditText.getText() != null
                ? binding.productTitleEditText.getText().toString()
                : "";
        String priceStr = binding.productPriceEditText.getText() != null
                ? binding.productPriceEditText.getText().toString()
                : "";
        boolean hasVariants = binding.hasVariantsSwitch.isChecked();

        ProductFormHelper.EssentialsError err = ProductFormHelper.validateEssentials(title, priceStr, hasVariants);
        switch (err) {
            case TITLE_REQUIRED:
                updateProgressSteps(1);
                binding.productTitleLayout.setError(getString(R.string.product_error_required));
                MotionHelper.shakeError(binding.productTitleLayout);
                binding.productTitleEditText.requestFocus();
                scrollToView(binding.productTitleLayout);
                showErrorToast(getString(R.string.product_error_title_required));
                return false;
            case PRICE_REQUIRED:
                updateProgressSteps(1);
                binding.productPriceLayout.setError(getString(R.string.product_error_required));
                MotionHelper.shakeError(binding.productPriceLayout);
                binding.productPriceEditText.requestFocus();
                scrollToView(binding.productPriceLayout);
                showErrorToast(getString(R.string.product_error_price_required));
                return false;
            case PRICE_NOT_POSITIVE:
                updateProgressSteps(1);
                binding.productPriceLayout.setError(getString(R.string.product_error_price_positive));
                MotionHelper.shakeError(binding.productPriceLayout);
                binding.productPriceEditText.requestFocus();
                scrollToView(binding.productPriceLayout);
                showErrorToast(getString(R.string.product_error_price_positive));
                return false;
            case PRICE_INVALID:
                updateProgressSteps(1);
                binding.productPriceLayout.setError(getString(R.string.product_error_price_invalid));
                MotionHelper.shakeError(binding.productPriceLayout);
                binding.productPriceEditText.requestFocus();
                scrollToView(binding.productPriceLayout);
                showErrorToast(getString(R.string.product_error_price_invalid));
                return false;
            case NONE:
            default:
                return true;
        }
    }

    private boolean validateMediaStep() {
        if (existingMediaItems.isEmpty() && selectedMediaUris.isEmpty()) {
            updateProgressSteps(2);
            if (binding.mediaContent.getVisibility() != View.VISIBLE) {
                MotionHelper.animateExpandCollapse(binding.mediaContent, binding.mediaArrow, true);
            }
            MotionHelper.shakeError(binding.buttonSelectMedia);
            scrollToView(binding.mediaPreviewContainer);
            showErrorToast(getString(R.string.product_error_media_required));
            return false;
        }
        return true;
    }

    private void setupClickListeners() {
        binding.stepNav1.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            updateProgressSteps(1);
        });
        binding.stepNav2.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (currentProgressStep == 1 && productIdToEdit == null && !validateEssentialsStep()) {
                return;
            }
            updateProgressSteps(2);
        });
        binding.stepNav3.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (productIdToEdit == null && (!validateEssentialsStep() || !validateMediaStep())) {
                return;
            }
            updateProgressSteps(3);
        });
        binding.buttonWizardBack.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (currentProgressStep > 1) {
                updateProgressSteps(currentProgressStep - 1);
            }
        });
        binding.buttonWizardNext.setOnClickListener(v -> {
            MotionHelper.hapticTap(v);
            if (currentProgressStep == 1 && validateEssentialsStep()) {
                updateProgressSteps(2);
            } else if (currentProgressStep == 2 && validateMediaStep()) {
                updateProgressSteps(3);
            }
        });
        binding.buttonSelectMedia.setOnClickListener(v -> openMediaPicker());
        binding.buttonSaveProduct.setOnClickListener(v -> handleSaveProduct());
        binding.buttonAddPriceSlab.setOnClickListener(v -> addPriceSlabRow(null));
        binding.buttonAddCustomField.setOnClickListener(v -> addCustomFieldRow(null, null));
        binding.buttonAddVariantOption.setOnClickListener(v -> addVariantOptionRow());
        binding.buttonGenerateVariants.setOnClickListener(v -> generateAndDisplayVariants());
    }

    private void setupSpinners() {
        String[] priceUnits = getResources().getStringArray(R.array.price_units_array);
        ArrayAdapter<String> priceAdapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_dropdown_item,
                priceUnits
        );
        binding.priceUnitSpinner.setAdapter(priceAdapter);
        if (priceUnits.length > 0) {
            binding.priceUnitSpinner.setText(priceUnits[0], false);
        }

        String[] weightUnits = getResources().getStringArray(R.array.weight_units_array);
        ArrayAdapter<String> weightAdapter = new ArrayAdapter<>(
                this,
                R.layout.spinner_dropdown_item,
                weightUnits
        );
        binding.weightUnitSpinner.setAdapter(weightAdapter);
        if (weightUnits.length > 0) {
            binding.weightUnitSpinner.setText(weightUnits[0], false);
        }
    }

    private String getSelectedDropdownValue(
            @NonNull MaterialAutoCompleteTextView dropdown,
            @ArrayRes int arrayResId
    ) {
        String value = dropdown.getText() != null ? dropdown.getText().toString().trim() : "";
        if (!value.isEmpty()) {
            return value;
        }
        String[] items = getResources().getStringArray(arrayResId);
        return items.length > 0 ? items[0] : "";
    }

    private void setupExpandableCard(View header, View content, ImageView arrow) {
        header.setOnClickListener(v -> {
            boolean shouldExpand = content.getVisibility() != View.VISIBLE;
            MotionHelper.animateExpandCollapse(content, arrow, shouldExpand);
        });
    }

    private void openMediaPicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        mediaPickerLauncher.launch(Intent.createChooser(intent, getString(R.string.product_select_media_chooser)));
    }

    private void updateMediaPreview() {
        binding.mediaPreviewContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (MediaItem item : existingMediaItems) {
            ItemMediaPreviewBinding itemBinding = ItemMediaPreviewBinding.inflate(
                    inflater,
                    binding.mediaPreviewContainer,
                    false
            );
            Glide.with(this)
                    .load(item.getUrl())
                    .centerCrop()
                    .placeholder(R.color.md_theme_surfaceContainerHigh)
                    .error(R.drawable.ic_image_placeholder)
                    .into(itemBinding.previewImageView);

            itemBinding.buttonRemoveMedia.setTag(item);
            itemBinding.buttonRemoveMedia.setOnClickListener(v -> {
                existingMediaItems.remove((MediaItem) v.getTag());
                updateMediaPreview();
            });
            binding.mediaPreviewContainer.addView(itemBinding.getRoot());
        }

        for (Uri uri : selectedMediaUris) {
            ItemMediaPreviewBinding itemBinding = ItemMediaPreviewBinding.inflate(
                    inflater,
                    binding.mediaPreviewContainer,
                    false
            );
            Glide.with(this)
                    .load(uri)
                    .centerCrop()
                    .placeholder(R.color.md_theme_surfaceContainerHigh)
                    .error(R.drawable.ic_image_placeholder)
                    .into(itemBinding.previewImageView);

            itemBinding.buttonRemoveMedia.setTag(uri);
            itemBinding.buttonRemoveMedia.setOnClickListener(v -> {
                selectedMediaUris.remove((Uri) v.getTag());
                updateMediaPreview();
            });
            binding.mediaPreviewContainer.addView(itemBinding.getRoot());
        }

        boolean hasMedia = !existingMediaItems.isEmpty() || !selectedMediaUris.isEmpty();
        binding.mediaEmptyHint.setVisibility(hasMedia ? View.GONE : View.VISIBLE);
    }

    private void toggleVariantMode(boolean hasVariants) {
        MotionHelper.animateExpandCollapse(binding.variantsManagementContainer, null, hasVariants);
    }

    private void setupDiscountCalculation() {
        TextWatcher discountWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                calculateAndShowDiscount();
            }
        };
        binding.productPriceEditText.addTextChangedListener(discountWatcher);
        binding.productDiscountPriceEditText.addTextChangedListener(discountWatcher);
        binding.taxRateEditText.addTextChangedListener(discountWatcher);
    }

    private void calculateAndShowDiscount() {
        double originalPrice = 0.0;
        double discountedPrice = 0.0;
        try {
            String priceStr = binding.productPriceEditText.getText() != null
                    ? binding.productPriceEditText.getText().toString().trim()
                    : "";
            String discountStr = binding.productDiscountPriceEditText.getText() != null
                    ? binding.productDiscountPriceEditText.getText().toString().trim()
                    : "";

            if (!priceStr.isEmpty()) {
                originalPrice = Double.parseDouble(priceStr);
            }
            if (!discountStr.isEmpty()) {
                discountedPrice = Double.parseDouble(discountStr);
            }

            if (discountedPrice > 0 && originalPrice > 0 && discountedPrice < originalPrice) {
                double percentage = ((originalPrice - discountedPrice) / originalPrice) * 100;
                binding.discountPercentageText.setText(
                        getString(R.string.product_discount_off_format, percentage)
                );
                MotionHelper.crossfade(binding.discountPercentageText, null);
            } else {
                MotionHelper.crossfade(null, binding.discountPercentageText);
            }
        } catch (NumberFormatException e) {
            MotionHelper.crossfade(null, binding.discountPercentageText);
        }
        updateLivePricePreview(originalPrice, discountedPrice);
    }

    private void updateLivePricePreview(double originalPrice, double discountedPrice) {
        double effectiveBase = (discountedPrice > 0 && originalPrice > 0 && discountedPrice < originalPrice)
                ? discountedPrice
                : originalPrice;
        if (effectiveBase <= 0) {
            binding.pricePreviewCard.setVisibility(View.GONE);
            return;
        }

        double taxRate = 0.0;
        String taxStr = binding.taxRateEditText.getText() != null
                ? binding.taxRateEditText.getText().toString().trim()
                : "";
        if (!taxStr.isEmpty()) {
            try {
                taxRate = Math.max(0.0, Double.parseDouble(taxStr));
            } catch (NumberFormatException ignored) {
                taxRate = 0.0;
            }
        }

        double finalPrice = effectiveBase * (1.0 + (taxRate / 100.0));
        String formattedPrice = String.format(Locale.US, "%,.2f", finalPrice);
        if (taxRate > 0) {
            String taxDisplay = (taxRate == Math.floor(taxRate))
                    ? String.format(Locale.US, "%.0f", taxRate)
                    : String.format(Locale.US, "%.1f", taxRate);
            binding.tvEffectivePricePreview.setText(
                    getString(R.string.product_live_price_preview_with_tax, formattedPrice, taxDisplay)
            );
        } else {
            binding.tvEffectivePricePreview.setText(
                    getString(R.string.product_live_price_preview_base, formattedPrice)
            );
        }
        binding.pricePreviewCard.setVisibility(View.VISIBLE);
    }

    private void addPriceSlabRow(@Nullable PriceSlab slab) {
        LayoutInflater inflater = LayoutInflater.from(this);
        LayoutPriceSlabRowBinding rowBinding = LayoutPriceSlabRowBinding.inflate(
                inflater,
                binding.bulkPricingContainer,
                false
        );
        View rowView = rowBinding.getRoot();
        rowView.setTag(rowBinding);

        if (slab != null) {
            rowBinding.startQtyEditText.setText(String.valueOf(slab.getStartQty()));
            rowBinding.endQtyEditText.setText(String.valueOf(slab.getEndQty()));
            rowBinding.slabPriceEditText.setText(String.valueOf(slab.getPricePerUnit()));
        }
        rowBinding.buttonRemoveSlab.setOnClickListener(v -> binding.bulkPricingContainer.removeView(rowView));
        binding.bulkPricingContainer.addView(rowView);
    }

    private void addCustomFieldRow(@Nullable String key, @Nullable String value) {
        LayoutInflater inflater = LayoutInflater.from(this);
        LayoutCustomFieldRowBinding rowBinding = LayoutCustomFieldRowBinding.inflate(
                inflater,
                binding.customFieldsContainer,
                false
        );
        View rowView = rowBinding.getRoot();
        rowView.setTag(rowBinding);

        if (key != null) {
            rowBinding.customFieldKeyEditText.setText(key);
        }
        if (value != null) {
            rowBinding.customFieldValueEditText.setText(value);
        }
        rowBinding.buttonRemoveCustomField.setOnClickListener(v -> binding.customFieldsContainer.removeView(rowView));
        binding.customFieldsContainer.addView(rowView);
    }

    private void addVariantOptionRow() {
        addVariantOptionRowWithData(null, null);
    }

    private void addVariantOptionRowWithData(@Nullable String name, @Nullable String values) {
        LayoutInflater inflater = LayoutInflater.from(this);
        LayoutVariantOptionRowBinding rowBinding = LayoutVariantOptionRowBinding.inflate(
                inflater,
                binding.variantOptionsContainer,
                false
        );
        View rowView = rowBinding.getRoot();
        rowView.setTag(rowBinding);

        if (name != null) {
            rowBinding.variantOptionNameEditText.setText(name);
        }
        if (values != null) {
            rowBinding.variantOptionValuesEditText.setText(values);
        }

        rowBinding.buttonRemoveOption.setOnClickListener(v -> binding.variantOptionsContainer.removeView(rowView));
        binding.variantOptionsContainer.addView(rowView);
    }

    private void generateAndDisplayVariants() {
        binding.generatedVariantsContainer.removeAllViews();
        Map<String, List<String>> optionsMap = new HashMap<>();
        for (int i = 0; i < binding.variantOptionsContainer.getChildCount(); i++) {
            View rowView = binding.variantOptionsContainer.getChildAt(i);
            Object tag = rowView.getTag();
            if (!(tag instanceof LayoutVariantOptionRowBinding)) {
                continue;
            }
            LayoutVariantOptionRowBinding rowBinding = (LayoutVariantOptionRowBinding) tag;
            String name = rowBinding.variantOptionNameEditText.getText() != null
                    ? rowBinding.variantOptionNameEditText.getText().toString().trim()
                    : "";
            String valuesStr = rowBinding.variantOptionValuesEditText.getText() != null
                    ? rowBinding.variantOptionValuesEditText.getText().toString().trim()
                    : "";
            if (!name.isEmpty() && !valuesStr.isEmpty()) {
                optionsMap.put(name, Arrays.asList(valuesStr.split("\\s*,\\s*")));
            }
        }
        if (optionsMap.isEmpty()) {
            Toast.makeText(this, R.string.product_error_variant_options_required, Toast.LENGTH_SHORT).show();
            return;
        }
        List<Map<String, String>> combinations = ProductFormHelper.generateVariantCombinations(optionsMap);
        for (Map<String, String> combo : combinations) {
            addGeneratedVariantRow(combo);
        }
    }

    private void addGeneratedVariantRow(Map<String, String> combination) {
        LayoutInflater inflater = LayoutInflater.from(this);
        LayoutGeneratedVariantRowBinding rowBinding = LayoutGeneratedVariantRowBinding.inflate(
                inflater,
                binding.generatedVariantsContainer,
                false
        );
        View rowView = rowBinding.getRoot();
        rowView.setTag(new VariantRowTag(rowBinding, combination));

        rowBinding.variantNameText.setText(formatCombinationName(combination));
        rowBinding.variantPriceModifierEditText.setText("0.0");

        rowBinding.buttonSelectVariantImage.setOnClickListener(v -> {
            targetVariantImageView = rowBinding.variantImage;
            variantImagePickerLauncher.launch("image/*");
        });

        rowBinding.buttonRemoveVariant.setOnClickListener(v -> binding.generatedVariantsContainer.removeView(rowView));
        binding.generatedVariantsContainer.addView(rowView);
    }

    private static String formatCombinationName(@NonNull Map<String, String> combination) {
        StringBuilder comboName = new StringBuilder();
        for (String value : combination.values()) {
            if (comboName.length() > 0) {
                comboName.append(" / ");
            }
            comboName.append(value);
        }
        return comboName.toString();
    }

    private void applyVariantPhotoStyle(@NonNull ShapeableImageView imageView) {
        imageView.setImageTintList(null);
        imageView.setPadding(0, 0, 0, 0);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
    }

    private void handleSaveProduct() {
        if (!validateEssentialsStep() || !validateMediaStep()) {
            return;
        }

        setLoading(true);
        collectDataAndInitiateUpload();
    }

    private void showErrorToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void scrollToView(View view) {
        binding.mainScrollView.post(() -> {
            int scrollY = Math.max(0, view.getTop() - 100);
            binding.mainScrollView.smoothScrollTo(0, scrollY);
        });
    }

    private void collectDataAndInitiateUpload() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showError(getString(R.string.product_error_session_expired));
            return;
        }
        String userId = user.getUid();

        Product product = new Product();
        product.setUserId(userId);
        product.setCatalogueId(catalogueId);

        product.setTitle(getTrimmedText(binding.productTitleEditText));
        product.setDescription(getTrimmedText(binding.productDescriptionEditText));
        product.setSku(getTrimmedText(binding.productSkuEditText));
        product.setInStock(binding.inStockSwitch.isChecked());
        product.setPriceUnit(getSelectedDropdownValue(binding.priceUnitSpinner, R.array.price_units_array));

        try {
            String priceStr = getTrimmedText(binding.productPriceEditText);
            product.setPrice(priceStr.isEmpty() ? 0.0 : Double.parseDouble(priceStr));

            String discountStr = getTrimmedText(binding.productDiscountPriceEditText);
            product.setDiscountedPrice(discountStr.isEmpty() ? 0.0 : Double.parseDouble(discountStr));

            String qtyStr = getTrimmedText(binding.quantityEditText);
            product.setAvailableQuantity(qtyStr.isEmpty() ? DEFAULT_QUANTITY : Integer.parseInt(qtyStr));

            String moqStr = getTrimmedText(binding.productMoqEditText);
            product.setMinOrderQty(moqStr.isEmpty() ? 1 : Integer.parseInt(moqStr));
        } catch (NumberFormatException e) {
            Log.e(TAG, "Number format error in basic fields");
        }

        String tagsStr = getTrimmedText(binding.productTagsEditText);
        if (!tagsStr.isEmpty()) {
            product.setTags(Arrays.asList(tagsStr.split("\\s*,\\s*")));
        }

        boolean hasVariants = binding.hasVariantsSwitch.isChecked();
        product.setHasVariants(hasVariants);

        if (hasVariants) {
            Map<String, List<String>> variantOptionsMap = new HashMap<>();
            for (int i = 0; i < binding.variantOptionsContainer.getChildCount(); i++) {
                View row = binding.variantOptionsContainer.getChildAt(i);
                Object tag = row.getTag();
                if (!(tag instanceof LayoutVariantOptionRowBinding)) {
                    continue;
                }
                LayoutVariantOptionRowBinding rowBinding = (LayoutVariantOptionRowBinding) tag;
                String name = getTrimmedText(rowBinding.variantOptionNameEditText);
                String values = getTrimmedText(rowBinding.variantOptionValuesEditText);
                if (!name.isEmpty() && !values.isEmpty()) {
                    variantOptionsMap.put(name, Arrays.asList(values.split("\\s*,\\s*")));
                }
            }
            product.setVariantOptions(variantOptionsMap);

            pendingVariantImageUris.clear();
            List<ProductVariant> generatedVariants = new ArrayList<>();
            for (int i = 0; i < binding.generatedVariantsContainer.getChildCount(); i++) {
                View row = binding.generatedVariantsContainer.getChildAt(i);
                Object tagObj = row.getTag();
                if (!(tagObj instanceof VariantRowTag)) {
                    continue;
                }
                VariantRowTag rowTag = (VariantRowTag) tagObj;

                ProductVariant variant = new ProductVariant();
                variant.setOptions(rowTag.options);

                Object imageTag = rowTag.binding.variantImage.getTag();
                if (imageTag instanceof Uri) {
                    pendingVariantImageUris.put(variant, (Uri) imageTag);
                } else if (imageTag instanceof String) {
                    variant.setImageUrl((String) imageTag);
                }

                try {
                    String pmStr = getTrimmedText(rowTag.binding.variantPriceModifierEditText);
                    variant.setPriceModifier(pmStr.isEmpty() ? 0.0 : Double.parseDouble(pmStr));

                    variant.setSkuOverride(getTrimmedText(rowTag.binding.variantSkuOverrideEditText));

                    String vQtyStr = getTrimmedText(rowTag.binding.variantQuantityEditText);
                    int vQty = vQtyStr.isEmpty() ? DEFAULT_QUANTITY : Integer.parseInt(vQtyStr);
                    variant.setQuantity(vQty);
                    variant.setInStock(vQty == DEFAULT_QUANTITY || vQty > 0);
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing variant data", e);
                    continue;
                }
                generatedVariants.add(variant);
            }
            product.setVariants(generatedVariants);
        }

        product.setAllowBackorders(binding.allowBackordersSwitch.isChecked());
        product.setHideWhenOutOfStock(binding.hideWhenOutOfStockSwitch.isChecked());

        try {
            String taxStr = getTrimmedText(binding.taxRateEditText);
            product.setTaxRate(taxStr.isEmpty() ? 0.0 : Double.parseDouble(taxStr));

            String wStr = getTrimmedText(binding.weightEditText);
            product.setWeight(wStr.isEmpty() ? 0.0 : Double.parseDouble(wStr));
        } catch (Exception ignored) {
        }

        product.setWeightUnit(getSelectedDropdownValue(binding.weightUnitSpinner, R.array.weight_units_array));

        List<PriceSlab> bulkDiscounts = new ArrayList<>();
        for (int i = 0; i < binding.bulkPricingContainer.getChildCount(); i++) {
            View rowView = binding.bulkPricingContainer.getChildAt(i);
            Object tag = rowView.getTag();
            if (!(tag instanceof LayoutPriceSlabRowBinding)) {
                continue;
            }
            LayoutPriceSlabRowBinding rowBinding = (LayoutPriceSlabRowBinding) tag;
            try {
                int start = Integer.parseInt(getTrimmedText(rowBinding.startQtyEditText));
                int end = Integer.parseInt(getTrimmedText(rowBinding.endQtyEditText));
                double price = Double.parseDouble(getTrimmedText(rowBinding.slabPriceEditText));
                if (start > 0 && end > 0 && price > 0) {
                    bulkDiscounts.add(new PriceSlab(start, end, price));
                }
            } catch (Exception ignored) {
            }
        }
        product.setBulkDiscounts(bulkDiscounts);

        Map<String, String> customFields = new HashMap<>();
        for (int i = 0; i < binding.customFieldsContainer.getChildCount(); i++) {
            View rowView = binding.customFieldsContainer.getChildAt(i);
            Object tag = rowView.getTag();
            if (!(tag instanceof LayoutCustomFieldRowBinding)) {
                continue;
            }
            LayoutCustomFieldRowBinding rowBinding = (LayoutCustomFieldRowBinding) tag;
            String key = getTrimmedText(rowBinding.customFieldKeyEditText);
            String value = getTrimmedText(rowBinding.customFieldValueEditText);
            if (!key.isEmpty()) {
                customFields.put(key, value);
            }
        }
        product.setCustomFields(customFields);

        uploadAllMediaAndSaveProduct(product);
    }

    private static String getTrimmedText(@NonNull android.widget.TextView view) {
        return view.getText() != null ? view.getText().toString().trim() : "";
    }

    private static final class UploadSlot {
        final Uri uri;
        final ProductVariant variant;
        final boolean isMainMedia;

        UploadSlot(Uri uri, ProductVariant variant, boolean isMainMedia) {
            this.uri = uri;
            this.variant = variant;
            this.isMainMedia = isMainMedia;
        }
    }

    private void uploadAllMediaAndSaveProduct(Product product) {
        List<UploadSlot> uploadsToPerform = new ArrayList<>();

        for (Uri uri : selectedMediaUris) {
            uploadsToPerform.add(new UploadSlot(uri, null, true));
        }

        if (product.isHasVariants() && product.getVariants() != null) {
            for (ProductVariant variant : product.getVariants()) {
                Uri variantUri = pendingVariantImageUris.get(variant);
                if (variantUri != null) {
                    uploadsToPerform.add(new UploadSlot(variantUri, variant, false));
                }
            }
        }

        if (uploadsToPerform.isEmpty()) {
            product.setMedia(new ArrayList<>(existingMediaItems));
            saveProductToFirestore(product);
            return;
        }

        List<MediaItem> newlyUploadedMedia = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger uploadCounter = new AtomicInteger(uploadsToPerform.size());
        final boolean[] errorOccurred = {false};

        for (UploadSlot slot : uploadsToPerform) {
            uploadSingleFile(slot.uri, new MediaUploadCallback() {
                @Override
                public void onSuccess(MediaItem mediaItem) {
                    if (slot.isMainMedia) {
                        newlyUploadedMedia.add(mediaItem);
                    } else if (slot.variant != null) {
                        slot.variant.setImageUrl(mediaItem.getUrl());
                    }
                    checkAndFinalize();
                }

                @Override
                public void onFailure(String message) {
                    if (!errorOccurred[0]) {
                        errorOccurred[0] = true;
                        showError(getString(R.string.product_error_upload_failed, message));
                    }
                }

                private void checkAndFinalize() {
                    if (uploadCounter.decrementAndGet() == 0 && !errorOccurred[0]) {
                        List<MediaItem> finalMediaList = new ArrayList<>(existingMediaItems);
                        finalMediaList.addAll(newlyUploadedMedia);
                        product.setMedia(finalMediaList);
                        saveProductToFirestore(product);
                    }
                }
            });
        }
    }

    private void uploadSingleFile(final Uri uri, final MediaUploadCallback callback) {
        MediaManager.get().upload(uri)
                .unsigned(BuildConfig.CLOUDINARY_UPLOAD_PRESET)
                .option("resource_type", "auto")
                .callback(new UploadCallback() {
                    @Override
                    public void onStart(String requestId) {
                    }

                    @Override
                    public void onProgress(String requestId, long bytes, long totalBytes) {
                    }

                    @Override
                    public void onSuccess(String requestId, Map resultData) {
                        String url = (String) resultData.get("secure_url");
                        String type = (String) resultData.get("resource_type");
                        MediaItem item = new MediaItem(url, type);
                        callback.onSuccess(item);
                    }

                    @Override
                    public void onError(String requestId, ErrorInfo error) {
                        callback.onFailure(error.getDescription());
                    }

                    @Override
                    public void onReschedule(String requestId, ErrorInfo error) {
                    }
                })
                .dispatch();
    }

    private void saveProductToFirestore(Product product) {
        if (productIdToEdit != null) {
            if (existingCreatedAt != null) {
                product.setCreatedAt(existingCreatedAt);
            }
            product.setVisibleInCatalogue(existingVisibleInCatalogue);
            db.collection("products").document(productIdToEdit)
                    .set(product, SetOptions.merge())
                    .addOnSuccessListener(aVoid -> handler.post(() -> {
                        Toast.makeText(this, R.string.product_updated_success, Toast.LENGTH_SHORT).show();
                        finish();
                    }))
                    .addOnFailureListener(e -> showError(getString(R.string.product_error_update, e.getMessage())));
        } else {
            db.collection("products").add(product)
                    .addOnSuccessListener(doc -> handler.post(() -> {
                        Toast.makeText(this, R.string.product_saved_success, Toast.LENGTH_SHORT).show();
                        finish();
                    }))
                    .addOnFailureListener(e -> showError(getString(R.string.product_error_save, e.getMessage())));
        }
    }

    interface MediaUploadCallback {
        void onSuccess(MediaItem mediaItem);

        void onFailure(String message);
    }

    private void showError(String message) {
        handler.post(() -> {
            setLoading(false);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
    }

    private void setLoading(boolean isLoading) {
        handler.post(() -> {
            if (isLoading) {
                MotionHelper.crossfade(binding.progressBar, null);
                binding.buttonSaveProduct.setEnabled(false);
                binding.buttonSaveProduct.setAlpha(0.6f);
                binding.buttonSaveProduct.setText(R.string.product_saving);
            } else {
                MotionHelper.crossfade(null, binding.progressBar);
                binding.buttonSaveProduct.setEnabled(true);
                binding.buttonSaveProduct.setAlpha(1.0f);
                binding.buttonSaveProduct.setText(R.string.product_save);
            }
        });
    }

    private void fetchAndPopulateProductData(String productId) {
        setLoading(true);
        db.collection("products").document(productId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    setLoading(false);
                    if (documentSnapshot.exists()) {
                        Product product = documentSnapshot.toObject(Product.class);
                        if (product != null) {
                            product.setId(documentSnapshot.getId());
                            existingCreatedAt = product.getCreatedAt();
                            existingVisibleInCatalogue = product.isVisibleInCatalogue();
                            populateForm(product);
                        }
                    } else {
                        showError(getString(R.string.product_error_not_found));
                        finish();
                    }
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    showError(getString(R.string.product_error_generic, e.getMessage()));
                    finish();
                });
    }

    private void populateForm(Product product) {
        binding.productTitleEditText.setText(product.getTitle());
        binding.productDescriptionEditText.setText(product.getDescription());
        binding.productSkuEditText.setText(product.getSku());
        binding.productMoqEditText.setText(String.valueOf(product.getMinOrderQty()));
        if (product.getTags() != null) {
            binding.productTagsEditText.setText(String.join(", ", product.getTags()));
        }

        binding.productPriceEditText.setText(String.format(Locale.US, "%.2f", product.getPrice()));
        binding.productDiscountPriceEditText.setText(String.format(Locale.US, "%.2f", product.getDiscountedPrice()));

        if (product.getPriceUnit() != null && !product.getPriceUnit().isEmpty()) {
            binding.priceUnitSpinner.setText(product.getPriceUnit(), false);
        }

        binding.bulkPricingContainer.removeAllViews();
        if (product.getBulkDiscounts() != null) {
            for (PriceSlab slab : product.getBulkDiscounts()) {
                addPriceSlabRow(slab);
            }
        }

        binding.inStockSwitch.setChecked(product.isInStock());

        int availableQty = product.getAvailableQuantity();
        if (availableQty == DEFAULT_QUANTITY) {
            binding.quantityEditText.setText("");
        } else {
            binding.quantityEditText.setText(String.valueOf(availableQty));
        }

        binding.allowBackordersSwitch.setChecked(product.isAllowBackorders());
        binding.hideWhenOutOfStockSwitch.setChecked(product.isHideWhenOutOfStock());
        binding.allowBackordersSwitch.setEnabled(true);
        binding.hideWhenOutOfStockSwitch.setEnabled(true);

        binding.taxRateEditText.setText(String.format(Locale.US, "%.1f", product.getTaxRate()));
        binding.weightEditText.setText(String.format(Locale.US, "%.2f", product.getWeight()));

        if (product.getWeightUnit() != null && !product.getWeightUnit().isEmpty()) {
            binding.weightUnitSpinner.setText(product.getWeightUnit(), false);
        }

        binding.customFieldsContainer.removeAllViews();
        if (product.getCustomFields() != null) {
            for (Map.Entry<String, String> entry : product.getCustomFields().entrySet()) {
                addCustomFieldRow(entry.getKey(), entry.getValue());
            }
        }

        binding.hasVariantsSwitch.setChecked(product.isHasVariants());
        toggleVariantMode(product.isHasVariants());

        if (product.isHasVariants()) {
            binding.variantOptionsContainer.removeAllViews();
            if (product.getVariantOptions() != null) {
                for (Map.Entry<String, List<String>> entry : product.getVariantOptions().entrySet()) {
                    addVariantOptionRowWithData(entry.getKey(), String.join(",", entry.getValue()));
                }
            }
            generateAndDisplayVariantsForEdit(product.getVariants());
        }

        existingMediaItems.clear();
        selectedMediaUris.clear();
        if (product.getMedia() != null) {
            existingMediaItems.addAll(product.getMedia());
        }
        updateMediaPreview();
    }

    private void generateAndDisplayVariantsForEdit(@Nullable List<ProductVariant> existingVariants) {
        binding.generatedVariantsContainer.removeAllViews();
        if (existingVariants == null) {
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        for (ProductVariant variant : existingVariants) {
            Map<String, String> combination = variant.getOptions();
            if (combination == null) {
                continue;
            }

            LayoutGeneratedVariantRowBinding rowBinding = LayoutGeneratedVariantRowBinding.inflate(
                    inflater,
                    binding.generatedVariantsContainer,
                    false
            );
            View rowView = rowBinding.getRoot();
            rowView.setTag(new VariantRowTag(rowBinding, combination));

            rowBinding.variantNameText.setText(formatCombinationName(combination));
            rowBinding.variantPriceModifierEditText.setText(String.format(Locale.US, "%.2f", variant.getPriceModifier()));
            rowBinding.variantSkuOverrideEditText.setText(variant.getSkuOverride());

            int variantQty = variant.getQuantity();
            if (variantQty == DEFAULT_QUANTITY) {
                rowBinding.variantQuantityEditText.setText("");
            } else {
                rowBinding.variantQuantityEditText.setText(String.valueOf(variantQty));
            }

            if (variant.getImageUrl() != null && !variant.getImageUrl().isEmpty()) {
                applyVariantPhotoStyle(rowBinding.variantImage);
                Glide.with(this)
                        .load(variant.getImageUrl())
                        .centerCrop()
                        .placeholder(R.color.md_theme_surfaceContainerHigh)
                        .error(R.drawable.ic_add_photo)
                        .into(rowBinding.variantImage);
                rowBinding.variantImage.setTag(variant.getImageUrl());
            }

            rowBinding.buttonSelectVariantImage.setOnClickListener(v -> {
                targetVariantImageView = rowBinding.variantImage;
                variantImagePickerLauncher.launch("image/*");
            });
            rowBinding.buttonRemoveVariant.setOnClickListener(
                    v -> binding.generatedVariantsContainer.removeView(rowView)
            );
            binding.generatedVariantsContainer.addView(rowView);
        }
    }
}
