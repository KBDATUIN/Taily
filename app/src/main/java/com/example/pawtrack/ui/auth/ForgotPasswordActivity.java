package com.example.pawtrack.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityForgotPasswordBinding;
import com.example.pawtrack.utils.AuthValidators;
import com.example.pawtrack.utils.EmailMasker;
import com.example.pawtrack.viewmodel.ForgotPasswordViewModel;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

/** Sends the standard Firebase password reset link to the account email. */
public class ForgotPasswordActivity extends AppCompatActivity {

    private ActivityForgotPasswordBinding binding;
    private ForgotPasswordViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(ForgotPasswordViewModel.class);

        bindActions();
        bindObservers();
        animateEntrance();
    }

    private void bindActions() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnSendReset.setOnClickListener(v -> submit());
        binding.btnDone.setOnClickListener(v -> {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
        binding.btnUseDifferentEmail.setOnClickListener(v -> showForm());
        binding.etEmail.setOnEditorActionListener((textView, actionId, event) -> {
            submit();
            return true;
        });
        binding.etEmail.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                binding.tilEmail.setError(null);
            }
        });
    }

    private void bindObservers() {
        viewModel.getLoading().observe(this, this::setLoading);
        viewModel.getError().observe(this, message -> {
            if (!TextUtils.isEmpty(message)) {
                showMessage(message);
                viewModel.clearError();
            }
        });
        viewModel.getSentEmail().observe(this, email -> {
            if (!TextUtils.isEmpty(email)) {
                showSent(email);
            }
        });
    }

    private void submit() {
        String email = text(binding.etEmail).trim();
        binding.tilEmail.setError(null);
        if (!AuthValidators.isValidEmail(email)) {
            binding.tilEmail.setError(getString(R.string.error_invalid_email));
            binding.etEmail.requestFocus();
            return;
        }
        viewModel.requestReset(email);
    }

    private void showSent(String email) {
        binding.cardForm.setVisibility(View.GONE);
        binding.cardSent.setVisibility(View.VISIBLE);
        binding.tvSentBody.setText(getString(R.string.forgot_password_sent_body,
                EmailMasker.mask(email)));
    }

    private void showForm() {
        binding.cardSent.setVisibility(View.GONE);
        binding.cardForm.setVisibility(View.VISIBLE);
        binding.etEmail.requestFocus();
    }

    private void setLoading(Boolean loading) {
        boolean busy = Boolean.TRUE.equals(loading);
        binding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.btnSendReset.setEnabled(!busy);
        binding.btnBack.setEnabled(!busy);
    }

    private void animateEntrance() {
        binding.forgotContent.setAlpha(0f);
        binding.forgotContent.setTranslationY(20f);
        binding.forgotContent.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }

    private static String text(TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }
}
