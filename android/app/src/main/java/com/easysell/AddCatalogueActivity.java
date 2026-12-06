package com.easysell;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.cloudinary.android.MediaManager;
import com.cloudinary.android.callback.ErrorInfo;
import com.cloudinary.android.callback.UploadCallback;
import com.easysell.databinding.ActivityAddCatalogueBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Map;

public class AddCatalogueActivity extends AppCompatActivity {

    private ActivityAddCatalogueBinding binding;
    private FirebaseFirestore db;
    private Uri selectedImageUri = null;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ActivityResultLauncher<String> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    Glide.with(this)
                            .load(uri)
                            .centerCrop()
                            .into(binding.catalogueImagePreview);
                    MotionHelper.crossfade(binding.coverChangeBadge, binding.coverPlaceholderGroup);
                    binding.btnSelectImage.setContentDescription(getString(R.string.catalog_change_cover));
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableLight(this);
        binding = ActivityAddCatalogueBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.appBarLayout);
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(binding.scrollContent);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(R.string.catalog_create_title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        db = FirebaseFirestore.getInstance();

        MotionHelper.applyPressFeedback(binding.coverDropzoneCard, binding.saveCatalogueButton);

        binding.catalogueNameEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (binding.catalogueNameLayout.getError() != null) {
                    binding.catalogueNameLayout.setError(null);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.btnSelectImage.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        binding.saveCatalogueButton.setOnClickListener(v -> validateAndSave());
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    private void validateAndSave() {
        String name = binding.catalogueNameEditText.getText() != null
                ? binding.catalogueNameEditText.getText().toString().trim()
                : "";

        if (name.isEmpty()) {
            binding.catalogueNameLayout.setError(getString(R.string.catalog_error_name_required));
            binding.catalogueNameEditText.requestFocus();
            return;
        }
        binding.catalogueNameLayout.setError(null);

        if (selectedImageUri == null) {
            Toast.makeText(this, R.string.catalog_error_image_required, Toast.LENGTH_SHORT).show();
            return;
        }

        setLoading(true);
        uploadImageToCloudinary(selectedImageUri, name);
    }

    private void uploadImageToCloudinary(Uri imageUri, String catalogueName) {
        MediaManager.get().upload(imageUri)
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
                        String imageUrl = (String) resultData.get("secure_url");
                        saveCatalogueToFirestore(catalogueName, imageUrl);
                    }

                    @Override
                    public void onError(String requestId, ErrorInfo error) {
                        showError(getString(R.string.catalog_error_upload_failed, error.getDescription()));
                    }

                    @Override
                    public void onReschedule(String requestId, ErrorInfo error) {
                    }
                })
                .dispatch();
    }

    private void saveCatalogueToFirestore(String name, String imageUrl) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showError(getString(R.string.catalog_error_not_signed_in));
            return;
        }

        String userId = user.getUid();
        Catalogue newCatalogue = new Catalogue(name, userId, imageUrl);

        db.collection("catalogues")
                .add(newCatalogue)
                .addOnSuccessListener(documentReference -> handler.post(() -> {
                    setLoading(false);
                    Toast.makeText(this, R.string.catalog_created_success, Toast.LENGTH_SHORT).show();
                    finish();
                }))
                .addOnFailureListener(e ->
                        showError(getString(R.string.catalog_error_database, e.getMessage())));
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
                binding.saveCatalogueButton.setText(R.string.catalog_creating_button);
            } else {
                MotionHelper.crossfade(null, binding.progressBar);
                binding.saveCatalogueButton.setText(R.string.catalog_create_button);
            }
            binding.saveCatalogueButton.setEnabled(!isLoading);
            binding.btnSelectImage.setEnabled(!isLoading);
            binding.catalogueNameEditText.setEnabled(!isLoading);
        });
    }
}
