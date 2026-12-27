package com.example.pawtrack.ui.account;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityAccountSettingsBinding;
import com.example.pawtrack.ui.auth.LoginActivity;
import com.example.pawtrack.utils.GlideUtils;
import com.example.pawtrack.utils.SessionManager;
import com.example.pawtrack.viewmodel.AccountViewModel;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Locale;

/** Dedicated account settings screen. */
public class AccountSettingsActivity extends AppCompatActivity {

    private ActivityAccountSettingsBinding binding;
    private AccountViewModel viewModel;
    private SessionManager session;
    private CredentialManager credentialManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountSettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        viewModel = new ViewModelProvider(this).get(AccountViewModel.class);
        session = SessionManager.get();
        credentialManager = CredentialManager.create(getApplicationContext());

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        setupObservers();
        bindAccount();

        binding.btnSaveName.setOnClickListener(v -> saveName());
        binding.tilEmail.setEndIconOnClickListener(v -> copyEmail());
        binding.rowChangePassword.setOnClickListener(v -> confirmPasswordReset());
        binding.rowDeleteAccount.setOnClickListener(v -> confirmDeleteAccount());
        binding.btnSignOut.setOnClickListener(v -> confirmLogout());
    }

    private void bindAccount() {
        boolean demo = session.isDemoMode();
        String name = displayNameOrEmail();
        binding.tvProfileName.setText(name);
        binding.tvMonogram.setText(initials(name));
        GlideUtils.loadProfilePhoto(binding.ivProfilePhoto, session.getPhotoUrl(),
                binding.tvMonogram);
        binding.tvEmail.setText(session.getEmail());
        binding.tvProviderBadge.setText(viewModel.getProviderSummary().toUpperCase(Locale.getDefault()));
        binding.tvDemoNote.setVisibility(demo ? View.VISIBLE : View.GONE);
        binding.etAccountName.setText(name);
        binding.etEmail.setText(session.getEmail());
        binding.rowChangePassword.setVisibility(viewModel.hasPasswordProvider()
                ? View.VISIBLE : View.GONE);
    }

    private String initials(String name) {
        if (TextUtils.isEmpty(name)) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        StringBuilder initials = new StringBuilder();
        if (!parts[0].isEmpty()) {
            initials.append(Character.toUpperCase(parts[0].charAt(0)));
        }
        if (parts.length > 1 && !parts[parts.length - 1].isEmpty()) {
            initials.append(Character.toUpperCase(parts[parts.length - 1].charAt(0)));
        }
        return initials.length() == 0 ? "?" : initials.toString();
    }

    private String displayNameOrEmail() {
        String name = session.getDisplayName();
        if (name == null || name.isEmpty()) {
            String email = session.getEmail();
            return TextUtils.isEmpty(email) ? getString(R.string.app_name) : email;
        }
        return name;
    }

    private void setupObservers() {
        viewModel.getLoading().observe(this, busy -> {
            boolean loading = Boolean.TRUE.equals(busy);
            binding.btnSaveName.setEnabled(!loading);
            binding.btnSignOut.setEnabled(!loading);
            binding.rowChangePassword.setEnabled(!loading);
            binding.rowDeleteAccount.setEnabled(!loading);
        });
        viewModel.getError().observe(this, message -> {
            if (!TextUtils.isEmpty(message)) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
        viewModel.getMessage().observe(this, message -> {
            if (!TextUtils.isEmpty(message)) {
                showMessage(message);
                viewModel.clearMessages();
                bindAccount();
            }
        });
        viewModel.getAccountDeleted().observe(this, deleted -> {
            if (Boolean.TRUE.equals(deleted)) {
                openLoginAfterDelete();
            }
        });
    }

    private void saveName() {
        String name = binding.etAccountName.getText() == null
                ? "" : binding.etAccountName.getText().toString().trim();
        if (name.length() < 2) {
            binding.etAccountName.setError(getString(R.string.error_update_profile));
            return;
        }
        binding.etAccountName.setError(null);
        viewModel.saveDisplayName(name);
        binding.tvProfileName.setText(name);
        binding.tvMonogram.setText(initials(name));
    }

    private void copyEmail() {
        String email = session.getEmail();
        if (TextUtils.isEmpty(email)) {
            showMessage(getString(R.string.error_auth_generic));
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.copy_email), email));
            showMessage(getString(R.string.email_copied));
        }
    }

    private void confirmPasswordReset() {
        String email = session.getEmail();
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.change_password)
                .setMessage(getString(R.string.reset_message) + "\n\n" + email)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.reset_send, (dialog, which) ->
                        viewModel.sendPasswordReset())
                .show();
    }

    private void confirmDeleteAccount() {
        if (session.isDemoMode()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.delete_account_title)
                    .setMessage(R.string.delete_account_message)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.confirm_delete, (dialog, which) ->
                            viewModel.deletePasswordAccount(""))
                    .show();
            return;
        }
        if (viewModel.hasPasswordProvider()) {
            View content = getLayoutInflater().inflate(R.layout.dialog_delete_account, null);
            TextInputEditText input = content.findViewById(R.id.input_delete_password);
            AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.delete_account_title)
                    .setMessage(R.string.delete_account_message)
                    .setView(content)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.confirm_delete, null)
                    .create();
            dialog.setOnShowListener(d -> {
                Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                positive.setOnClickListener(v -> {
                    String password = input.getText() == null ? "" : input.getText().toString();
                    if (TextUtils.isEmpty(password)) {
                        input.setError(getString(R.string.error_reauth_required));
                        return;
                    }
                    viewModel.deletePasswordAccount(password);
                    dialog.dismiss();
                });
            });
            dialog.show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_account_title)
                .setMessage(R.string.delete_account_google)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.confirm_delete, (dialog, which) ->
                        startGoogleDeleteReauth())
                .show();
    }

    /**
     * Gets a fresh Google ID token so Firebase can re-authenticate the user
     * before deleting the account.
     */
    private void startGoogleDeleteReauth() {
        String webClientId = getString(R.string.web_client_id);
        if (TextUtils.isEmpty(webClientId) || webClientId.startsWith("REPLACE_")
                || !webClientId.contains(".apps.googleusercontent.com")) {
            showMessage(getString(R.string.error_google_not_configured));
            return;
        }
        GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setServerClientId(webClientId)
                .build();
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build();
        credentialManager.getCredentialAsync(this, request, null,
                ContextCompat.getMainExecutor(this),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Credential credential = result.getCredential();
                        if (!(credential instanceof CustomCredential)) {
                            showMessage(getString(R.string.error_google_signin));
                            return;
                        }
                        CustomCredential customCredential = (CustomCredential) credential;
                        if (!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                .equals(customCredential.getType())) {
                            showMessage(getString(R.string.error_google_signin));
                            return;
                        }
                        try {
                            GoogleIdTokenCredential googleCredential =
                                    GoogleIdTokenCredential.createFrom(customCredential.getData());
                            viewModel.deleteGoogleAccount(googleCredential.getIdToken());
                        } catch (Exception e) {
                            showMessage(getString(R.string.error_google_signin));
                        }
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        if (isFinishing() || isDestroyed()
                                || e instanceof GetCredentialCancellationException) {
                            return;
                        }
                        if (e instanceof NoCredentialException) {
                            showMessage(getString(R.string.error_google_no_accounts));
                            return;
                        }
                        showMessage(getString(R.string.error_google_signin));
                    }
                });
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.logout_confirm_title)
                .setMessage(R.string.logout_confirm_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_logout, (dialog, which) -> {
                    viewModel.logout();
                    openLogin();
                })
                .show();
    }

    private void openLoginAfterDelete() {
        android.widget.Toast.makeText(this, R.string.account_deleted,
                android.widget.Toast.LENGTH_LONG).show();
        openLogin();
    }

    private void openLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }
}
