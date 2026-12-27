package com.example.pawtrack.ui.auth;

import android.app.Activity;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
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

import com.example.pawtrack.R;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

/** Shared Credential Manager flow for Google sign-in and registration. */
public class GoogleAuthController {

    private static final String TAG = "GoogleAuthController";

    private final Activity activity;
    private final CredentialManager credentialManager;

    public GoogleAuthController(Activity activity) {
        this.activity = activity;
        credentialManager = CredentialManager.create(activity.getApplicationContext());
    }

    /**
     * Starts the standard Google OAuth 2.0 / OpenID Connect flow.
     * filterByAuthorizedAccounts=false lists accounts that still need consent,
     * so brand-new users receive the allow/deny prompt.
     */
    public void signIn(Callback callback) {
        String webClientId = activity.getString(R.string.web_client_id);
        if (TextUtils.isEmpty(webClientId) || webClientId.startsWith("REPLACE_")
                || !webClientId.contains(".apps.googleusercontent.com")) {
            callback.onError(activity.getString(R.string.error_google_not_configured));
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

        credentialManager.getCredentialAsync(activity, request, null,
                ContextCompat.getMainExecutor(activity),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleCredential(result, callback);
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        handleError(e, callback);
                    }
                });
    }

    private void handleCredential(GetCredentialResponse response, Callback callback) {
        Credential credential = response.getCredential();
        if (!(credential instanceof CustomCredential)) {
            callback.onError(activity.getString(R.string.error_google_signin));
            return;
        }
        CustomCredential customCredential = (CustomCredential) credential;
        if (!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                .equals(customCredential.getType())) {
            callback.onError(activity.getString(R.string.error_google_signin));
            return;
        }
        try {
            GoogleIdTokenCredential googleCredential =
                    GoogleIdTokenCredential.createFrom(customCredential.getData());
            String photoUrl = googleCredential.getProfilePictureUri() == null ? null
                    : googleCredential.getProfilePictureUri().toString();
            callback.onIdToken(googleCredential.getIdToken(),
                    googleCredential.getDisplayName(), photoUrl);
        } catch (Exception e) {
            Log.w(TAG, "Could not parse the Google ID token", e);
            callback.onError(activity.getString(R.string.error_google_signin));
        }
    }

    private void handleError(@NonNull GetCredentialException e, Callback callback) {
        if (e instanceof GetCredentialCancellationException) {
            callback.onCancelled();
            return;
        }
        if (e instanceof NoCredentialException) {
            callback.onError(activity.getString(R.string.error_google_no_accounts));
            return;
        }
        Log.w(TAG, "Google sign-in failed", e);
        callback.onError(activity.getString(R.string.error_google_signin));
    }

    public interface Callback {
        void onIdToken(String idToken, String displayName, String photoUrl);

        void onError(String message);

        void onCancelled();
    }
}
