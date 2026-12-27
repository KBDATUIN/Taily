package com.example.pawtrack.ui.auth;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityLoginBinding;
import com.example.pawtrack.ui.main.MainActivity;
import com.example.pawtrack.utils.AuthValidators;
import com.example.pawtrack.viewmodel.LoginViewModel;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

/** Email/password, Google and offline demo sign-in. */
public class LoginActivity extends AppCompatActivity {

    private static final String AUTH_PREFS = "pawtrack_auth";
    private static final String KEY_REMEMBER_EMAIL = "remember_email";

    private ActivityLoginBinding binding;
    private LoginViewModel viewModel;
    private GoogleAuthController googleAuth;
    private SharedPreferences authPrefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(LoginViewModel.class);
        googleAuth = new GoogleAuthController(this);
        authPrefs = getSharedPreferences(AUTH_PREFS, MODE_PRIVATE);

        restoreRememberedEmail();
        bindActions();
        bindObservers();
        animateEntrance();
    }

    private void bindActions() {
        binding.tvForgot.setOnClickListener(v ->
                startActivity(new Intent(this, ForgotPasswordActivity.class)));
        binding.btnCreateAccount.setOnClickListener(v ->
                startActivity(new Intent(this, SignUpActivity.class)));
        binding.btnLogin.setOnClickListener(v -> submit());
        binding.btnGoogle.setOnClickListener(v -> startGoogleSignIn());
        binding.btnDemo.setOnClickListener(v -> viewModel.enterDemoMode());
        clearErrorsOnInput();
    }

    private void bindObservers() {
        viewModel.getLoading().observe(this, this::setLoading);
        viewModel.getError().observe(this, message -> {
            if (!TextUtils.isEmpty(message)) {
                showMessage(message);
                viewModel.clearError();
            }
        });
        viewModel.getSuccess().observe(this, success -> {
            if (Boolean.TRUE.equals(success)) {
                saveRememberedEmail();
                openMain();
            }
        });
        viewModel.getPendingVerificationEmail().observe(this, email -> {
            if (TextUtils.isEmpty(email)) {
                return;
            }
            saveRememberedEmail();
            startActivity(EmailVerificationActivity.newIntent(this, email, null));
            viewModel.clearPendingVerificationEmail();
        });
    }

    private void restoreRememberedEmail() {
        String email = authPrefs.getString(KEY_REMEMBER_EMAIL, "");
        if (!TextUtils.isEmpty(email)) {
            binding.etEmail.setText(email);
            binding.etEmail.setSelection(email.length());
            binding.cbRemember.setChecked(true);
        }
    }

    private void saveRememberedEmail() {
        String email = text(binding.etEmail).trim();
        if (binding.cbRemember.isChecked() && AuthValidators.isValidEmail(email)) {
            authPrefs.edit().putString(KEY_REMEMBER_EMAIL, email).apply();
        } else {
            authPrefs.edit().remove(KEY_REMEMBER_EMAIL).apply();
        }
    }

    private void clearErrorsOnInput() {
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                binding.tilEmail.setError(null);
                binding.tilPassword.setError(null);
            }
        };
        binding.etEmail.addTextChangedListener(watcher);
        binding.etPassword.addTextChangedListener(watcher);
    }

    private void submit() {
        String email = text(binding.etEmail).trim();
        String password = text(binding.etPassword);
        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);

        if (!AuthValidators.isValidEmail(email)) {
            binding.tilEmail.setError(getString(R.string.error_invalid_email));
            binding.etEmail.requestFocus();
            return;
        }
        if (TextUtils.isEmpty(password)) {
            binding.tilPassword.setError(getString(R.string.error_short_password));
            binding.etPassword.requestFocus();
            return;
        }
        viewModel.login(email, password);
    }

    private void startGoogleSignIn() {
        binding.btnGoogle.setEnabled(false);
        binding.progress.setVisibility(View.VISIBLE);
        googleAuth.signIn(new GoogleAuthController.Callback() {
            @Override
            public void onIdToken(String idToken, String displayName, String photoUrl) {
                restoreGoogleButton();
                viewModel.signInWithGoogle(idToken, displayName, photoUrl);
            }

            @Override
            public void onError(String message) {
                restoreGoogleButton();
                showMessage(message);
            }

            @Override
            public void onCancelled() {
                restoreGoogleButton();
            }
        });
    }

    private void restoreGoogleButton() {
        binding.btnGoogle.setEnabled(true);
        binding.progress.setVisibility(View.GONE);
    }

    private void setLoading(Boolean loading) {
        boolean busy = Boolean.TRUE.equals(loading);
        binding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.btnLogin.setEnabled(!busy);
        binding.btnGoogle.setEnabled(!busy);
        binding.btnDemo.setEnabled(!busy);
        binding.cbRemember.setEnabled(!busy);
        binding.tvForgot.setEnabled(!busy);
        binding.btnCreateAccount.setEnabled(!busy);
    }

    private void animateEntrance() {
        binding.loginContent.setAlpha(0f);
        binding.loginContent.setTranslationY(20f);
        binding.loginContent.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void openMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }

    private static String text(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }
}
