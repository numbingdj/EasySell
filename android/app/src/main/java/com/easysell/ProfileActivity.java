package com.easysell;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.easysell.databinding.ActivityProfileBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.StoreClaimSyncResult;
import com.easysell.utils.EdgeToEdgeHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;

public class ProfileActivity extends AppCompatActivity {

    private static final String TAG = "ProfileActivity";
    private ActivityProfileBinding binding;
    private FirebaseFirestore db;
    private PaymentAdminRepository paymentAdminRepository;
    private String userId;
    private SharedPreferences prefs;
    private String currentStoreHandle = "";

    // TOPIC NAMES (Base topics, actual topics append "_" + storeHandle)
    private static final String TOPIC_ORDERS = "admin_orders";
    private static final String TOPIC_USERS = "admin_new_users";
    private static final String TOPIC_PRODUCT_REQUESTS = "admin_product_requests";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.scrollView);

        // 1. Initialize Firebase
        db = FirebaseFirestore.getInstance();
        paymentAdminRepository = new PaymentAdminRepository();

        // 2. Identify User
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            userId = user.getUid();
        } else {
            Toast.makeText(this, "User not identified. Please login.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // 3. Setup UI
        setupToolbar();
        setupEditButton();
        setupStoreSettingsSwitches();
        setupNotificationSwitches();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Always reload data when returning to this screen
        loadProfileData();
    }

    // --- TOOLBAR & NAVIGATION ---

    private void setupToolbar() {
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    private void setupEditButton() {
        binding.btnEditProfile.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, EditProfileActivity.class);
            startActivity(intent);
        });
    }

    // --- DATA LOADING ---

    private void loadProfileData() {
        db.collection("users").document(userId).get()
                .addOnSuccessListener(document -> {
                    if (document.exists()) {
                        populateUI(document);
                    } else {
                        binding.tvBusinessNameHeader.setText("Business Name Not Set");
                        binding.tvOwnerNameHeader.setText("Tap Edit to setup profile");
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error loading profile", e);
                    Toast.makeText(this, "Failed to load profile.", Toast.LENGTH_SHORT).show();
                });
    }

    private void populateUI(DocumentSnapshot doc) {
        // 1. Text Fields
        String businessName = doc.getString("businessName");
        String ownerName = doc.getString("ownerName");
        String phone = doc.getString("phone");
        String gst = doc.getString("gstin");
        String address = doc.getString("address");
        String handle = doc.getString("storeHandle");

        if (handle != null && !handle.isEmpty()) {
            currentStoreHandle = handle;
            binding.tvStoreHandleHeader.setText("@" + handle);
            binding.tvStoreHandleHeader.setVisibility(View.VISIBLE);
        } else {
            currentStoreHandle = "";
            binding.tvStoreHandleHeader.setVisibility(View.GONE);
        }

        // Persist customDomain if present and set default preference
        String customDomain = doc.getString("customDomain");
        if (customDomain != null && !customDomain.isEmpty()) {
            if (prefs == null) prefs = getSharedPreferences("AdminPrefs", MODE_PRIVATE);
            prefs.edit().putString("customDomain", customDomain).apply();
            if (!prefs.contains("prefer_custom_domain")) {
                prefs.edit().putBoolean("prefer_custom_domain", true).apply();
            }
        }

        binding.tvBusinessNameHeader
                .setText(businessName != null && !businessName.isEmpty() ? businessName : "Business Name");
        binding.tvOwnerNameHeader.setText(ownerName != null && !ownerName.isEmpty() ? ownerName : "Owner Name");

        binding.tvPhoneView.setText(phone != null && !phone.isEmpty() ? phone : "Phone Not Set");
        binding.tvGstView.setText(gst != null && !gst.isEmpty() ? gst : "GSTIN Not Set");
        binding.tvAddressView.setText(address != null && !address.isEmpty() ? address : "Address Not Set");

        // 2. Profile Image (With Full Screen Click Listener)
        String profileUrl = doc.getString("profileImageUrl");
        if (profileUrl != null && !profileUrl.isEmpty()) {
            Glide.with(this)
                    .load(profileUrl)
                    .placeholder(R.drawable.bg_circle_gray)
                    .circleCrop()
                    .into(binding.imgProfileView);

            // NEW: Add click listener to open full screen
            binding.imgProfileView.setOnClickListener(v -> showFullScreenImage(profileUrl));
        }

        // 3. Signature Image
        String signatureUrl = doc.getString("signatureImageUrl");
        if (signatureUrl != null && !signatureUrl.isEmpty()) {
            binding.imgSignatureView.setAlpha(1.0f);
            Glide.with(this)
                    .load(signatureUrl)
                    .fitCenter()
                    .into(binding.imgSignatureView);
        } else {
            binding.imgSignatureView.setAlpha(0.3f);
            binding.imgSignatureView.setImageResource(R.drawable.ic_image_placeholder);
        }

        // 4. Store Mode (defaults to public if unset, matching backend store projection)
        String storeMode = doc.getString("storeMode");
        boolean isPublic = storeMode == null || storeMode.trim().isEmpty()
                || "public".equalsIgnoreCase(storeMode.trim());
        setSwitchCheckedSilently(binding.switchStoreMode, isPublic, this::onStoreModeToggle);

        // 5. Inventory Tracking (default: true)
        Boolean inventoryTracking = doc.getBoolean("inventoryTracking");
        boolean isInventoryOn = (inventoryTracking == null || inventoryTracking);
        setSwitchCheckedSilently(binding.switchInventoryTracking, isInventoryOn, this::onInventoryTrackingToggle);

        // 6. Request Product toggle
        Boolean requestProductEnabled = doc.getBoolean("requestProductEnabled");
        boolean isRequestOn = (requestProductEnabled != null && requestProductEnabled);
        setSwitchCheckedSilently(binding.switchRequestProduct, isRequestOn, this::onRequestProductToggle);

        // 7. Contact Info
        String contactEmail = doc.getString("contactEmail");
        String contactPhone = doc.getString("contactPhone");
        String contactWhatsapp = doc.getString("contactWhatsapp");
        String contactAddress = doc.getString("contactAddress");

        binding.tvContactEmail.setText(contactEmail != null && !contactEmail.isEmpty() ? contactEmail : "Contact Email Not Set");
        binding.tvContactPhone.setText(contactPhone != null && !contactPhone.isEmpty() ? contactPhone : "Contact Phone Not Set");
        binding.tvContactWhatsapp.setText(contactWhatsapp != null && !contactWhatsapp.isEmpty() ? contactWhatsapp : "WhatsApp Not Set");
        binding.tvContactAddress.setText(contactAddress != null && !contactAddress.isEmpty() ? contactAddress : "Contact Address Not Set");

        // 8. Rewards toggle
        Boolean rewardsEnabled = doc.getBoolean("rewardsEnabled");
        boolean isRewardsOn = (rewardsEnabled != null && rewardsEnabled);
        binding.switchRewardsEnabled.setOnCheckedChangeListener(null);
        binding.switchRewardsEnabled.setChecked(isRewardsOn);
        binding.switchRewardsEnabled.setOnCheckedChangeListener(this::onRewardsToggle);

        // Update rewards summary
        Double ppr = doc.getDouble("rewardsPointsPerRupee");
        String pprStr = ppr != null ? String.valueOf(ppr.intValue()) : "1";
        binding.tvRewardsSummary.setText(isRewardsOn
                ? "Enabled · " + pprStr + " pt/₹ · Tap to configure"
                : "Disabled · Tap to configure");

        // Tap on rewards section to open config
        binding.rewardsSection.setOnClickListener(v -> {
            Intent intent = new Intent(ProfileActivity.this, RewardsConfigActivity.class);
            startActivity(intent);
        });
    }

    // --- NEW: FULL SCREEN IMAGE DIALOG ---

    private void showFullScreenImage(String imageUrl) {
        if (imageUrl == null || imageUrl.isEmpty())
            return;

        Dialog dialog = new Dialog(this, R.style.Theme_EasySell_MediaViewer);
        dialog.setContentView(R.layout.dialog_fullscreen_image);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            WindowCompat.setDecorFitsSystemWindows(window, false);
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        ImageView fullScreenView = dialog.findViewById(R.id.fullscreen_image);
        View closeBtn = dialog.findViewById(R.id.btn_close_fullscreen);
        EdgeToEdgeHelper.applyTopInsetMargin(closeBtn);

        // Load image without cropping
        Glide.with(this).load(imageUrl).into(fullScreenView);

        closeBtn.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    // --- NOTIFICATIONS & SETTINGS (PRESERVED & EXTENDED) ---

    private void setupStoreSettingsSwitches() {
        setSwitchCheckedSilently(binding.switchStoreMode, true, this::onStoreModeToggle);
        setSwitchCheckedSilently(binding.switchInventoryTracking, true, this::onInventoryTrackingToggle);
        setSwitchCheckedSilently(binding.switchRequestProduct, false, this::onRequestProductToggle);
        setSwitchCheckedSilently(binding.switchRewardsEnabled, false, this::onRewardsToggle);
    }

    private void setSwitchCheckedSilently(
            CompoundButton switchButton,
            boolean checked,
            CompoundButton.OnCheckedChangeListener listener) {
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
            Runnable onSuccessUi) {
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
                                        switchButton.setEnabled(true);
                                        setSwitchCheckedSilently(switchButton, !newCheckedState, listener);
                                        String detail = "STORE_SCOPE_REQUIRED".equals(code)
                                                ? "Set your Store Handle in Edit Profile first."
                                                : message;
                                        Toast.makeText(
                                                ProfileActivity.this,
                                                failurePrefix + ": " + detail,
                                                Toast.LENGTH_LONG
                                        ).show();
                                    });
                                }
                            });
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to save " + fieldKey + " to Firestore", e);
                    switchButton.setEnabled(true);
                    setSwitchCheckedSilently(switchButton, !newCheckedState, listener);
                    Toast.makeText(this, failurePrefix + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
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
                "Store set to " + newMode,
                "Failed to update store mode",
                null
        );
    }

    private void onInventoryTrackingToggle(CompoundButton buttonView, boolean isChecked) {
        persistStoreSetting(
                "inventoryTracking",
                isChecked,
                buttonView,
                this::onInventoryTrackingToggle,
                isChecked,
                "Inventory tracking " + (isChecked ? "enabled" : "disabled"),
                "Failed to update inventory setting",
                null
        );
    }

    private void setupNotificationSwitches() {
        prefs = getSharedPreferences("AdminPrefs", MODE_PRIVATE);

        boolean isOrdersEnabled = prefs.getBoolean(TOPIC_ORDERS, true);
        boolean isUsersEnabled = prefs.getBoolean(TOPIC_USERS, true);

        binding.switchNotifyOrders.setChecked(isOrdersEnabled);
        binding.switchNotifyUsers.setChecked(isUsersEnabled);

        binding.switchNotifyOrders.setOnCheckedChangeListener(this::onOrdersToggle);
        binding.switchNotifyUsers.setOnCheckedChangeListener(this::onUsersToggle);

        // Request Alerts switch
        boolean isRequestAlertsEnabled = prefs.getBoolean(TOPIC_PRODUCT_REQUESTS, true);
        binding.switchNotifyRequests.setChecked(isRequestAlertsEnabled);
        binding.switchNotifyRequests.setOnCheckedChangeListener(this::onRequestAlertsToggle);
    }

    private void onOrdersToggle(CompoundButton buttonView, boolean isChecked) {
        toggleSubscription(TOPIC_ORDERS, isChecked, binding.switchNotifyOrders);
    }

    private void onUsersToggle(CompoundButton buttonView, boolean isChecked) {
        toggleSubscription(TOPIC_USERS, isChecked, binding.switchNotifyUsers);
    }

    private void onRequestAlertsToggle(CompoundButton buttonView, boolean isChecked) {
        toggleSubscription(TOPIC_PRODUCT_REQUESTS, isChecked, binding.switchNotifyRequests);
    }

    // --- Request Product Toggle ---
    private void onRequestProductToggle(CompoundButton buttonView, boolean isChecked) {
        persistStoreSetting(
                "requestProductEnabled",
                isChecked,
                buttonView,
                this::onRequestProductToggle,
                isChecked,
                isChecked ? "Product requests enabled" : "Product requests disabled",
                "Failed to update product request setting",
                null
        );
    }

    // --- Rewards Toggle ---
    private void onRewardsToggle(CompoundButton buttonView, boolean isChecked) {
        persistStoreSetting(
                "rewardsEnabled",
                isChecked,
                buttonView,
                this::onRewardsToggle,
                isChecked,
                isChecked ? "Rewards enabled" : "Rewards disabled",
                "Failed to update rewards setting",
                () -> binding.tvRewardsSummary.setText(isChecked
                        ? "Enabled · Tap to configure"
                        : "Disabled · Tap to configure")
        );
    }

    private void toggleSubscription(String baseTopic, boolean enable, CompoundButton switchButton) {
        if (currentStoreHandle.isEmpty()) {
            Toast.makeText(this, "Store Handle not configured.", Toast.LENGTH_SHORT).show();
            switchButton.setChecked(!enable); // Revert switch
            return;
        }

        String fullTopic = baseTopic + "_" + currentStoreHandle;

        if (enable) {
            FirebaseMessaging.getInstance().subscribeToTopic(fullTopic)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            prefs.edit().putBoolean(baseTopic, true).apply();
                        } else {
                            switchButton.setChecked(false);
                            Toast.makeText(this, "Failed to subscribe", Toast.LENGTH_SHORT).show();
                        }
                    });
        } else {
            FirebaseMessaging.getInstance().unsubscribeFromTopic(fullTopic)
                    .addOnCompleteListener(task -> {
                        prefs.edit().putBoolean(baseTopic, false).apply();
                    });
        }
    }
}
