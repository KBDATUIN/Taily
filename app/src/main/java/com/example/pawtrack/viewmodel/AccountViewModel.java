package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;

/** Account page state, backed by Firebase Auth or the local demo session. */
public class AccountViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;
    private final SessionManager sessionManager;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<Boolean> accountDeleted = new MutableLiveData<>();

    public AccountViewModel(@NonNull Application application) {
        super(application);
        authRepository = new AuthRepository(application);
        sessionManager = SessionManager.get();
    }

    public LiveData<Boolean> getLoading() { return loading; }
    public LiveData<String> getError() { return error; }
    public LiveData<String> getMessage() { return message; }
    public LiveData<Boolean> getAccountDeleted() { return accountDeleted; }

    public boolean isDemoMode() { return sessionManager.isDemoMode(); }
    public String getEmail() { return sessionManager.getEmail(); }
    public String getDisplayName() { return sessionManager.getDisplayName(); }
    public String getProviderSummary() { return authRepository.providerSummary(); }
    public long getCreationTimestamp() { return authRepository.creationTimestamp(); }
    public long getLastSignInTimestamp() { return authRepository.lastSignInTimestamp(); }
    public boolean hasPasswordProvider() { return authRepository.hasPasswordProvider(); }
    public boolean hasGoogleProvider() { return authRepository.hasGoogleProvider(); }

    public void clearMessages() {
        error.setValue(null);
        message.setValue(null);
    }

    public void saveDisplayName(String name) {
        if (name == null || name.trim().length() < 2) {
            error.setValue(getApplication().getString(R.string.error_update_profile));
            return;
        }
        loading.setValue(true);
        authRepository.updateDisplayName(name.trim(), new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                message.setValue(getApplication().getString(R.string.display_name_updated));
            }

            @Override
            public void onError(String errorMessage) {
                loading.setValue(false);
                error.setValue(errorMessage);
            }
        });
    }

    public void sendPasswordReset() {
        if (isDemoMode()) {
            error.setValue(getApplication().getString(R.string.error_auth_generic));
            return;
        }
        String email = getEmail();
        loading.setValue(true);
        authRepository.sendPasswordReset(email, new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                message.setValue(getApplication().getString(R.string.account_reset_sent, email));
            }

            @Override
            public void onError(String errorMessage) {
                loading.setValue(false);
                error.setValue(errorMessage);
            }
        });
    }

    public void deletePasswordAccount(String password) {
        loading.setValue(true);
        authRepository.deletePasswordAccount(password, deleteCallback());
    }

    public void deleteGoogleAccount(String idToken) {
        loading.setValue(true);
        authRepository.deleteGoogleAccount(idToken, deleteCallback());
    }

    public void logout() {
        authRepository.logout();
    }

    private ResultCallback deleteCallback() {
        return new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                accountDeleted.setValue(true);
            }

            @Override
            public void onError(String errorMessage) {
                loading.setValue(false);
                error.setValue(errorMessage);
            }
        };
    }
}
