package com.easysell;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.cloudinary.android.MediaManager;
import com.cloudinary.android.callback.ErrorInfo;
import com.cloudinary.android.callback.UploadCallback;
import com.easysell.databinding.ActivityEditProfileBinding;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.StoreClaimSyncResult;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.easysell.utils.ProfileHelper;
import com.easysell.utils.ProfileSnapshotCache;
import com.easysell.utils.ThemeHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class EditProfileActivity extends AppCompatActivity {

    private static final String TAG = "EditProfileActivity";
    private ActivityEditProfileBinding binding;
    private FirebaseFirestore db;
    private PaymentAdminRepository paymentAdminRepository;
    private String userId;

    // Helper to ensure UI updates happen on Main Thread
    private final Handler handler = new Handler(Looper.getMainLooper());

    // State Variables for Images
    private Uri selectedLogoUri = null;
    private Uri selectedSignatureUri = null;

    // To preserve existing URLs if user doesn't upload new ones
    private String currentLogoUrl = "";
    private String currentSignatureUrl = "";
    private boolean isHydrating = false;
    private boolean hasUnsavedChanges = false;
    private boolean isSaving = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdgeHelper.enableLight(this);
        super.onCreate(savedInstanceState);
        binding = ActivityEditProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBar);
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(binding.btnSaveContainer);

        db = FirebaseFirestore.getInstance();
        paymentAdminRepository = new PaymentAdminRepository();

        // 1. Get User ID
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            userId = user.getUid();
        } else {
            Toast.makeText(this, R.string.edit_profile_user_not_identified, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // 2. Setup UI
        setupToolbar();
        setupImagePickers();
        setupValidationAndDirtyTracking();
        setupBackGuard();
        MotionHelper.applyPressFeedback(binding.btnSaveChanges, binding.btnUploadLogo, binding.btnUploadSignature);

        // 3. Load Existing Data
        loadCurrentData();

        // 4. Save Button
        binding.btnSaveChanges.setOnClickListener(v -> startSaveProcess());
    }

    private void setupToolbar() {
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
    }

    private void setupBackGuard() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isSaving) {
                    return;
                }
                if (!hasUnsavedChanges) {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    return;
                }
                new MaterialAlertDialogBuilder(EditProfileActivity.this)
                        .setTitle(R.string.edit_profile_discard_title)
                        .setMessage(R.string.edit_profile_discard_message)
                        .setNegativeButton(R.string.edit_profile_discard_cancel, (d, w) -> d.dismiss())
                        .setPositiveButton(R.string.edit_profile_discard_confirm, (d, w) -> {
                            hasUnsavedChanges = false;
                            setEnabled(false);
                            getOnBackPressedDispatcher().onBackPressed();
                        })
                        .show();
            }
        });
    }

    private void setupValidationAndDirtyTracking() {
        TextWatcher dirtyWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!isHydrating) {
                    hasUnsavedChanges = true;
                }
            }
        };

        binding.etBusinessName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tilBusinessName.setError(null);
                if (!isHydrating) hasUnsavedChanges = true;
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.etStoreHandle.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tilStoreHandle.setError(null);
                if (!isHydrating) hasUnsavedChanges = true;
            }
            @Override public void afterTextChanged(Editable s) {
                if (isHydrating || s == null) return;
                String raw = s.toString().trim();
                if (!raw.isEmpty() && !ProfileHelper.isValidStoreHandle(raw)) {
                    binding.tilStoreHandle.setError(getString(R.string.edit_profile_error_handle_invalid));
                }
            }
        });

        binding.etOwnerName.addTextChangedListener(dirtyWatcher);
        binding.etPhone.addTextChangedListener(dirtyWatcher);
        binding.etGst.addTextChangedListener(dirtyWatcher);
        binding.etAddress.addTextChangedListener(dirtyWatcher);
        binding.etContactEmail.addTextChangedListener(dirtyWatcher);
        binding.etContactPhone.addTextChangedListener(dirtyWatcher);
        binding.etContactWhatsapp.addTextChangedListener(dirtyWatcher);
        binding.etContactAddress.addTextChangedListener(dirtyWatcher);
    }

    // --- IMAGE PICKERS ---

    private final ActivityResultLauncher<Intent> logoPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    selectedLogoUri = result.getData().getData();
                    if (selectedLogoUri != null) {
                        hasUnsavedChanges = true;
                        loadLogoPreview(selectedLogoUri);
                    }
                }
            });

    private final ActivityResultLauncher<Intent> signaturePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    selectedSignatureUri = result.getData().getData();
                    if (selectedSignatureUri != null) {
                        hasUnsavedChanges = true;
                        binding.imgSignaturePreview.setAlpha(1.0f);
                        Glide.with(this).load(selectedSignatureUri).fitCenter().into(binding.imgSignaturePreview);
                    }
                }
            });

    private void setupImagePickers() {
        binding.btnUploadLogo.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
            logoPickerLauncher.launch(intent);
        });

        binding.btnUploadSignature.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
            signaturePickerLauncher.launch(intent);
        });
    }

    private void loadLogoPreview(Object model) {
        binding.imgLogoPreview.setPadding(0, 0, 0, 0);
        binding.imgLogoPreview.setImageTintList(null);
        Glide.with(this).load(model).circleCrop().into(binding.imgLogoPreview);
    }

    private void resetLogoPlaceholder() {
        int pad = getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        binding.imgLogoPreview.setPadding(pad, pad, pad, pad);
        binding.imgLogoPreview.setImageResource(R.drawable.ic_person);
        binding.imgLogoPreview.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(this, R.color.md_theme_onSurfaceVariant)));
    }

    // --- LOAD DATA ---

    private void loadCurrentData() {
        setLoading(true, getString(R.string.edit_profile_loading));
        db.collection("users").document(userId).get()
                .addOnSuccessListener(document -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false, "");
                    if (document.exists()) {
                        isHydrating = true;
                        try {
                            // Populate Text Fields
                            binding.etBusinessName.setText(document.getString("businessName"));
                            binding.etStoreHandle.setText(document.getString("storeHandle"));
                            binding.etOwnerName.setText(document.getString("ownerName"));
                            binding.etPhone.setText(document.getString("phone"));
                            binding.etGst.setText(document.getString("gstin"));
                            binding.etAddress.setText(document.getString("address"));

                            // Populate Images & Store Current URLs
                            currentLogoUrl = document.getString("profileImageUrl");
                            if (currentLogoUrl != null && !currentLogoUrl.isEmpty()) {
                                loadLogoPreview(currentLogoUrl);
                            } else {
                                resetLogoPlaceholder();
                            }

                            currentSignatureUrl = document.getString("signatureImageUrl");
                            if (currentSignatureUrl != null && !currentSignatureUrl.isEmpty()) {
                                binding.imgSignaturePreview.setAlpha(1.0f);
                                Glide.with(this).load(currentSignatureUrl).fitCenter().into(binding.imgSignaturePreview);
                            } else {
                                binding.imgSignaturePreview.setAlpha(0.4f);
                                binding.imgSignaturePreview.setImageResource(R.drawable.ic_image_placeholder);
                            }

                            // Contact Info
                            binding.etContactEmail.setText(document.getString("contactEmail"));
                            binding.etContactPhone.setText(document.getString("contactPhone"));
                            binding.etContactWhatsapp.setText(document.getString("contactWhatsapp"));
                            binding.etContactAddress.setText(document.getString("contactAddress"));
                        } finally {
                            isHydrating = false;
                            hasUnsavedChanges = false;
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false, "");
                    Toast.makeText(this, R.string.edit_profile_load_failed, Toast.LENGTH_SHORT).show();
                });
    }

    // --- SAVE WORKFLOW (Waterfall Strategy) ---

    private void startSaveProcess() {
        String businessName = binding.etBusinessName.getText() != null
                ? binding.etBusinessName.getText().toString().trim() : "";
        String storeHandle = binding.etStoreHandle.getText() != null
                ? binding.etStoreHandle.getText().toString().trim() : "";

        if (businessName.isEmpty()) {
            binding.tilBusinessName.setError(getString(R.string.edit_profile_error_business_required));
            MotionHelper.shakeError(binding.tilBusinessName);
            binding.etBusinessName.requestFocus();
            Toast.makeText(this, R.string.edit_profile_error_business_required, Toast.LENGTH_SHORT).show();
            return;
        }

        String normalizedHandle = ProfileHelper.normalizeStoreHandle(storeHandle);
        if (normalizedHandle.isEmpty()) {
            binding.tilStoreHandle.setError(getString(R.string.edit_profile_error_handle_required));
            MotionHelper.shakeError(binding.tilStoreHandle);
            binding.etStoreHandle.requestFocus();
            Toast.makeText(this, R.string.edit_profile_error_handle_required, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ProfileHelper.isValidStoreHandle(normalizedHandle)) {
            binding.tilStoreHandle.setError(getString(R.string.edit_profile_error_handle_invalid));
            MotionHelper.shakeError(binding.tilStoreHandle);
            binding.etStoreHandle.requestFocus();
            return;
        }
        binding.etStoreHandle.setText(normalizedHandle);

        isSaving = true;
        setLoading(true, getString(R.string.edit_profile_saving));

        // Step 1: Handle Logo Upload
        processLogoUpload();
    }

    private void processLogoUpload() {
        if (selectedLogoUri != null) {
            setLoading(true, getString(R.string.edit_profile_uploading_logo));
            uploadToCloudinary(selectedLogoUri, new OnUploadResult() {
                @Override
                public void onSuccess(String url) {
                    // Logo done, move to Signature
                    processSignatureUpload(url);
                }

                @Override
                public void onFailure(String error) {
                    showError(getString(R.string.edit_profile_logo_upload_failed, error));
                }
            });
        } else {
            // No new logo, keep existing URL and move next
            processSignatureUpload(currentLogoUrl);
        }
    }

    private void processSignatureUpload(String finalLogoUrl) {
        if (selectedSignatureUri != null) {
            setLoading(true, getString(R.string.edit_profile_uploading_signature));
            uploadToCloudinary(selectedSignatureUri, new OnUploadResult() {
                @Override
                public void onSuccess(String url) {
                    // Signature done, save everything to Firestore
                    saveToFirestore(finalLogoUrl, url);
                }

                @Override
                public void onFailure(String error) {
                    showError(getString(R.string.edit_profile_signature_upload_failed, error));
                }
            });
        } else {
            // No new signature, keep existing URL
            saveToFirestore(finalLogoUrl, currentSignatureUrl);
        }
    }

    // --- CLOUDINARY UPLOAD LOGIC ---

    interface OnUploadResult {
        void onSuccess(String url);

        void onFailure(String error);
    }

    private void uploadToCloudinary(Uri uri, OnUploadResult listener) {
        MediaManager.get().upload(uri)
                .unsigned(BuildConfig.CLOUDINARY_UPLOAD_PRESET)
                .option("resource_type", "image")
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
                        listener.onSuccess(url);
                    }

                    @Override
                    public void onError(String requestId, ErrorInfo error) {
                        listener.onFailure(error.getDescription());
                    }

                    @Override
                    public void onReschedule(String requestId, ErrorInfo error) {
                    }
                })
                .dispatch();
    }

    // --- FIRESTORE SAVE ---

    private String safeText(android.widget.EditText editText) {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }

    private void saveToFirestore(String logoUrl, String signatureUrl) {
        setLoading(true, getString(R.string.edit_profile_updating_db));

        String businessName = safeText(binding.etBusinessName);
        String requestedStoreHandle = safeText(binding.etStoreHandle).toLowerCase(Locale.ROOT);

        Map<String, Object> data = new HashMap<>();
        data.put("businessName", businessName);
        data.put("ownerName", safeText(binding.etOwnerName));
        data.put("phone", safeText(binding.etPhone));
        data.put("gstin", safeText(binding.etGst));
        data.put("address", safeText(binding.etAddress));

        // Contact Info
        data.put("contactEmail", safeText(binding.etContactEmail));
        data.put("contactPhone", safeText(binding.etContactPhone));
        data.put("contactWhatsapp", safeText(binding.etContactWhatsapp));
        data.put("contactAddress", safeText(binding.etContactAddress));
        data.put("userType", "seller");

        if (logoUrl != null)
            data.put("profileImageUrl", logoUrl);
        if (signatureUrl != null)
            data.put("signatureImageUrl", signatureUrl);

        Map<String, Object> storeMeta = new HashMap<>();
        storeMeta.put("storeName", businessName);
        storeMeta.put("businessName", businessName);
        storeMeta.put("contactEmail", safeText(binding.etContactEmail));
        storeMeta.put("contactPhone", safeText(binding.etContactPhone));
        storeMeta.put("contactWhatsapp", safeText(binding.etContactWhatsapp));
        storeMeta.put("contactAddress", safeText(binding.etContactAddress));
        if (logoUrl != null) {
            storeMeta.put("logoUrl", logoUrl);
        }

        // Write non-privileged profile fields, then let backend set storeHandle + /stores + custom claims
        db.collection("users").document(userId).set(data, SetOptions.merge())
                .addOnSuccessListener(aVoid -> handler.post(() -> {
                    syncSellerClaimAndFinish(requestedStoreHandle, storeMeta, logoUrl, signatureUrl);
                }))
                .addOnFailureListener(e -> showError(getString(R.string.edit_profile_db_error, e.getMessage())));
    }

    private void syncSellerClaimAndFinish(
            String requestedStoreHandle,
            Map<String, Object> storeMeta,
            String finalLogoUrl,
            String finalSignatureUrl
    ) {
        setLoading(true, getString(R.string.edit_profile_syncing_access));
        paymentAdminRepository.syncCurrentSellerClaim(requestedStoreHandle, storeMeta, new PaymentAdminRepository.ResultCallback<StoreClaimSyncResult>() {
            @Override
            public void onSuccess(StoreClaimSyncResult data) {
                ProfileSnapshotCache.mergeEditedFields(
                        getSharedPreferences(ThemeHelper.PREFS_NAME, MODE_PRIVATE),
                        userId,
                        safeText(binding.etBusinessName),
                        requestedStoreHandle,
                        safeText(binding.etOwnerName),
                        safeText(binding.etPhone),
                        safeText(binding.etGst),
                        safeText(binding.etAddress),
                        safeText(binding.etContactEmail),
                        safeText(binding.etContactPhone),
                        safeText(binding.etContactWhatsapp),
                        safeText(binding.etContactAddress),
                        finalLogoUrl,
                        finalSignatureUrl
                );
                hasUnsavedChanges = false;
                isSaving = false;

                FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
                if (currentUser != null) {
                    currentUser.getIdToken(true)
                            .addOnSuccessListener(token -> handler.post(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                setLoading(false, "");
                                setResult(RESULT_OK);
                                Toast.makeText(EditProfileActivity.this, R.string.edit_profile_updated_success, Toast.LENGTH_SHORT).show();
                                finish();
                            }))
                            .addOnFailureListener(error -> handler.post(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                setLoading(false, "");
                                Toast.makeText(EditProfileActivity.this, R.string.edit_profile_token_refresh_failed, Toast.LENGTH_LONG).show();
                                finish();
                            }));
                    return;
                }

                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setLoading(false, "");
                    setResult(RESULT_OK);
                    Toast.makeText(EditProfileActivity.this, R.string.edit_profile_updated_success, Toast.LENGTH_SHORT).show();
                    finish();
                });
            }

            @Override
            public void onError(String message, String code) {
                isSaving = false;
                handler.post(() -> showError(getString(R.string.edit_profile_claim_sync_failed, message)));
            }
        });
    }

    // --- HELPER METHODS ---

    private void setLoading(boolean isLoading, String message) {
        handler.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (isLoading) {
                binding.tvProgressText.setText(message);
                binding.btnSaveChanges.setEnabled(false);
                MotionHelper.crossfade(binding.progressOverlay, null);
            } else {
                binding.btnSaveChanges.setEnabled(true);
                MotionHelper.crossfade(null, binding.progressOverlay);
            }
        });
    }

    private void showError(String message) {
        isSaving = false;
        handler.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            setLoading(false, "");
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            Log.e(TAG, message);
        });
    }
}
