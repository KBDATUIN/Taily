package com.example.pawtrack.viewmodel;

import android.app.Application;
import android.text.TextUtils;
import android.util.Patterns;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.utils.ResultCallback;

/** Validation and navigation state for email/password sign-in. */
public class LoginViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<Boolean> success = new MutableLiveData<>();
    private final MutableLiveData<String> pendingVerificationEmail = new MutableLiveData<>();

    public LoginViewModel(@NonNull Application application) {
        super(application);
        authRepository = new AuthRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<Boolean> getSuccess() {
        return success;
    }

    public LiveData<String> getPendingVerificationEmail() {
        return pendingVerificationEmail;
    }

    public LiveData<String> getErrorMessage() {
        return error;
    }

    public void clearError() {
        error.setValue(null);
    }

    public void clearPendingVerificationEmail() {
        pendingVerificationEmail.setValue(null);
    }

    public void login(String email, String password) {
        String cleanEmail = email == null ? "" : email.trim();
        if (!isValidEmail(cleanEmail)) {
            error.setValue(getApplication().getString(R.string.error_invalid_email));
            return;
        }
        if (TextUtils.isEmpty(password)) {
            error.setValue(getApplication().getString(R.string.error_short_password));
            return;
        }

        loading.setValue(true);
        error.setValue(null);
        authRepository.login(cleanEmail, password, new AuthRepository.LoginCallback() {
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

            @Override
            public void onEmailNotVerified(String email) {
                loading.setValue(false);
                pendingVerificationEmail.setValue(email);
            }
        });
    }

    public void signInWithGoogle(String idToken, String displayName, String photoUrl) {
        run(callback -> authRepository.signInWithGoogleIdToken(
                idToken, displayName, photoUrl, callback));
    }

    public void enterDemoMode() {
        run(callback -> authRepository.enterDemoMode(callback));
    }

    private void run(AuthAction action) {
        loading.setValue(true);
        error.setValue(null);
        action.run(new ResultCallback() {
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

    private boolean isValidEmail(String email) {
        return !TextUtils.isEmpty(email) && Patterns.EMAIL_ADDRESS.matcher(email).matches();
    }

    private interface AuthAction {
        void run(ResultCallback callback);
    }
}
