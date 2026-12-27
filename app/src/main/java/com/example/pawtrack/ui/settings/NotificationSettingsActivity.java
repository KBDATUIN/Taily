package com.example.pawtrack.ui.settings;

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityNotificationSettingsBinding;
import com.example.pawtrack.utils.NotificationHelper;
import com.example.pawtrack.utils.SessionManager;
import com.google.android.material.snackbar.Snackbar;

/** Per-alert toggles, quiet hours and notification permission helpers. */
public class NotificationSettingsActivity extends AppCompatActivity {

    private ActivityNotificationSettingsBinding binding;
    private SessionManager session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNotificationSettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        session = SessionManager.get();

        binding.toolbar.setNavigationOnClickListener(v -> finish());

        bindSwitches();
        updateQuietTimes();
        binding.switchQuiet.setOnCheckedChangeListener((button, checked) -> {
            session.setQuietHoursEnabled(checked);
            updateQuietTimes();
        });
        binding.btnQuietStart.setOnClickListener(v -> pickQuietTime(true));
        binding.btnQuietEnd.setOnClickListener(v -> pickQuietTime(false));
        binding.btnTest.setOnClickListener(v -> sendTest());
        binding.btnEnableNotifications.setOnClickListener(v -> openNotificationSettings());
        updateBlockedUi();
    }

    private void bindSwitches() {
        binding.switchMaster.setChecked(session.isNotificationsMasterEnabled());
        binding.switchGeofence.setChecked(session.isGeofenceAlertsEnabled());
        binding.switchBattery.setChecked(session.isLowBatteryAlertsEnabled());
        binding.switchOffline.setChecked(session.isOfflineAlertsEnabled());
        binding.switchCharging.setChecked(session.isChargingAlertsEnabled());
        binding.switchQuiet.setChecked(session.isQuietHoursEnabled());
        updateChildSwitches();

        binding.switchMaster.setOnCheckedChangeListener((button, checked) -> {
            session.setNotificationsMasterEnabled(checked);
            updateChildSwitches();
            if (checked) {
                requestNotificationPermissionIfNeeded();
            }
            updateBlockedUi();
        });
        binding.switchGeofence.setOnCheckedChangeListener((button, checked) ->
                session.setGeofenceAlertsEnabled(checked));
        binding.switchBattery.setOnCheckedChangeListener((button, checked) ->
                session.setLowBatteryAlertsEnabled(checked));
        binding.switchOffline.setOnCheckedChangeListener((button, checked) ->
                session.setOfflineAlertsEnabled(checked));
        binding.switchCharging.setOnCheckedChangeListener((button, checked) ->
                session.setChargingAlertsEnabled(checked));
    }

    private void updateChildSwitches() {
        boolean enabled = binding.switchMaster.isChecked();
        binding.switchGeofence.setEnabled(enabled);
        binding.switchBattery.setEnabled(enabled);
        binding.switchOffline.setEnabled(enabled);
        binding.switchCharging.setEnabled(enabled);
        float alpha = enabled ? 1f : 0.5f;
        binding.switchGeofence.setAlpha(alpha);
        binding.switchBattery.setAlpha(alpha);
        binding.switchOffline.setAlpha(alpha);
        binding.switchCharging.setAlpha(alpha);
    }

    private void updateQuietTimes() {
        boolean enabled = binding.switchQuiet.isChecked();
        binding.quietTimes.setVisibility(enabled ? View.VISIBLE : View.GONE);
        binding.btnQuietStart.setText(getString(R.string.quiet_time_format,
                getString(R.string.quiet_start),
                SessionManager.formatMinutesOfDay(session.getQuietStartMinutes())));
        binding.btnQuietEnd.setText(getString(R.string.quiet_time_format,
                getString(R.string.quiet_end),
                SessionManager.formatMinutesOfDay(session.getQuietEndMinutes())));
    }

    private void pickQuietTime(boolean start) {
        int minutes = start ? session.getQuietStartMinutes() : session.getQuietEndMinutes();
        new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            int value = hourOfDay * 60 + minute;
            if (start) {
                session.setQuietStartMinutes(value);
            } else {
                session.setQuietEndMinutes(value);
            }
            updateQuietTimes();
        }, minutes / 60, minutes % 60, true).show();
    }

    private void sendTest() {
        if (!NotificationHelper.canPostNotifications(this)) {
            updateBlockedUi();
            return;
        }
        if (!session.isNotificationsMasterEnabled()) {
            showMessage(getString(R.string.notifications_off_message));
            return;
        }
        if (session.isInQuietHoursNow()) {
            showMessage(getString(R.string.quiet_hours_active));
            return;
        }
        NotificationHelper.postTest(this);
        showMessage(getString(R.string.test_notification_sent));
    }

    private void updateBlockedUi() {
        boolean blocked = !NotificationHelper.canPostNotifications(this);
        binding.tvBlockedHint.setVisibility(blocked ? View.VISIBLE : View.GONE);
        binding.btnEnableNotifications.setVisibility(blocked ? View.VISIBLE : View.GONE);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 412);
        }
    }

    private void openNotificationSettings() {
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        } else {
            intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName()));
        }
        try {
            startActivity(intent);
        } catch (Exception ignored) {
            // Some devices do not expose this settings screen.
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateBlockedUi();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updateBlockedUi();
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }
}
