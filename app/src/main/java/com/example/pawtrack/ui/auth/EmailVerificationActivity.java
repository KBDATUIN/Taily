package com.example.pawtrack.ui.auth;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityEmailVerificationBinding;
import com.example.pawtrack.ui.main.MainActivity;
import com.example.pawtrack.utils.EmailMasker;
import com.example.pawtrack.viewmodel.EmailVerificationViewModel;
import com.google.android.material.snackbar.Snackbar;

/** Pending email-link verification screen for newly created accounts. */
public class EmailVerificationActivity extends AppCompatActivity {

    public static final String EXTRA_EMAIL = "extra_email";
    public static final String EXTRA_NAME = "extra_name";

    private static final String VERIFICATION_PREFS = "pawtrack_email_verification";
    private static final String KEY_RESEND_DEADLINE = "resend_deadline_";

    private ActivityEmailVerificationBinding binding;
    private EmailVerificationViewModel viewModel;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String email;
    private String name;
    private long resendDeadline;

    public static Intent newIntent(@NonNull Context context, String email, String name) {
        Intent intent = new Intent(context, EmailVerificationActivity.class);
        intent.putExtra(EXTRA_EMAIL, email);
        intent.putExtra(EXTRA_NAME, name);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEmailVerificationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(EmailVerificationViewModel.class);
        prefs = getSharedPreferences(VERIFICATION_PREFS, MODE_PRIVATE);
        email = getIntent().getStringExtra(EXTRA_EMAIL);
        name = getIntent().getStringExtra(EXTRA_NAME);

        bindContent();
        bindActions();
        bindObservers();
        restoreResendDeadline();
        animateEntrance();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateResendButton();
        handler.post(ticker);
    }

    private void bindContent() {
        String displayEmail = TextUtils.isEmpty(email) ? "" : EmailMasker.mask(email);
        binding.tvSubtitle.setText(getString(R.string.email_verification_subtitle, displayEmail));
        binding.tvEmail.setText(displayEmail);
    }

    private void bindActions() {
        binding.btnBack.setOnClickListener(v -> viewModel.cancelRegistration());
        binding.btnChangeEmail.setOnClickListener(v -> viewModel.cancelRegistration());
        binding.btnResend.setOnClickListener(v -> {
            viewModel.resendVerification();
        });
        binding.btnVerify.setOnClickListener(v -> viewModel.checkVerification());
    }

    private void bindObservers() {
        viewModel.getLoading().observe(this, this::setLoading);
        viewModel.getError().observe(this, message -> {
            if (!TextUtils.isEmpty(message)) {
                showMessage(message);
                viewModel.clearError();
            }
        });
        viewModel.getVerificationSent().observe(this, sent -> {
            if (Boolean.TRUE.equals(sent)) {
                startResendCooldown();
                showMessage(getString(R.string.verification_email_sent));
            }
        });
        viewModel.getVerified().observe(this, verified -> {
            if (Boolean.TRUE.equals(verified)) {
                clearResendDeadline();
                handler.removeCallbacks(ticker);
                binding.cardVerification.setVisibility(View.GONE);
                binding.cardSuccess.setVisibility(View.VISIBLE);
                handler.postDelayed(this::openMain, 1500L);
            }
        });
        viewModel.getAccountCancelled().observe(this, cancelled -> {
            if (Boolean.TRUE.equals(cancelled)) {
                clearResendDeadline();
                openSignUp();
            }
        });
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateResendButton();
            if (resendDeadline > System.currentTimeMillis()) {
                handler.postDelayed(this, 1000L);
            }
        }
    };

    private void startResendCooldown() {
        resendDeadline = System.currentTimeMillis()
                + EmailVerificationViewModel.RESEND_COOLDOWN_SECONDS * 1000L;
        if (!TextUtils.isEmpty(email)) {
            prefs.edit().putLong(KEY_RESEND_DEADLINE + email, resendDeadline).apply();
        }
        updateResendButton();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void restoreResendDeadline() {
        resendDeadline = TextUtils.isEmpty(email)
                ? 0L
                : prefs.getLong(KEY_RESEND_DEADLINE + email, 0L);
        updateResendButton();
    }

    private void clearResendDeadline() {
        if (!TextUtils.isEmpty(email)) {
            prefs.edit().remove(KEY_RESEND_DEADLINE + email).apply();
        }
    }

    private void updateResendButton() {
        long remaining = resendDeadline - System.currentTimeMillis();
        if (remaining <= 0) {
            binding.btnResend.setEnabled(true);
            binding.btnResend.setText(R.string.action_resend_verification);
            return;
        }
        binding.btnResend.setEnabled(false);
        binding.btnResend.setText(getString(R.string.resend_link_in,
                (int) Math.ceil(remaining / 1000.0)));
    }

    private void setLoading(Boolean loading) {
        boolean busy = Boolean.TRUE.equals(loading);
        binding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.btnVerify.setEnabled(!busy);
        binding.btnResend.setEnabled(!busy && resendDeadline <= System.currentTimeMillis());
        binding.btnChangeEmail.setEnabled(!busy);
        binding.btnBack.setEnabled(!busy);
    }

    private void animateEntrance() {
        binding.verificationContent.setAlpha(0f);
        binding.verificationContent.setTranslationY(20f);
        binding.verificationContent.animate()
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

    private void openSignUp() {
        Intent intent = new Intent(this, SignUpActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.putExtra(SignUpActivity.EXTRA_EMAIL, email);
        intent.putExtra(SignUpActivity.EXTRA_NAME, name);
        startActivity(intent);
        finish();
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }
}
