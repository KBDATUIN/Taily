package com.example.pawtrack.utils;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.pawtrack.R;
import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.ui.main.MainActivity;

/**
 * Builds and posts local notifications.
 *
 * Server push messages from the Cloud Function are data-only, so the same
 * method is used both for alerts while the app is open and while it is closed.
 */
public final class NotificationHelper {

    private NotificationHelper() {
        // Utility class.
    }

    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        NotificationChannel alerts = new NotificationChannel(
                Constants.CHANNEL_ALERTS,
                context.getString(R.string.channel_alerts_name),
                NotificationManager.IMPORTANCE_HIGH);
        alerts.setDescription(context.getString(R.string.channel_alerts_description));
        alerts.enableVibration(true);

        NotificationChannel find = new NotificationChannel(
                Constants.CHANNEL_FIND,
                context.getString(R.string.notification_channel_find_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        find.setDescription(context.getString(R.string.notification_channel_find_description));

        manager.createNotificationChannel(alerts);
        manager.createNotificationChannel(find);
    }

    public static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /**
     * Shows an alert if the user has enabled that alert type and quiet hours
     * do not currently apply. The alert is still stored in the alert history
     * regardless of this method.
     */
    public static void postAlert(Context context, AlertItem alert) {
        SessionManager session = SessionManager.get();
        if (!session.isAlertTypeEnabled(alert.type) || session.isInQuietHoursNow()) {
            return;
        }
        if (!canPostNotifications(context)) {
            return;
        }

        String title = titleForType(context, alert.type);
        String body = alert.message == null || alert.message.isEmpty()
                ? context.getString(R.string.fcm_default_message)
                : alert.message;

        Intent intent = new Intent(context, MainActivity.class)
                .putExtra(Constants.EXTRA_OPEN_ALERTS, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int requestCode = alert.id == null ? (int) System.currentTimeMillis()
                : alert.id.hashCode();
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, Constants.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_paw)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setColor(ContextCompat.getColor(context, R.color.orange_primary));

        notifySafely(context, requestCode, builder.build());
    }

    private static void notifySafely(Context context, int id, Notification notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification);
        } catch (SecurityException ignored) {
            // The permission can be revoked between the check and this call.
        }
    }

    public static void postFindConfirmation(Context context, String petName) {
        if (!canPostNotifications(context) || !SessionManager.get().isNotificationsMasterEnabled()) {
            return;
        }
        String body = context.getString(R.string.notification_find_body);
        if (petName != null && !petName.isEmpty()) {
            body = petName + ": " + body;
        }
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 9001, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(context, Constants.CHANNEL_FIND)
                .setSmallIcon(R.drawable.ic_paw)
                .setContentTitle(context.getString(R.string.notification_title_find))
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setColor(ContextCompat.getColor(context, R.color.teal_secondary))
                .build();

        notifySafely(context, 9001, notification);
    }

    /** Used by the "Send test notification" button. */
    public static void postTest(Context context) {
        AlertItem test = new AlertItem(
                Constants.ALERT_GEOFENCE_EXIT,
                "Bella left Home (test notification)",
                System.currentTimeMillis(),
                0, 0, "DEMO", "");
        SessionManager session = SessionManager.get();
        boolean master = session.isNotificationsMasterEnabled();
        boolean quiet = session.isInQuietHoursNow();
        if (!master || quiet) {
            return;
        }
        if (!canPostNotifications(context)) {
            return;
        }
        Intent intent = new Intent(context, MainActivity.class)
                .putExtra(Constants.EXTRA_OPEN_ALERTS, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 9002, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, Constants.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_paw)
                .setContentTitle(context.getString(R.string.notification_title_geofence))
                .setContentText(test.message)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setColor(ContextCompat.getColor(context, R.color.orange_primary));

        notifySafely(context, 9002, builder.build());
    }

    public static String titleForType(Context context, String type) {
        if (type == null) {
            return context.getString(R.string.notification_title_generic);
        }
        switch (type) {
            case Constants.ALERT_GEOFENCE_ENTER:
            case Constants.ALERT_GEOFENCE_EXIT:
                return context.getString(R.string.notification_title_geofence);
            case Constants.ALERT_LOW_BATTERY:
                return context.getString(R.string.notification_title_battery);
            case Constants.ALERT_OFFLINE:
                return context.getString(R.string.notification_title_offline);
            case Constants.ALERT_CHARGING_STARTED:
            case Constants.ALERT_CHARGING_STOPPED:
                return context.getString(R.string.notification_title_charging);
            default:
                return context.getString(R.string.notification_title_generic);
        }
    }
}
