package com.easysell;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.easysell.databinding.ActivitySignInBinding;
import com.easysell.utils.EdgeToEdgeHelper;
import com.easysell.utils.MotionHelper;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

public class SignInActivity extends AppCompatActivity {

    private static final String TAG = "SignInActivity";
    private ActivitySignInBinding binding;
    private GoogleSignInClient googleSignInClient;
    private FirebaseAuth firebaseAuth;

    private final ActivityResultLauncher<Intent> signInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                    handleSignInResult(task);
                } else {
                    setLoading(false);
                    Toast.makeText(this, R.string.auth_sign_in_cancelled, Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdgeHelper.enableBrandHeader(this);
        binding = ActivitySignInBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        EdgeToEdgeHelper.applyTopInsetPadding(binding.topHeaderContainer);
        EdgeToEdgeHelper.applyImeAndBottomInsetPadding(binding.bottomSheetScroll);

        // Initialize Firebase Auth
        firebaseAuth = FirebaseAuth.getInstance();

        // Configure Google Sign-In to request idToken for Firebase Auth
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .requestProfile()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);

        // Click Listeners & Press Feedback
        MotionHelper.applyPressFeedback(binding.btnEmailSignIn, binding.btnGoogleSignIn);
        binding.btnGoogleSignIn.setOnClickListener(v -> startGoogleSignIn());
        binding.btnEmailSignIn.setOnClickListener(v -> startEmailSignIn());
        binding.tvSignUp.setOnClickListener(v -> navigateToSignUp());
        binding.tvForgotPassword.setOnClickListener(v -> handleForgotPassword());

        binding.etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                startEmailSignIn();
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
                binding.tilEmail.setError(null);
                binding.tilPassword.setError(null);
                hideInlineError();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
        binding.etEmail.addTextChangedListener(clearErrorsWatcher);
        binding.etPassword.addTextChangedListener(clearErrorsWatcher);
        MotionHelper.revealView(binding.topHeaderContainer, 0);
        MotionHelper.revealView(binding.bottomSheet, 50);
    }

    private void startEmailSignIn() {
        hideInlineError();
        String email = binding.etEmail.getText() != null ? binding.etEmail.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null ? binding.etPassword.getText().toString().trim() : "";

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
        binding.tilPassword.setError(null);

        setLoading(true);
        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    setLoading(false);
                    navigateToHome();
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Log.e(TAG, "Email Sign In failed", e);
                    String msg = e.getLocalizedMessage() != null
                            ? getString(R.string.auth_sign_in_failed, e.getLocalizedMessage())
                            : getString(R.string.auth_sign_in_failed_generic);
                    showInlineError(msg);
                });
    }

    private void handleForgotPassword() {
        String email = binding.etEmail.getText() != null ? binding.etEmail.getText().toString().trim() : "";

        int horizontalPadding = getResources().getDimensionPixelSize(R.dimen.spacing_2xl);
        int topPadding = getResources().getDimensionPixelSize(R.dimen.spacing_sm);

        FrameLayout container = new FrameLayout(this);
        container.setPadding(horizontalPadding, topPadding, horizontalPadding, 0);

        TextInputLayout inputLayout = new TextInputLayout(
                this,
                null,
                com.google.android.material.R.attr.textInputOutlinedStyle
        );
        float radiusLg = getResources().getDimension(R.dimen.radius_lg);
        inputLayout.setBoxCornerRadii(radiusLg, radiusLg, radiusLg, radiusLg);
        inputLayout.setHint(getString(R.string.auth_reset_password_hint));

        TextInputEditText resetMail = new TextInputEditText(inputLayout.getContext());
        resetMail.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        resetMail.setText(email);
        inputLayout.addView(resetMail);
        container.addView(inputLayout);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.auth_reset_password_title)
                .setMessage(R.string.auth_reset_password_message)
                .setView(container)
                .setPositiveButton(R.string.auth_reset_password_send, (dialog, which) -> {
                    String mail = resetMail.getText() != null ? resetMail.getText().toString().trim() : "";
                    if (TextUtils.isEmpty(mail)) {
                        Toast.makeText(SignInActivity.this, R.string.auth_reset_email_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    firebaseAuth.sendPasswordResetEmail(mail)
                            .addOnSuccessListener(unused ->
                                    Toast.makeText(SignInActivity.this, R.string.auth_reset_link_sent, Toast.LENGTH_SHORT).show()
                            )
                            .addOnFailureListener(e ->
                                    Toast.makeText(
                                            SignInActivity.this,
                                            getString(R.string.auth_error_prefix, e.getMessage()),
                                            Toast.LENGTH_SHORT
                                    ).show()
                            );
                })
                .setNegativeButton(R.string.action_cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void navigateToSignUp() {
        MotionHelper.startActivityTransition(this, new Intent(SignInActivity.this, SignUpActivity.class));
    }

    private void setLoading(boolean isLoading) {
        if (isLoading) {
            MotionHelper.crossfade(binding.progressOverlay, null);
        } else {
            MotionHelper.crossfade(null, binding.progressOverlay);
        }
        binding.btnEmailSignIn.setEnabled(!isLoading);
        binding.btnGoogleSignIn.setEnabled(!isLoading);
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

    @Override
    protected void onStart() {
        super.onStart();
        // Check if user is already signed in to Firebase
        FirebaseUser currentUser = firebaseAuth.getCurrentUser();
        if (currentUser != null) {
            setLoading(true);
            navigateToHome();
        }
    }

    private void startGoogleSignIn() {
        hideInlineError();
        setLoading(true);
        Intent signInIntent = googleSignInClient.getSignInIntent();
        signInLauncher.launch(signInIntent);
    }

    private void handleSignInResult(Task<GoogleSignInAccount> completedTask) {
        completedTask.addOnSuccessListener(account -> {
            // Got Google account, now authenticate with Firebase
            firebaseAuthWithGoogle(account);
        }).addOnFailureListener(e -> {
            Log.e(TAG, "Google Sign-in failed", e);
            setLoading(false);
            showInlineError(getString(R.string.auth_sign_in_failed_generic));
        });
    }

    /**
     * Exchanges the Google ID token for a Firebase credential and signs in.
     */
    private void firebaseAuthWithGoogle(GoogleSignInAccount account) {
        String idToken = account.getIdToken();
        if (idToken == null) {
            Log.e(TAG, "Google ID Token is null");
            setLoading(false);
            showInlineError(getString(R.string.auth_google_no_token));
            return;
        }

        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    Log.d(TAG, "Firebase Auth success. UID: " + (user != null ? user.getUid() : "null"));
                    navigateToHome();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Firebase Auth failed", e);
                    setLoading(false);
                    showInlineError(getString(R.string.auth_failed_generic));
                });
    }

    private void navigateToHome() {
        Intent intent = new Intent(SignInActivity.this, HomeActivity.class);
        if (getIntent() != null && getIntent().getExtras() != null) {
            intent.putExtras(getIntent().getExtras());
        }
        MotionHelper.startActivityTransition(this, intent);
        finish();
    }
}
