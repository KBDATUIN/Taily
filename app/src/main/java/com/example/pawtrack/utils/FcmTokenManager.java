package com.example.pawtrack.utils;

import android.text.TextUtils;
import android.util.Log;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.messaging.FirebaseMessaging;

/**
 * Saves the device FCM registration token under the signed-in user so the
 * Cloud Function knows where to send push notifications.
 */
public final class FcmTokenManager {

    private static final String TAG = "FcmTokenManager";

    private FcmTokenManager() {
        // Utility class.
    }

    public static void saveToken(String token) {
        if (TextUtils.isEmpty(token)) {
            return;
        }
        SessionManager session = SessionManager.get();
        if (session.isDemoMode()) {
            return;
        }
        String uid = session.getUserId();
        if (uid == null) {
            return;
        }
        try {
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_FCM_TOKEN)
                    .setValue(token);
        } catch (Exception e) {
            Log.w(TAG, "Could not save FCM token", e);
        }
    }

    /** Fetches the current token and stores it. Safe to call repeatedly. */
    public static void refreshToken() {
        SessionManager session = SessionManager.get();
        if (session.isDemoMode() || session.getUserId() == null) {
            return;
        }
        try {
            FirebaseMessaging.getInstance().getToken()
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful() && task.getResult() != null) {
                            saveToken(task.getResult());
                        } else {
                            Log.w(TAG, "FCM token fetch failed", task.getException());
                        }
                    });
        } catch (Exception e) {
            Log.w(TAG, "FCM is not available", e);
        }
    }

    /** Best-effort removal on logout. */
    public static void removeToken() {
        SessionManager session = SessionManager.get();
        if (session.isDemoMode()) {
            return;
        }
        String uid = session.getUserId();
        if (uid == null) {
            return;
        }
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_FCM_TOKEN);
            ref.removeValue();
        } catch (Exception e) {
            Log.w(TAG, "Could not remove FCM token", e);
        }
    }
}
