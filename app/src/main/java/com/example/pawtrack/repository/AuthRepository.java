package com.example.pawtrack.repository;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import com.example.pawtrack.R;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.FcmTokenManager;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * All Firebase Authentication work lives here.
 * Screens should not talk to FirebaseAuth directly.
 */
public class AuthRepository {

    private static final String TAG = "AuthRepository";

    private final Context context;
    private final FirebaseAuth auth;

    public AuthRepository(Context context) {
        this.context = context.getApplicationContext();
        this.auth = FirebaseAuth.getInstance();
    }

    public void login(String email, String password, LoginCallback callback) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(messageFor(task.getException()));
                        return;
                    }
                    FirebaseUser user = auth.getCurrentUser();
                    if (user == null) {
                        callback.onError(context.getString(R.string.error_auth_generic));
                        return;
                    }
                    if (!user.isEmailVerified()) {
                        if (hasPasswordProvider(user)) {
                            // Keep the signed-in account so it can request a backend OTP.
                            callback.onEmailNotVerified(email != null ? email.trim() : user.getEmail());
                        } else {
                            safeSignOut();
                            callback.onError(context.getString(
                                    R.string.error_email_not_verified_google));
                        }
                        return;
                    }
                    ensureProfile(user);
                    FcmTokenManager.refreshToken();
                    maybeStartSampleMode(callback::onSuccess);
                });
    }

    public void register(String name, String email, String password, ResultCallback callback) {
        auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(messageFor(task.getException()));
                        return;
                    }
                    FirebaseUser user = auth.getCurrentUser();
                    if (user == null) {
                        callback.onError(context.getString(R.string.error_auth_generic));
                        return;
                    }
                    UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                            .setDisplayName(name)
                            .build();
                    user.updateProfile(profile).addOnCompleteListener(profileTask -> {
                        if (!profileTask.isSuccessful()) {
                            Log.w(TAG, "Could not update display name", profileTask.getException());
                        }
                        // Keep the new account signed in; the app prompts the user to
                        // open Firebase's verification link, then checks verification.
                        saveProfile(user.getUid(), name, email,
                                () -> sendVerificationEmail(new ResultCallback() {
                                    @Override
                                    public void onSuccess() {
                                        callback.onSuccess();
                                    }

                                    @Override
                                    public void onError(String message) {
                                        Log.w(TAG, "Could not send verification email: " + message);
                                        callback.onSuccess();
                                    }
                                }));
                    });
                });
    }

    public void signInWithGoogleIdToken(String idToken, @Nullable String displayName,
                                        @Nullable String photoUrl, ResultCallback callback) {
        if (TextUtils.isEmpty(idToken) || idToken.startsWith("REPLACE_")) {
            callback.onError(context.getString(R.string.error_google_not_configured));
            return;
        }
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        auth.signInWithCredential(credential)
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(messageFor(task.getException()));
                        return;
                    }
                    FirebaseUser user = auth.getCurrentUser();
                    if (user == null || !user.isEmailVerified()) {
                        safeSignOut();
                        callback.onError(context.getString(
                                R.string.error_email_not_verified_google));
                        return;
                    }
                    syncGoogleProfile(user, displayName, photoUrl, () -> {
                        ensureProfile(auth.getCurrentUser() == null ? user : auth.getCurrentUser());
                        FcmTokenManager.refreshToken();
                        maybeStartSampleMode(callback::onSuccess);
                    });
                });
    }

    private void syncGoogleProfile(FirebaseUser user, @Nullable String displayName,
                                   @Nullable String photoUrl, Runnable done) {
        String currentName = user.getDisplayName() == null ? "" : user.getDisplayName();
        String targetName = TextUtils.isEmpty(displayName) ? currentName : displayName.trim();
        Uri currentPhoto = user.getPhotoUrl();
        Uri targetPhoto = null;
        if (!TextUtils.isEmpty(photoUrl)) {
            targetPhoto = Uri.parse(photoUrl);
        } else if (currentPhoto != null) {
            targetPhoto = currentPhoto;
        }

        UserProfileChangeRequest.Builder builder = new UserProfileChangeRequest.Builder();
        boolean changed = false;
        if (!TextUtils.isEmpty(targetName) && !targetName.equals(currentName)) {
            builder.setDisplayName(targetName);
            changed = true;
        }
        if (targetPhoto != null && !targetPhoto.equals(currentPhoto)) {
            builder.setPhotoUri(targetPhoto);
            changed = true;
        }
        if (!changed) {
            done.run();
            return;
        }
        user.updateProfile(builder.build()).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                Log.w(TAG, "Could not sync Google profile", task.getException());
            }
            done.run();
        });
    }

    public boolean isDemoMode() {
        return SessionManager.get().isDemoMode();
    }

    public boolean hasPasswordProvider() {
        return hasPasswordProvider(currentUser());
    }

    private boolean hasPasswordProvider(@Nullable FirebaseUser user) {
        if (user == null) {
            return false;
        }
        for (com.google.firebase.auth.UserInfo provider : user.getProviderData()) {
            if (provider != null && "password".equals(provider.getProviderId())) {
                return true;
            }
        }
        return false;
    }

    public boolean hasGoogleProvider() {
        FirebaseUser user = currentUser();
        if (user == null) {
            return false;
        }
        for (com.google.firebase.auth.UserInfo provider : user.getProviderData()) {
            if (provider != null && "google.com".equals(provider.getProviderId())) {
                return true;
            }
        }
        return false;
    }

    public String providerSummary() {
        if (isDemoMode()) {
            return context.getString(R.string.account_provider_demo);
        }
        FirebaseUser user = currentUser();
        if (user == null) {
            return context.getString(R.string.account_provider_unknown);
        }
        List<String> providers = new ArrayList<>();
        for (com.google.firebase.auth.UserInfo provider : user.getProviderData()) {
            if (provider == null) {
                continue;
            }
            String id = provider.getProviderId();
            if ("password".equals(id)) {
                providers.add(context.getString(R.string.account_provider_email_password));
            } else if ("google.com".equals(id)) {
                providers.add(context.getString(R.string.account_provider_google));
            } else if (!"firebase".equals(id) && !providers.contains(id)) {
                providers.add(id);
            }
        }
        return providers.isEmpty()
                ? context.getString(R.string.account_provider_unknown)
                : android.text.TextUtils.join(", ", providers);
    }

    public long creationTimestamp() {
        return accountTimestamp(true);
    }

    public long lastSignInTimestamp() {
        return accountTimestamp(false);
    }

    public void updateDisplayName(String name, ResultCallback callback) {
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.length() < 2 || cleanName.length() > 60) {
            callback.onError(context.getString(R.string.error_update_profile));
            return;
        }
        if (isDemoMode()) {
            SessionManager.get().setDemoDisplayName(cleanName);
            callback.onSuccess();
            return;
        }
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        UserProfileChangeRequest profile = new UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build();
        user.updateProfile(profile).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                callback.onError(context.getString(R.string.error_update_profile));
                return;
            }
            saveProfileName(user.getUid(), cleanName);
            callback.onSuccess();
        });
    }

    public void deletePasswordAccount(String password, ResultCallback callback) {
        if (isDemoMode()) {
            deleteDemoAccount();
            callback.onSuccess();
            return;
        }
        FirebaseUser user = currentUser();
        String email = user == null || user.getEmail() == null ? "" : user.getEmail();
        if (user == null || TextUtils.isEmpty(email) || !hasPasswordProvider()) {
            callback.onError(context.getString(R.string.error_delete_account));
            return;
        }
        if (TextUtils.isEmpty(password)) {
            callback.onError(context.getString(R.string.error_delete_account));
            return;
        }
        AuthCredential credential = EmailAuthProvider.getCredential(email, password);
        reauthenticateAndDelete(user, credential, callback);
    }

    public void deleteGoogleAccount(String idToken, ResultCallback callback) {
        if (isDemoMode()) {
            deleteDemoAccount();
            callback.onSuccess();
            return;
        }
        FirebaseUser user = currentUser();
        if (user == null || !hasGoogleProvider() || TextUtils.isEmpty(idToken)) {
            callback.onError(context.getString(R.string.error_delete_account));
            return;
        }
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        reauthenticateAndDelete(user, credential, callback);
    }

    private void reauthenticateAndDelete(FirebaseUser user, AuthCredential credential,
                                         ResultCallback callback) {
        user.reauthenticate(credential).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                callback.onError(messageFor(task.getException()));
                return;
            }
            deleteUserAndCloudData(user, callback);
        });
    }

    private FirebaseUser currentUser() {
        try {
            return auth.getCurrentUser();
        } catch (Exception ignored) {
            return null;
        }
    }

    private long accountTimestamp(boolean created) {
        FirebaseUser user = currentUser();
        if (user == null || user.getMetadata() == null) {
            return -1L;
        }
        return created ? user.getMetadata().getCreationTimestamp()
                : user.getMetadata().getLastSignInTimestamp();
    }

    private void saveProfileName(String uid, String name) {
        try {
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_PROFILE)
                    .child("name")
                    .setValue(name);
        } catch (Exception ignored) {
            // Auth profile is the source of truth.
        }
    }

    /**
     * Makes sure /users/{uid}/profile exists so the account also has data in the
     * Firebase console. Existing profiles are never overwritten.
     */
    private void ensureProfile(@Nullable FirebaseUser user) {
        if (user == null) {
            return;
        }
        String uid = user.getUid();
        String email = user.getEmail() == null ? "" : user.getEmail();
        String name = user.getDisplayName();
        if (TextUtils.isEmpty(name)) {
            int at = email.indexOf('@');
            name = at > 0 ? email.substring(0, at) : email;
            if (TextUtils.isEmpty(name)) {
                name = context.getString(R.string.app_name) + " user";
            }
        }
        String profileName = name;
        String profilePhoto = user.getPhotoUrl() == null ? "" : user.getPhotoUrl().toString();
        try {
            DatabaseReference profileRef = FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_PROFILE);
            profileRef.get().addOnCompleteListener(task -> {
                if (task.isSuccessful() && task.getResult() != null
                        && task.getResult().exists()) {
                    if (!TextUtils.isEmpty(profilePhoto)) {
                        profileRef.child("photoUrl").setValue(profilePhoto);
                    }
                    return;
                }
                Map<String, Object> profile = new HashMap<>();
                profile.put("name", profileName);
                profile.put("email", email);
                profile.put("createdAt", System.currentTimeMillis());
                if (!TextUtils.isEmpty(profilePhoto)) {
                    profile.put("photoUrl", profilePhoto);
                }
                profileRef.setValue(profile);
            });
        } catch (Exception e) {
            Log.w(TAG, "Could not ensure profile", e);
        }
    }

    private void maybeStartSampleMode(@NonNull Runnable onDone) {
        if (SessionManager.get().isDemoMode()) {
            onDone.run();
            return;
        }
        FirebaseUser user = currentUser();
        if (user == null) {
            onDone.run();
            return;
        }
        try {
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(user.getUid())
                    .child(Constants.DB_USER_DEVICES)
                    .get()
                    .addOnCompleteListener(task -> {
                        boolean hasDevices = task.isSuccessful()
                                && task.getResult() != null
                                && task.getResult().hasChildren();
                        if (!hasDevices) {
                            SessionManager.get().startDemoSession();
                            DemoBackend.get(context).start();
                        }
                        onDone.run();
                    });
        } catch (Exception e) {
            Log.w(TAG, "Could not check for sample mode", e);
            onDone.run();
        }
    }

    private void deleteUserAndCloudData(FirebaseUser user, ResultCallback callback) {
        FcmTokenManager.removeToken();
        String uid = user.getUid();
        FirebaseDatabase database;
        try {
            database = FirebaseDatabase.getInstance();
        } catch (Exception e) {
            callback.onError(context.getString(R.string.error_delete_account));
            return;
        }

        database.getReference(Constants.DB_USERS)
                .child(uid)
                .get()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(context.getString(R.string.error_delete_account));
                        return;
                    }
                    Map<String, Object> deletes = new HashMap<>();
                    DataSnapshot usersNode = task.getResult();
                    for (DataSnapshot child : usersNode.child(Constants.DB_USER_DEVICES).getChildren()) {
                        String deviceId = child.getKey();
                        if (deviceId != null) {
                            deletes.put(Constants.DB_DEVICES + "/" + deviceId + "/"
                                    + Constants.DB_OWNERS + "/" + uid, null);
                        }
                    }
                    deletes.put(Constants.DB_USERS + "/" + uid, null);
                    database.getReference()
                            .updateChildren(deletes)
                            .addOnCompleteListener(deleteTask -> {
                                if (!deleteTask.isSuccessful()) {
                                    callback.onError(context.getString(R.string.error_delete_account));
                                    return;
                                }
                                // Pet photos live inside the RTDB /users/{uid} node,
                                // which was removed above, so nothing else to clean up.
                                deleteAuthUser(user, callback);
                            });
                });
    }

    private void deleteAuthUser(FirebaseUser user, ResultCallback callback) {
        user.delete().addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                callback.onError(messageFor(task.getException()));
                return;
            }
            clearGoogleCredentialState();
            try {
                auth.signOut();
            } catch (Exception ignored) {
                // User is already deleted.
            }
            SessionManager.get().clearSession();
            callback.onSuccess();
        });
    }

    private void deleteDemoAccount() {
        FcmTokenManager.removeToken();
        DemoBackend.get(context).stopAndReset();
        SessionManager.get().clearSession();
    }

    public void sendPasswordReset(String email, ResultCallback callback) {
        auth.sendPasswordResetEmail(email)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        callback.onSuccess();
                    } else {
                        callback.onError(messageFor(task.getException()));
                    }
                });
    }

    /** Enters the offline demo, which needs no Firebase account. */
    public void enterDemoMode(ResultCallback callback) {
        SessionManager.get().startDemoSession();
        DemoBackend.get(context).start();
        callback.onSuccess();
    }

    public void exitSampleMode() {
        MqttTrackerRepository.get(context).stop();
        DemoBackend.get(context).stopAndReset();
        SessionManager.get().exitDemoMode();
    }

    public void logout() {
        MqttTrackerRepository.get(context).stop();
        FcmTokenManager.removeToken();
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).stopAndReset();
        }
        clearGoogleCredentialState();
        try {
            auth.signOut();
        } catch (Exception ignored) {
            // Signing out a non-configured Firebase instance should not crash.
        }
        SessionManager.get().clearSession();
    }

    /**
     * Clears the Google credential state so the next sign-in shows the account
     * picker again instead of silently reusing the previous account.
     */
    private void clearGoogleCredentialState() {
        try {
            CredentialManager.create(context).clearCredentialStateAsync(
                    new ClearCredentialStateRequest(),
                    null,
                    ContextCompat.getMainExecutor(context),
                    new CredentialManagerCallback<Void, ClearCredentialException>() {
                        @Override
                        public void onResult(Void result) {
                            // Credential state cleared.
                        }

                        @Override
                        public void onError(@NonNull ClearCredentialException e) {
                            Log.d(TAG, "Could not clear Google credential state", e);
                        }
                    });
        } catch (Exception e) {
            // Credential Manager may be unavailable when Firebase is not configured.
            Log.d(TAG, "Could not clear Google credential state", e);
        }
    }

    private void saveProfile(String uid, String name, String email, @Nullable Runnable done) {
        try {
            Map<String, Object> profile = new HashMap<>();
            profile.put("name", name);
            profile.put("email", email);
            profile.put("createdAt", System.currentTimeMillis());
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_PROFILE)
                    .setValue(profile)
                    .addOnCompleteListener(task -> {
                        if (!task.isSuccessful()) {
                            Log.w(TAG, "Could not save profile", task.getException());
                        }
                        if (done != null) {
                            done.run();
                        }
                    });
        } catch (Exception e) {
            Log.w(TAG, "Could not save profile", e);
            if (done != null) {
                done.run();
            }
        }
    }

    public void sendVerificationEmail(ResultCallback callback) {
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError(context.getString(R.string.error_session_expired));
            return;
        }
        try {
            user.sendEmailVerification().addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    Log.w(TAG, "Could not send verification email", task.getException());
                    callback.onError(task.getException() == null
                            ? context.getString(R.string.error_email_delivery)
                            : messageFor(task.getException()));
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "Could not send verification email", e);
            callback.onError(context.getString(R.string.error_email_delivery));
        }
    }

    /** Reloads the user and lets them enter only after Firebase reports the link verified. */
    public void refreshEmailVerification(ResultCallback callback) {
        FirebaseUser user = currentUser();
        if (user == null) {
            callback.onError(context.getString(R.string.error_session_expired));
            return;
        }
        user.reload().addOnCompleteListener(reloadTask -> {
            if (!reloadTask.isSuccessful()
                    || auth.getCurrentUser() == null
                    || !auth.getCurrentUser().isEmailVerified()) {
                callback.onError(context.getString(R.string.error_email_not_verified_link));
                return;
            }
            ensureProfile(auth.getCurrentUser());
            FcmTokenManager.refreshToken();
            maybeStartSampleMode(callback::onSuccess);
        });
    }

    public void cancelPendingRegistration(ResultCallback callback) {
        FirebaseUser user = currentUser();
        if (user != null && !user.isEmailVerified() && hasPasswordProvider(user)) {
            user.delete().addOnCompleteListener(task -> {
                if (!task.isSuccessful()) {
                    callback.onError(context.getString(R.string.error_delete_account));
                    return;
                }
                safeSignOut();
                SessionManager.get().clearSession();
                callback.onSuccess();
            });
            return;
        }
        safeSignOut();
        SessionManager.get().clearSession();
        callback.onSuccess();
    }

    private void safeSignOut() {
        try {
            auth.signOut();
        } catch (Exception ignored) {
            // Nothing else to do.
        }
    }

    /** Converts Firebase error codes into beginner-friendly messages. */
    public String messageFor(@NonNull Exception exception) {
        String code = "";
        if (exception instanceof FirebaseAuthException) {
            code = ((FirebaseAuthException) exception).getErrorCode();
        }
        switch (code) {
            case "ERROR_INVALID_EMAIL":
                return context.getString(R.string.error_invalid_email);
            case "ERROR_WRONG_PASSWORD":
            case "ERROR_INVALID_CREDENTIAL":
            case "ERROR_INVALID_LOGIN_CREDENTIALS":
            case "ERROR_USER_NOT_FOUND":
                return context.getString(R.string.error_wrong_credentials);
            case "ERROR_EMAIL_ALREADY_IN_USE":
                return context.getString(R.string.error_email_in_use);
            case "ERROR_WEAK_PASSWORD":
                return context.getString(R.string.error_weak_password);
            case "ERROR_TOO_MANY_REQUESTS":
                return context.getString(R.string.error_too_many_requests);
            case "ERROR_REQUIRES_RECENT_LOGIN":
                return context.getString(R.string.error_reauth_required);
            case "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL":
                return context.getString(R.string.error_account_exists_google);
            case "ERROR_USER_MISMATCH":
                return context.getString(R.string.error_user_mismatch);
            case "ERROR_USER_DISABLED":
                return context.getString(R.string.error_user_disabled);
            case "ERROR_OPERATION_NOT_ALLOWED":
                return context.getString(R.string.error_provider_disabled);
            case "ERROR_NETWORK_REQUEST_FAILED":
                return context.getString(R.string.error_network);
            case "ERROR_INVALID_API_KEY":
            case "ERROR_API_KEY_NOT_VALID":
            case "ERROR_APP_NOT_AUTHORIZED":
            case "ERROR_INVALID_APP_CREDENTIAL":
                return context.getString(R.string.error_firebase_config);
            default:
                String raw = exception.getMessage();
                if (raw != null && raw.toLowerCase(Locale.ROOT).contains("api key")) {
                    return context.getString(R.string.error_firebase_config);
                }
                return context.getString(R.string.error_auth_generic);
        }
    }

    /** Callback with a dedicated path for accounts that still need email verification. */
    public interface LoginCallback {
        void onSuccess();

        void onError(String message);

        void onEmailNotVerified(String email);
    }
}
