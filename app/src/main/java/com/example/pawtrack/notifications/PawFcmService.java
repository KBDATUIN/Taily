package com.example.pawtrack.notifications;

import androidx.annotation.NonNull;

import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.utils.FcmTokenManager;
import com.example.pawtrack.utils.NotificationHelper;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Receives data-only messages from the Cloud Function.
 *
 * Data-only messages (instead of a "notification" payload) let the app apply
 * the user's per-type toggles and quiet hours before showing a notification.
 * Android starts this service even when the app is in the background, so alerts
 * still arrive when the UI is closed.
 */
public class PawFcmService extends FirebaseMessagingService {

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        FcmTokenManager.saveToken(token);
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);
        Map<String, String> data = remoteMessage.getData();
        if (data.isEmpty()) {
            return;
        }
        AlertItem alert = AlertItem.fromFcmData(data);
        if (alert.message.isEmpty()) {
            alert.message = getString(com.example.pawtrack.R.string.fcm_default_message);
        }
        NotificationHelper.postAlert(getApplicationContext(), alert);
    }
}
