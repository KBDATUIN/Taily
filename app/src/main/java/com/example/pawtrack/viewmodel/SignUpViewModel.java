package com.example.pawtrack.viewmodel;

import android.app.Application;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.utils.AuthValidators;
import com.example.pawtrack.utils.ResultCallback;

/** Registration state for the Create account screen. */
public class SignUpViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<Boolean> accountCreated = new MutableLiveData<>();
    private final MutableLiveData<Boolean> success = new MutableLiveData<>();

    public SignUpViewModel(@NonNull Application application) {
        super(application);
        authRepository = new AuthRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<Boolean> getAccountCreated() {
        return accountCreated;
    }

    public LiveData<Boolean> getSuccess() {
        return success;
    }

    public void clearError() {
        error.setValue(null);
    }

    public void register(String name, String email, String password, String confirmPassword,
                         boolean termsAccepted) {
        String cleanName = name == null ? "" : name.trim();
        String cleanEmail = email == null ? "" : email.trim();
        if (!AuthValidators.isValidName(cleanName)) {
            error.setValue(getApplication().getString(R.string.error_empty_name));
            return;
        }
        if (!AuthValidators.isValidEmail(cleanEmail)) {
            error.setValue(getApplication().getString(R.string.error_invalid_email));
            return;
        }
        if (!AuthValidators.isValidPassword(password)) {
            error.setValue(getApplication().getString(R.string.error_short_password_register));
            return;
        }
        if (!AuthValidators.passwordsMatch(password, confirmPassword)) {
            error.setValue(getApplication().getString(R.string.error_password_mismatch));
            return;
        }
        if (!termsAccepted) {
            error.setValue(getApplication().getString(R.string.error_terms_required));
            return;
        }

        loading.setValue(true);
        error.setValue(null);
        authRepository.register(cleanName, cleanEmail, password, new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                accountCreated.setValue(true);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }

    public void signInWithGoogle(String idToken, String displayName, String photoUrl) {
        loading.setValue(true);
        error.setValue(null);
        authRepository.signInWithGoogleIdToken(idToken, displayName, photoUrl, new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
                success.setValue(true);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }

    public void cancelPendingRegistration() {
        loading.setValue(true);
        authRepository.cancelPendingRegistration(new ResultCallback() {
            @Override
            public void onSuccess() {
                loading.setValue(false);
            }

            @Override
            public void onError(String message) {
                loading.setValue(false);
                error.setValue(message);
            }
        });
    }
}
