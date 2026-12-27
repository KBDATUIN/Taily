package com.example.pawtrack.ui.auth;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivitySignUpBinding;
import com.example.pawtrack.ui.main.MainActivity;
import com.example.pawtrack.utils.AuthValidators;
import com.example.pawtrack.viewmodel.SignUpViewModel;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

/** Dedicated registration screen with password guidance and agreed terms. */
public class SignUpActivity extends AppCompatActivity {

    public static final String EXTRA_NAME = "extra_name";
    public static final String EXTRA_EMAIL = "extra_email";

    private ActivitySignUpBinding binding;
    private SignUpViewModel viewModel;
    private GoogleAuthController googleAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySignUpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(SignUpViewModel.class);
        googleAuth = new GoogleAuthController(this);

        prefillFromExtras();
        bindActions();
        bindObservers();
        animateEntrance();
    }

    private void prefillFromExtras() {
        String name = getIntent().getStringExtra(EXTRA_NAME);
        String email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (!TextUtils.isEmpty(name)) {
            binding.etName.setText(name);
        }
        if (!TextUtils.isEmpty(email)) {
            binding.etEmail.setText(email);
            binding.etEmail.setSelection(email.length());
        }
        binding.passwordStrength.setPassword(text(binding.etPassword));
        binding.passwordRequirements.update(text(binding.etPassword));
    }

    private void bindActions() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnBackToLogin.setOnClickListener(v -> finish());
        binding.btnGoogle.setOnClickListener(v -> startGoogleRegistration());
        binding.btnCreate.setOnClickListener(v -> submit());
        setupTermsLinks();
        bindWatchers();
    }

    private void setupTermsLinks() {
        String agreement = getString(R.string.terms_agreement);
        SpannableString text = new SpannableString(agreement);
        addPolicyLink(text, agreement, getString(R.string.terms_title),
                R.string.terms_title, R.string.terms_body);
        addPolicyLink(text, agreement, getString(R.string.privacy_title),
                R.string.privacy_title, R.string.privacy_body);
        binding.cbTerms.setText(text);
        binding.cbTerms.setMovementMethod(LinkMovementMethod.getInstance());
        binding.cbTerms.setHighlightColor(Color.TRANSPARENT);
    }

    private void addPolicyLink(SpannableString text, String fullText, String label,
                               int titleRes, int bodyRes) {
        int start = fullText.indexOf(label);
        if (start < 0) {
            return;
        }
        final int linkColor = MaterialColors.getColor(
                binding.cbTerms, androidx.appcompat.R.attr.colorPrimary);
        text.setSpan(new ClickableSpan() {
            @Override
            public void onClick(@NonNull View widget) {
                if (binding.cbTerms.isEnabled()) {
                    showPolicyDialog(titleRes, bodyRes);
                }
            }

            @Override
            public void updateDrawState(@NonNull TextPaint ds) {
                ds.setColor(linkColor);
                ds.setUnderlineText(true);
            }
        }, start, start + label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void showPolicyDialog(int titleRes, int bodyRes) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setMessage(bodyRes)
                .setPositiveButton(R.string.action_got_it, null)
                .show();
    }

    private void bindObservers() {
        viewModel.getLoading().observe(this, this::setLoading);
        viewModel.getError().observe(this, message -> {
            if (!TextUtils.isEmpty(message)) {
                showMessage(message);
                viewModel.clearError();
            }
        });
        viewModel.getAccountCreated().observe(this, created -> {
            if (Boolean.TRUE.equals(created)) {
                startActivity(EmailVerificationActivity.newIntent(
                        this, text(binding.etEmail).trim(), text(binding.etName).trim()));
                finish();
            }
        });
        viewModel.getSuccess().observe(this, success -> {
            if (Boolean.TRUE.equals(success)) {
                openMain();
            }
        });
    }

    private void bindWatchers() {
        TextWatcher clearErrors = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                binding.tilName.setError(null);
                binding.tilEmail.setError(null);
                binding.tilPassword.setError(null);
                binding.tilConfirm.setError(null);
            }
        };
        binding.etName.addTextChangedListener(clearErrors);
        binding.etEmail.addTextChangedListener(clearErrors);
        binding.etConfirm.addTextChangedListener(clearErrors);
        binding.etPassword.addTextChangedListener(clearErrors);
        binding.etPassword.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String password = s.toString();
                binding.passwordStrength.setPassword(password);
                binding.passwordRequirements.update(password);
            }
        });
    }

    private void submit() {
        String name = text(binding.etName).trim();
        String email = text(binding.etEmail).trim();
        String password = text(binding.etPassword);
        String confirm = text(binding.etConfirm);
        clearFieldErrors();

        if (!AuthValidators.isValidName(name)) {
            binding.tilName.setError(getString(R.string.error_empty_name));
            binding.etName.requestFocus();
            return;
        }
        if (!AuthValidators.isValidEmail(email)) {
            binding.tilEmail.setError(getString(R.string.error_invalid_email));
            binding.etEmail.requestFocus();
            return;
        }
        if (!AuthValidators.isValidPassword(password)) {
            binding.tilPassword.setError(getString(R.string.error_short_password_register));
            binding.etPassword.requestFocus();
            return;
        }
        if (!AuthValidators.passwordsMatch(password, confirm)) {
            binding.tilConfirm.setError(getString(R.string.error_password_mismatch));
            binding.etConfirm.requestFocus();
            return;
        }
        if (!binding.cbTerms.isChecked()) {
            showMessage(getString(R.string.error_terms_required));
            return;
        }
        viewModel.register(name, email, password, confirm, true);
    }

    private void clearFieldErrors() {
        binding.tilName.setError(null);
        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);
        binding.tilConfirm.setError(null);
    }

    private void startGoogleRegistration() {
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
        binding.btnCreate.setEnabled(!busy);
        binding.btnGoogle.setEnabled(!busy);
        binding.cbTerms.setEnabled(!busy);
        binding.btnBack.setEnabled(!busy);
        binding.btnBackToLogin.setEnabled(!busy);
    }

    private void animateEntrance() {
        binding.signUpContent.setAlpha(0f);
        binding.signUpContent.setTranslationY(20f);
        binding.signUpContent.animate()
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
        if (message == null || message.isEmpty()) {
            return;
        }
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }

    private static String text(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }
}
