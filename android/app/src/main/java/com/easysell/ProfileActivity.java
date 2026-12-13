package com.easysell;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.easysell.databinding.ActivityProfileBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.StoreClaimSyncResult;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.ProfileHelper;
import com.easysell.utils.ProfileSnapshotCache;
import com.easysell.utils.SellerTabNavHelper;
import com.easysell.utils.ThemeHelper;
import com.easysell.viewmodel.ProfileViewModel;
import com.google.android.material.color.MaterialColors;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class ProfileActivity extends AppCompatActivity {

    private static final String TAG = "ProfileActivity";

    private static final String TOPIC_ORDERS = "admin_orders";
    private static final String TOPIC_USERS = "admin_new_users";
    private static final String TOPIC_PRODUCT_REQUESTS = "admin_product_requests";

    private ActivityProfileBinding binding;
    private FirebaseFirestore db;
    private PaymentAdminRepository paymentAdminRepository;
    private ProfileViewModel profileViewModel;
    private String userId;
    private SharedPreferences prefs;

    private String currentStoreHandle = "";
    private String currentCustomDomain = "";
    private String loadedProfileUrl = null;
    private String loadedSignatureUrl = null;
    private boolean hasBoundProfile = false;
    private boolean lastSwipeRefreshRequested = false;

    private final ActivityResultLauncher<Intent> editProfileLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) {
                    tryHydrateFromLocalCache();
                    if (profileViewModel != null && userId != null) {
                        profileViewModel.invalidateCacheFlag();
                        profileViewModel.loadProfile(userId, true);
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);

        db = FirebaseFirestore.getInstance();
        paymentAdminRepository = new PaymentAdminRepository();
        prefs = getSharedPreferences(ThemeHelper.PREFS_NAME, MODE_PRIVATE);
        profileViewModel = new ViewModelProvider(this).get(ProfileViewModel.class);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            userId = user.getUid();
        } else {
            Toast.makeText(this, R.string.profile_user_not_identified, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setupToolbar();
        setupHeroActions();
        setupThemeSelector();
        setupSwipeRefresh();
        setupStoreSettingsSwitches();
        setupNotificationSwitches();
        bindVersionFooter();
        SellerTabNavHelper.setup(
                this,
                binding.bottomNavInclude.sellerBottomNav,
                R.id.nav_store,
                () -> currentStoreHandle,
                () -> binding.scrollView.smoothScrollTo(0, 0)
        );

        MotionHelper.applyPressFeedback(
                binding.rewardsSection,
                binding.imgProfileView,
                binding.btnHeroEditProfile,
                binding.btnShareStorefront,
                binding.btnCopyStoreUrl,
                binding.rowSignature
        );

        observeProfileViewModel();

        if (!tryHydrateFromLocalCache() && !profileViewModel.hasSnapshot()) {
            binding.scrollView.setVisibility(View.GONE);
            MotionHelper.startShimmer(binding.skeletonLoading.getRoot());
        }
        profileViewModel.loadProfile(userId, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null) {
            SellerTabNavHelper.syncSelected(binding.bottomNavInclude.sellerBottomNav, R.id.nav_store);
        }
    }

    private void observeProfileViewModel() {
        profileViewModel.getUiState().observe(this, state -> {
            if (state == null || isFinishing() || isDestroyed()) {
                return;
            }
            if (state.loading && state.snapshot == null) {
                return;
            }
            binding.swipeRefresh.setRefreshing(false);
            MotionHelper.stopShimmer(binding.skeletonLoading.getRoot());
            MotionHelper.crossfade(binding.scrollView, null);

            if (state.snapshot != null) {
                if (state.snapshot.exists()) {
                    persistLocalCache(state.snapshot);
                    populateUI(state.snapshot);
                } else if (!hasBoundProfile) {
                    applyEmptyProfilePrompt();
                }
            } else if (state.errorMessage != null) {
                Log.e(TAG, "Error loading profile: " + state.errorMessage);
                if (!hasBoundProfile || lastSwipeRefreshRequested) {
                    Toast.makeText(this, R.string.profile_load_error, Toast.LENGTH_SHORT).show();
                }
            }
            lastSwipeRefreshRequested = false;
        });
    }

    private void setupToolbar() {
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    private void setupHeroActions() {
        View.OnClickListener openEditListener = v -> openEditProfile();
        binding.btnEditProfile.setOnClickListener(openEditListener);
        binding.btnHeroEditProfile.setOnClickListener(openEditListener);
        binding.btnCompleteProfile.setOnClickListener(openEditListener);

        View.OnClickListener copyStoreListener = v -> copyStorefrontUrl();
        binding.btnCopyStoreUrl.setOnClickListener(copyStoreListener);
        binding.storefrontUrlBar.setOnClickListener(copyStoreListener);

        binding.btnShareStorefront.setOnClickListener(v -> shareStorefrontUrl());

        binding.rewardsSection.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, RewardsConfigActivity.class);
            MotionHelper.startActivityTransition(ProfileActivity.this, intent);
        });
    }

    private void setupSwipeRefresh() {
        int primary = MaterialColors.getColor(
                binding.swipeRefresh,
                androidx.appcompat.R.attr.colorPrimary
        );
        int surfaceLow = MaterialColors.getColor(
                binding.swipeRefresh,
                com.google.android.material.R.attr.colorSurfaceContainerLowest
        );
        binding.swipeRefresh.setColorSchemeColors(primary);
        binding.swipeRefresh.setProgressBackgroundColorSchemeColor(surfaceLow);
        binding.swipeRefresh.setOnRefreshListener(() -> loadProfileData(true));
    }

    private void setupThemeSelector() {
        String currentMode = ThemeHelper.getSavedThemeMode(this);
        int checkedId = R.id.btn_theme_auto;
        if (ThemeHelper.MODE_LIGHT.equals(currentMode)) {
            checkedId = R.id.btn_theme_light;
        } else if (ThemeHelper.MODE_DARK.equals(currentMode)) {
            checkedId = R.id.btn_theme_dark;
        }
        binding.toggleThemeMode.check(checkedId);

        binding.toggleThemeMode.addOnButtonCheckedListener((group, btnId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            group.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            String selectedMode = ThemeHelper.MODE_SYSTEM;
            if (btnId == R.id.btn_theme_light) {
                selectedMode = ThemeHelper.MODE_LIGHT;
            } else if (btnId == R.id.btn_theme_dark) {
                selectedMode = ThemeHelper.MODE_DARK;
            }
            if (!selectedMode.equals(ThemeHelper.getSavedThemeMode(this))) {
                ThemeHelper.saveAndApplyThemeMode(this, selectedMode);
            }
        });
    }

    private void bindVersionFooter() {
        binding.tvVersionFooter.setText(getString(
                R.string.profile_version_footer,
                getString(R.string.app_name),
                BuildConfig.VERSION_NAME
        ));
    }

    private void openEditProfile() {
        Intent intent = new Intent(ProfileActivity.this, EditProfileActivity.class);
        if (MotionHelper.areAnimationsEnabled(this)) {
            editProfileLauncher.launch(intent);
            overridePendingTransition(R.anim.easysell_activity_open_enter, R.anim.easysell_activity_open_exit);
        } else {
            editProfileLauncher.launch(intent);
        }
    }

    // --- CACHE & DATA LOADING ---

    private boolean tryHydrateFromLocalCache() {
        JSONObject cached = ProfileSnapshotCache.read(prefs, userId);
        if (cached == null) {
            return false;
        }
        applyProfileData(
                cached.optString("businessName", ""),
                cached.optString("ownerName", ""),
                cached.optString("phone", ""),
                cached.optString("gstin", ""),
                cached.optString("address", ""),
                cached.optString("storeHandle", ""),
                cached.optString("customDomain", ""),
                cached.optString("profileImageUrl", ""),
                cached.optString("signatureImageUrl", ""),
                cached.optString("storeMode", "public"),
                cached.optBoolean("inventoryTracking", true),
                cached.optBoolean("requestProductEnabled", false),
                cached.optString("contactEmail", ""),
                cached.optString("contactPhone", ""),
                cached.optString("contactWhatsapp", ""),
                cached.optString("contactAddress", ""),
                cached.optBoolean("rewardsEnabled", false),
                cached.optDouble("rewardsPointsPerRupee", 1.0),
                false
        );
        hasBoundProfile = true;
        return true;
    }

    private void persistLocalCache(@NonNull DocumentSnapshot doc) {
        ProfileSnapshotCache.writeFromDocument(prefs, userId, doc);
    }

    private void loadProfileData(boolean userInitiated) {
        lastSwipeRefreshRequested = userInitiated;
        profileViewModel.loadProfile(userId, userInitiated);
    }

    private void applyEmptyProfilePrompt() {
        applyProfileData(
                "", "", "", "", "", "", "", "", "",
                "public", true, false,
                "", "", "", "",
                false, 1.0, hasBoundProfile
        );
    }

    private void populateUI(@NonNull DocumentSnapshot doc) {
        Boolean inventoryTracking = doc.getBoolean("inventoryTracking");
        Boolean requestProductEnabled = doc.getBoolean("requestProductEnabled");
        Boolean rewardsEnabled = doc.getBoolean("rewardsEnabled");
        Double ppr = doc.getDouble("rewardsPointsPerRupee");

        applyProfileData(
                doc.getString("businessName"),
                doc.getString("ownerName"),
                doc.getString("phone"),
                doc.getString("gstin"),
                doc.getString("address"),
                doc.getString("storeHandle"),
                doc.getString("customDomain"),
                doc.getString("profileImageUrl"),
                doc.getString("signatureImageUrl"),
                doc.getString("storeMode"),
                inventoryTracking == null || inventoryTracking,
                requestProductEnabled != null && requestProductEnabled,
                doc.getString("contactEmail"),
                doc.getString("contactPhone"),
                doc.getString("contactWhatsapp"),
                doc.getString("contactAddress"),
                rewardsEnabled != null && rewardsEnabled,
                ppr != null ? ppr : 1.0,
                hasBoundProfile
        );
        hasBoundProfile = true;
    }

    private void applyProfileData(
            @Nullable String businessName,
            @Nullable String ownerName,
            @Nullable String phone,
            @Nullable String gstin,
            @Nullable String address,
            @Nullable String storeHandle,
            @Nullable String customDomain,
            @Nullable String profileUrl,
            @Nullable String signatureUrl,
            @Nullable String storeMode,
            boolean isInventoryOn,
            boolean isRequestOn,
            @Nullable String contactEmail,
            @Nullable String contactPhone,
            @Nullable String contactWhatsapp,
            @Nullable String contactAddress,
            boolean isRewardsOn,
            double rewardsPpr,
            boolean animateChanges
    ) {
        currentStoreHandle = ProfileHelper.trimOrEmpty(storeHandle);
        currentCustomDomain = ProfileHelper.trimOrEmpty(customDomain);

        if (!currentStoreHandle.isEmpty()) {
            binding.tvStoreHandleHeader.setText(
                    getString(R.string.profile_store_handle_format, currentStoreHandle)
            );
            binding.tvStoreHandleHeader.setVisibility(View.VISIBLE);
        } else {
            binding.tvStoreHandleHeader.setVisibility(View.GONE);
        }

        boolean hasBusinessName = ProfileHelper.isConfigured(businessName);
        boolean hasOwnerName = ProfileHelper.isConfigured(ownerName);

        binding.tvBusinessNameHeader.setText(
                hasBusinessName
                        ? businessName.trim()
                        : getString(R.string.profile_unset_business)
        );
        if (hasOwnerName) {
            binding.tvOwnerNameHeader.setText(ownerName.trim());
            binding.tvOwnerNameHeader.setVisibility(View.VISIBLE);
        } else if (!hasBusinessName) {
            binding.tvOwnerNameHeader.setText(R.string.profile_unset_owner_prompt);
            binding.tvOwnerNameHeader.setVisibility(View.VISIBLE);
        } else {
            binding.tvOwnerNameHeader.setVisibility(View.GONE);
        }

        boolean isPublic = !ProfileHelper.isConfigured(storeMode)
                || "public".equalsIgnoreCase(storeMode.trim());
        updateStoreStatusBadge(isPublic);

        boolean preferCustom = prefs.getBoolean("prefer_custom_domain", false);
        String storefrontHost = ProfileHelper.resolveStorefrontHost(
                currentStoreHandle,
                BuildConfig.STOREFRONT_BASE_DOMAIN,
                currentCustomDomain,
                preferCustom
        );
        if (!storefrontHost.isEmpty()) {
            binding.tvStorefrontUrl.setText(storefrontHost);
            binding.btnCopyStoreUrl.setVisibility(View.VISIBLE);
        } else {
            binding.tvStorefrontUrl.setText(R.string.profile_hero_url_placeholder);
            binding.btnCopyStoreUrl.setVisibility(View.GONE);
        }

        // Readiness card
        ProfileHelper.CompletenessResult completeness = ProfileHelper.calculateCompleteness(
                businessName, storeHandle, phone, address,
                contactEmail, contactPhone, contactWhatsapp, signatureUrl
        );
        updateReadinessCard(completeness, animateChanges);

        // Business details rows (tap-to-copy when filled, tap-to-edit when empty)
        bindDetailRow(binding.rowBusinessPhone, binding.tvPhoneView, phone, R.string.profile_label_phone);
        bindDetailRow(binding.rowGstin, binding.tvGstView, gstin, R.string.profile_label_gstin);
        bindDetailRow(binding.rowBusinessAddress, binding.tvAddressView, address, R.string.profile_label_business_address);

        // Contact details rows
        bindDetailRow(binding.rowContactEmail, binding.tvContactEmail, contactEmail, R.string.profile_label_email);
        bindDetailRow(binding.rowContactPhone, binding.tvContactPhone, contactPhone, R.string.profile_label_support_phone);
        bindDetailRow(binding.rowContactWhatsapp, binding.tvContactWhatsapp, contactWhatsapp, R.string.profile_label_whatsapp);
        bindDetailRow(binding.rowContactAddress, binding.tvContactAddress, contactAddress, R.string.profile_label_support_address);

        // Images (deduplicated)
        bindProfileAvatar(profileUrl);
        bindSignaturePreview(signatureUrl);

        // Switches
        setSwitchCheckedSilently(binding.switchStoreMode, isPublic, this::onStoreModeToggle);
        setSwitchCheckedSilently(binding.switchInventoryTracking, isInventoryOn, this::onInventoryTrackingToggle);
        setSwitchCheckedSilently(binding.switchRequestProduct, isRequestOn, this::onRequestProductToggle);
        setSwitchCheckedSilently(binding.switchRewardsEnabled, isRewardsOn, this::onRewardsToggle);

        String pprStr = String.valueOf((int) Math.max(0, Math.round(rewardsPpr)));
        binding.tvRewardsSummary.setText(isRewardsOn
                ? getString(R.string.profile_rewards_enabled_rate, pprStr)
                : getString(R.string.profile_rewards_disabled_default));
    }

    private void updateStoreStatusBadge(boolean isPublic) {
        if (isPublic) {
            binding.tvStoreStatusBadge.setText(R.string.profile_status_public);
            binding.tvStoreStatusBadge.setBackgroundResource(R.drawable.bg_chip_green);
            binding.tvStoreStatusBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.md_theme_onTertiaryContainer)
            );
        } else {
            binding.tvStoreStatusBadge.setText(R.string.profile_status_private);
            binding.tvStoreStatusBadge.setBackgroundResource(R.drawable.bg_chip_orange);
            binding.tvStoreStatusBadge.setTextColor(
                    ContextCompat.getColor(this, R.color.md_theme_onWarningContainer)
            );
        }
    }

    private void updateReadinessCard(
            @NonNull ProfileHelper.CompletenessResult completeness,
            boolean animateChanges
    ) {
        if (animateChanges && binding.cardReadiness.getParent() instanceof ViewGroup) {
            AutoTransition transition = new AutoTransition();
            transition.setDuration(180);
            TransitionManager.beginDelayedTransition((ViewGroup) binding.cardReadiness.getParent(), transition);
        }
        if (completeness.isComplete()) {
            binding.cardReadiness.setVisibility(View.GONE);
            return;
        }
        binding.cardReadiness.setVisibility(View.VISIBLE);
        binding.tvReadinessSubtitle.setText(getString(
                R.string.profile_readiness_progress_format,
                completeness.completedSteps,
                completeness.totalSteps
        ));
        MotionHelper.animateProgress(binding.progressReadiness, completeness.percent);
    }

    private void bindDetailRow(
            @NonNull View rowView,
            @NonNull TextView valueView,
            @Nullable String rawValue,
            @StringRes int labelRes
    ) {
        if (ProfileHelper.isConfigured(rawValue)) {
            String trimmed = rawValue.trim();
            valueView.setText(trimmed);
            valueView.setTextColor(MaterialColors.getColor(valueView, com.google.android.material.R.attr.colorOnSurface));
            String label = getString(labelRes);
            rowView.setContentDescription(getString(R.string.profile_cd_copy_field, label));
            rowView.setOnClickListener(v -> copyTextToClipboard(label, trimmed));
        } else {
            valueView.setText(R.string.profile_not_added);
            valueView.setTextColor(MaterialColors.getColor(valueView, com.google.android.material.R.attr.colorOnSurfaceVariant));
            rowView.setContentDescription(getString(labelRes));
            rowView.setOnClickListener(v -> openEditProfile());
        }
    }

    private void bindProfileAvatar(@Nullable String profileUrl) {
        String cleanUrl = ProfileHelper.trimOrEmpty(profileUrl);
        if (cleanUrl.isEmpty()) {
            loadedProfileUrl = null;
            resetAvatarPlaceholder();
            return;
        }
        if (Objects.equals(cleanUrl, loadedProfileUrl)) {
            return;
        }
        loadedProfileUrl = cleanUrl;
        int avatarPx = dpToPx(72);
        binding.imgProfileView.setPadding(0, 0, 0, 0);
        binding.imgProfileView.setImageTintList(null);

        if (MotionHelper.areAnimationsEnabled(this)) {
            Glide.with(this)
                    .load(cleanUrl)
                    .override(avatarPx, avatarPx)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.bg_circle_gray)
                    .transition(DrawableTransitionOptions.withCrossFade(180))
                    .circleCrop()
                    .into(binding.imgProfileView);
        } else {
            Glide.with(this)
                    .load(cleanUrl)
                    .override(avatarPx, avatarPx)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .placeholder(R.drawable.bg_circle_gray)
                    .circleCrop()
                    .into(binding.imgProfileView);
        }
        binding.imgProfileView.setOnClickListener(v -> showFullScreenImage(cleanUrl, false));
    }

    private void resetAvatarPlaceholder() {
        int pad = getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        Glide.with(this).clear(binding.imgProfileView);
        binding.imgProfileView.setPadding(pad, pad, pad, pad);
        binding.imgProfileView.setImageResource(R.drawable.ic_person);
        binding.imgProfileView.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant)));
        binding.imgProfileView.setOnClickListener(null);
    }

    private void bindSignaturePreview(@Nullable String signatureUrl) {
        String cleanUrl = ProfileHelper.trimOrEmpty(signatureUrl);

        if (cleanUrl.isEmpty()) {
            loadedSignatureUrl = null;
            Glide.with(this).clear(binding.imgSignatureView);
            binding.signaturePreviewFrame.setBackgroundResource(R.drawable.bg_icon_well_tonal);
            binding.imgSignatureView.setAlpha(0.45f);
            binding.imgSignatureView.setImageResource(R.drawable.ic_image_placeholder);
            binding.tvSignatureStatus.setText(R.string.profile_signature_missing);
            binding.tvSignatureStatus.setTextColor(
                    MaterialColors.getColor(binding.tvSignatureStatus, com.google.android.material.R.attr.colorOnSurfaceVariant)
            );
            binding.rowSignature.setOnClickListener(v -> openEditProfile());
            return;
        }

        binding.signaturePreviewFrame.setBackgroundResource(R.drawable.bg_signature_paper);
        binding.imgSignatureView.setAlpha(1.0f);
        binding.tvSignatureStatus.setText(R.string.profile_signature_ready);
        binding.tvSignatureStatus.setTextColor(
                MaterialColors.getColor(binding.tvSignatureStatus, androidx.appcompat.R.attr.colorPrimary)
        );
        binding.rowSignature.setOnClickListener(v -> showFullScreenImage(cleanUrl, true));

        if (!Objects.equals(cleanUrl, loadedSignatureUrl)) {
            loadedSignatureUrl = cleanUrl;
            Glide.with(this)
                    .load(cleanUrl)
                    .override(dpToPx(96), dpToPx(44))
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .fitCenter()
                    .into(binding.imgSignatureView);
        }
    }

    private void copyStorefrontUrl() {
        boolean preferCustom = prefs.getBoolean("prefer_custom_domain", false);
        String url = ProfileHelper.resolveStorefrontUrl(
                currentStoreHandle,
                BuildConfig.STOREFRONT_BASE_DOMAIN,
                currentCustomDomain,
                preferCustom
        );
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.profile_handle_required_sync, Toast.LENGTH_SHORT).show();
            openEditProfile();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("storefront_url", url));
        }
        binding.btnCopyStoreUrl.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        Toast.makeText(this, R.string.profile_toast_url_copied, Toast.LENGTH_SHORT).show();
    }

    private void shareStorefrontUrl() {
        boolean preferCustom = prefs.getBoolean("prefer_custom_domain", false);
        String url = ProfileHelper.resolveStorefrontUrl(
                currentStoreHandle,
                BuildConfig.STOREFRONT_BASE_DOMAIN,
                currentCustomDomain,
                preferCustom
        );
        if (url.isEmpty()) {
            Toast.makeText(this, R.string.profile_handle_required_sync, Toast.LENGTH_SHORT).show();
            openEditProfile();
            return;
        }
        binding.btnShareStorefront.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.profile_share_subject, getString(R.string.app_name)));
        shareIntent.putExtra(Intent.EXTRA_TEXT, getString(R.string.profile_share_message, getString(R.string.app_name), url));
        startActivity(Intent.createChooser(shareIntent, getString(R.string.profile_action_share_store)));
    }

    private void copyTextToClipboard(@NonNull String label, @NonNull String value) {
        if (TextUtils.isEmpty(value)) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
        }
        binding.scrollView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        Toast.makeText(this, getString(R.string.profile_toast_field_copied, label), Toast.LENGTH_SHORT).show();
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp,
                getResources().getDisplayMetrics()
        ));
    }

    // --- FULL SCREEN IMAGE VIEWER ---

    private void showFullScreenImage(String imageUrl, boolean lightBacking) {
        if (imageUrl == null || imageUrl.isEmpty()) {
            return;
        }
        Intent intent = new Intent(this, FullScreenImageActivity.class);
        intent.putExtra(FullScreenImageActivity.EXTRA_IMAGE_URL, imageUrl);
        intent.putExtra(FullScreenImageActivity.EXTRA_LIGHT_BACKING, lightBacking);
        MotionHelper.startActivityTransition(this, intent);
    }

    // --- STORE SETTINGS & NOTIFICATIONS ---

    private void setupStoreSettingsSwitches() {
        setSwitchCheckedSilently(binding.switchStoreMode, true, this::onStoreModeToggle);
        setSwitchCheckedSilently(binding.switchInventoryTracking, true, this::onInventoryTrackingToggle);
        setSwitchCheckedSilently(binding.switchRequestProduct, false, this::onRequestProductToggle);
        setSwitchCheckedSilently(binding.switchRewardsEnabled, false, this::onRewardsToggle);
    }

    private void setSwitchCheckedSilently(
            CompoundButton switchButton,
            boolean checked,
            CompoundButton.OnCheckedChangeListener listener
    ) {
        switchButton.setOnCheckedChangeListener(null);
        switchButton.setChecked(checked);
        switchButton.setOnCheckedChangeListener(listener);
    }

    private void persistStoreSetting(
            String fieldKey,
            Object value,
            CompoundButton switchButton,
            CompoundButton.OnCheckedChangeListener listener,
            boolean newCheckedState,
            String successMessage,
            String failurePrefix,
            @Nullable Runnable onSuccessUi
    ) {
        switchButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        Map<String, Object> userPatch = new HashMap<>();
        userPatch.put(fieldKey, value);
        userPatch.put("userType", "seller");

        switchButton.setEnabled(false);
        db.collection("users").document(userId)
                .set(userPatch, SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    Map<String, Object> storeMeta = new HashMap<>();
                    storeMeta.put(fieldKey, value);

                    paymentAdminRepository.syncCurrentSellerClaim(
                            currentStoreHandle,
                            storeMeta,
                            new PaymentAdminRepository.ResultCallback<StoreClaimSyncResult>() {
                                @Override
                                public void onSuccess(StoreClaimSyncResult data) {
                                    runOnUiThread(() -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        switchButton.setEnabled(true);
                                        if (onSuccessUi != null) {
                                            onSuccessUi.run();
                                        }
                                        Toast.makeText(ProfileActivity.this, successMessage, Toast.LENGTH_SHORT).show();
                                    });
                                }

                                @Override
                                public void onError(String message, String code) {
                                    Log.e(TAG, "Storefront sync failed for " + fieldKey + " [" + code + "]: " + message);
                                    runOnUiThread(() -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        switchButton.setEnabled(true);
                                        setSwitchCheckedSilently(switchButton, !newCheckedState, listener);
                                        String detail = "STORE_SCOPE_REQUIRED".equals(code)
                                                ? getString(R.string.profile_handle_required_sync)
                                                : message;
                                        Toast.makeText(
                                                ProfileActivity.this,
                                                getString(R.string.profile_setting_error_format, failurePrefix, detail),
                                                Toast.LENGTH_LONG
                                        ).show();
                                    });
                                }
                            });
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    Log.e(TAG, "Failed to save " + fieldKey + " to Firestore", e);
                    switchButton.setEnabled(true);
                    setSwitchCheckedSilently(switchButton, !newCheckedState, listener);
                    Toast.makeText(
                            this,
                            getString(R.string.profile_setting_error_format, failurePrefix, e.getMessage()),
                            Toast.LENGTH_LONG
                    ).show();
                });
    }

    private void onStoreModeToggle(CompoundButton buttonView, boolean isChecked) {
        String newMode = isChecked ? "public" : "private";
        persistStoreSetting(
                "storeMode",
                newMode,
                buttonView,
                this::onStoreModeToggle,
                isChecked,
                getString(R.string.profile_store_mode_updated, newMode),
                getString(R.string.profile_store_mode_error),
                () -> updateStoreStatusBadge(isChecked)
        );
    }

    private void onInventoryTrackingToggle(CompoundButton buttonView, boolean isChecked) {
        persistStoreSetting(
                "inventoryTracking",
                isChecked,
                buttonView,
                this::onInventoryTrackingToggle,
                isChecked,
                getString(isChecked ? R.string.profile_inventory_enabled : R.string.profile_inventory_disabled),
                getString(R.string.profile_inventory_error),
                null
        );
    }

    private void setupNotificationSwitches() {
        boolean isOrdersEnabled = prefs.getBoolean(TOPIC_ORDERS, true);
        boolean isUsersEnabled = prefs.getBoolean(TOPIC_USERS, true);
        boolean isRequestAlertsEnabled = prefs.getBoolean(TOPIC_PRODUCT_REQUESTS, true);

        setSwitchCheckedSilently(binding.switchNotifyOrders, isOrdersEnabled, this::onOrdersToggle);
        setSwitchCheckedSilently(binding.switchNotifyUsers, isUsersEnabled, this::onUsersToggle);
        setSwitchCheckedSilently(binding.switchNotifyRequests, isRequestAlertsEnabled, this::onRequestAlertsToggle);
    }

    private void onOrdersToggle(CompoundButton buttonView, boolean isChecked) {
        toggleSubscription(TOPIC_ORDERS, isChecked, binding.switchNotifyOrders, this::onOrdersToggle);
    }

    private void onUsersToggle(CompoundButton buttonView, boolean isChecked) {
        toggleSubscription(TOPIC_USERS, isChecked, binding.switchNotifyUsers, this::onUsersToggle);
    }

    private void onRequestAlertsToggle(CompoundButton buttonView, boolean isChecked) {
        toggleSubscription(TOPIC_PRODUCT_REQUESTS, isChecked, binding.switchNotifyRequests, this::onRequestAlertsToggle);
    }

    private void onRequestProductToggle(CompoundButton buttonView, boolean isChecked) {
        persistStoreSetting(
                "requestProductEnabled",
                isChecked,
                buttonView,
                this::onRequestProductToggle,
                isChecked,
                getString(isChecked ? R.string.profile_requests_enabled : R.string.profile_requests_disabled),
                getString(R.string.profile_requests_error),
                null
        );
    }

    private void onRewardsToggle(CompoundButton buttonView, boolean isChecked) {
        persistStoreSetting(
                "rewardsEnabled",
                isChecked,
                buttonView,
                this::onRewardsToggle,
                isChecked,
                getString(isChecked ? R.string.profile_rewards_enabled_toast : R.string.profile_rewards_disabled_toast),
                getString(R.string.profile_rewards_error),
                () -> binding.tvRewardsSummary.setText(getString(
                        isChecked ? R.string.profile_rewards_enabled_default : R.string.profile_rewards_disabled_default))
        );
    }

    private void toggleSubscription(
            String baseTopic,
            boolean enable,
            CompoundButton switchButton,
            CompoundButton.OnCheckedChangeListener listener
    ) {
        switchButton.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (currentStoreHandle.isEmpty()) {
            Toast.makeText(this, R.string.profile_handle_missing, Toast.LENGTH_SHORT).show();
            setSwitchCheckedSilently(switchButton, !enable, listener);
            return;
        }

        String fullTopic = baseTopic + "_" + currentStoreHandle;
        if (enable) {
            FirebaseMessaging.getInstance().subscribeToTopic(fullTopic)
                    .addOnCompleteListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (task.isSuccessful()) {
                            prefs.edit().putBoolean(baseTopic, true).apply();
                        } else {
                            setSwitchCheckedSilently(switchButton, false, listener);
                            Toast.makeText(this, R.string.profile_topic_subscribe_failed, Toast.LENGTH_SHORT).show();
                        }
                    });
        } else {
            FirebaseMessaging.getInstance().unsubscribeFromTopic(fullTopic)
                    .addOnCompleteListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        prefs.edit().putBoolean(baseTopic, false).apply();
                    });
        }
    }
}
