package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.utils.AuthValidators;
import com.example.pawtrack.utils.ResultCallback;

/** Forgot-password state for Firebase's built-in reset link. */
public class ForgotPasswordViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> sentEmail = new MutableLiveData<>();

    public ForgotPasswordViewModel(@NonNull Application application) {
        super(application);
        authRepository = new AuthRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<String> getSentEmail() {
        return sentEmail;
    }

    public void clearError() {
        error.setValue(null);
    }

    public void requestReset(String email) {
        String cleanEmail = email == null ? "" : email.trim();
        if (!AuthValidators.isValidEmail(cleanEmail)) {
            error.setValue(getApplication().getString(R.string.error_invalid_email));
            return;
        }

        loading.setValue(true);
        error.setValue(null);
        authRepository.sendPasswordReset(cleanEmail, new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                sentEmail.setValue(cleanEmail);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }
}
