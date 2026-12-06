package com.easysell;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.easysell.databinding.ActivitySignUpBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class SignUpActivity extends AppCompatActivity {

    private static final String TAG = "SignUpActivity";
    private ActivitySignUpBinding binding;
    private FirebaseAuth firebaseAuth;
    private FirebaseFirestore firestore;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableBrandHeader(this);
        binding = ActivitySignUpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.topHeaderContainer);
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(binding.bottomSheetScroll);

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        MotionHelper.applyPressFeedback(binding.btnSignUp);
        binding.btnSignUp.setOnClickListener(v -> createAccount());
        binding.tvLogin.setOnClickListener(v -> finish());

        binding.etConfirmPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                createAccount();
                return true;
            }
            return false;
        });

        TextWatcher clearErrorsWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tilName.setError(null);
                binding.tilEmail.setError(null);
                binding.tilPassword.setError(null);
                binding.tilConfirmPassword.setError(null);
                hideInlineError();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
        binding.etName.addTextChangedListener(clearErrorsWatcher);
        binding.etEmail.addTextChangedListener(clearErrorsWatcher);
        binding.etPassword.addTextChangedListener(clearErrorsWatcher);
        binding.etConfirmPassword.addTextChangedListener(clearErrorsWatcher);
        MotionHelper.revealView(binding.topHeaderContainer, 0);
        MotionHelper.revealView(binding.bottomSheet, 50);
    }

    private void createAccount() {
        hideInlineError();
        String name = binding.etName.getText() != null ? binding.etName.getText().toString().trim() : "";
        String email = binding.etEmail.getText() != null ? binding.etEmail.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null ? binding.etPassword.getText().toString().trim() : "";
        String confirmPassword = binding.etConfirmPassword.getText() != null
                ? binding.etConfirmPassword.getText().toString().trim()
                : "";

        if (TextUtils.isEmpty(name)) {
            binding.tilName.setError(getString(R.string.auth_error_name_required));
            shakeView(binding.tilName);
            binding.etName.requestFocus();
            return;
        }
        binding.tilName.setError(null);

        if (TextUtils.isEmpty(email)) {
            binding.tilEmail.setError(getString(R.string.auth_error_email_required));
            shakeView(binding.tilEmail);
            binding.etEmail.requestFocus();
            return;
        }
        binding.tilEmail.setError(null);

        if (TextUtils.isEmpty(password)) {
            binding.tilPassword.setError(getString(R.string.auth_error_password_required));
            shakeView(binding.tilPassword);
            binding.etPassword.requestFocus();
            return;
        }
        if (password.length() < 6) {
            binding.tilPassword.setError(getString(R.string.auth_error_password_min_length));
            shakeView(binding.tilPassword);
            binding.etPassword.requestFocus();
            return;
        }
        binding.tilPassword.setError(null);

        if (!password.equals(confirmPassword)) {
            binding.tilConfirmPassword.setError(getString(R.string.auth_error_passwords_mismatch));
            shakeView(binding.tilConfirmPassword);
            binding.etConfirmPassword.requestFocus();
            return;
        }
        binding.tilConfirmPassword.setError(null);

        setLoading(true);

        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        // Update display name
                        UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                                .setDisplayName(name)
                                .build();
                        user.updateProfile(profileUpdates).addOnCompleteListener(task -> {
                            Map<String, Object> initialProfile = new HashMap<>();
                            initialProfile.put("userType", "seller");
                            initialProfile.put("storeHandle", "");
                            initialProfile.put("ownerName", name);

                            firestore.collection("users")
                                    .document(user.getUid())
                                    .set(initialProfile, SetOptions.merge())
                                    .addOnSuccessListener(unused -> {
                                        setLoading(false);
                                        Toast.makeText(
                                                SignUpActivity.this,
                                                R.string.auth_account_created,
                                                Toast.LENGTH_SHORT
                                        ).show();
                                        navigateToHome();
                                    })
                                    .addOnFailureListener(e -> {
                                        setLoading(false);
                                        Log.e(TAG, "Profile initialization failed", e);
                                        Toast.makeText(
                                                SignUpActivity.this,
                                                R.string.auth_profile_setup_warning,
                                                Toast.LENGTH_LONG
                                        ).show();
                                        navigateToHome();
                                    });
                        });
                    }
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Log.e(TAG, "Create account failed", e);
                    showInlineError(getString(R.string.auth_registration_failed, e.getLocalizedMessage()));
                });
    }

    private void setLoading(boolean isLoading) {
        if (isLoading) {
            MotionHelper.crossfade(binding.progressOverlay, null);
        } else {
            MotionHelper.crossfade(null, binding.progressOverlay);
        }
        binding.btnSignUp.setEnabled(!isLoading);
    }

    private void showInlineError(String message) {
        binding.tvAuthError.setText(message);
        if (binding.authErrorBanner.getVisibility() != View.VISIBLE) {
            MotionHelper.revealView(binding.authErrorBanner, 0);
        } else {
            shakeView(binding.authErrorBanner);
        }
    }

    private void hideInlineError() {
        if (binding.authErrorBanner.getVisibility() == View.VISIBLE) {
            MotionHelper.crossfade(null, binding.authErrorBanner);
        }
    }

    private void shakeView(View view) {
        MotionHelper.shakeError(view);
    }

    private void navigateToHome() {
        Intent intent = new Intent(SignUpActivity.this, HomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        MotionHelper.startActivityTransition(this, intent);
        finish();
    }
}
