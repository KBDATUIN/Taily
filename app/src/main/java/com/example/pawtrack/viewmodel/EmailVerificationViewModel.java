package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.utils.ResultCallback;

/** Pending email-link verification and resend state. */
public class EmailVerificationViewModel extends AndroidViewModel {

    public static final int RESEND_COOLDOWN_SECONDS = 60;

    private final AuthRepository authRepository;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<Boolean> verificationSent = new MutableLiveData<>();
    private final MutableLiveData<Boolean> verified = new MutableLiveData<>();
    private final MutableLiveData<Boolean> accountCancelled = new MutableLiveData<>();

    public EmailVerificationViewModel(@NonNull Application application) {
        super(application);
        authRepository = new AuthRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<Boolean> getVerificationSent() {
        return verificationSent;
    }

    public LiveData<Boolean> getVerified() {
        return verified;
    }

    public LiveData<Boolean> getAccountCancelled() {
        return accountCancelled;
    }

    public void clearError() {
        error.setValue(null);
    }

    public void resendVerification() {
        loading.setValue(true);
        error.setValue(null);
        authRepository.sendVerificationEmail(new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                verificationSent.setValue(true);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }

    public void checkVerification() {
        loading.setValue(true);
        error.setValue(null);
        authRepository.refreshEmailVerification(new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                verified.setValue(true);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }

    public void cancelRegistration() {
        loading.setValue(true);
        authRepository.cancelPendingRegistration(new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                accountCancelled.setValue(true);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }
}
