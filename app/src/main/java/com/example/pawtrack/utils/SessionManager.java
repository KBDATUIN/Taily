package com.example.pawtrack.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Small session + settings store backed by SharedPreferences.
 *
 * It also exposes LiveData for settings that need to update open screens
 * immediately (selected pet, units, map type).
 */
public final class SessionManager {

    private static SessionManager instance;

    private final SharedPreferences prefs;

    private final MutableLiveData<String> selectedDeviceId = new MutableLiveData<>();
    private final MutableLiveData<String> units = new MutableLiveData<>();
    private final MutableLiveData<String> mapType = new MutableLiveData<>();

    private SessionManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE);

        selectedDeviceId.setValue(prefs.getString(Constants.KEY_SELECTED_DEVICE, null));
        units.setValue(prefs.getString(Constants.KEY_UNITS, Constants.UNITS_KM));
        mapType.setValue(prefs.getString(Constants.KEY_MAP_TYPE, Constants.MAP_NORMAL));
    }

    public static synchronized void init(Context context) {
        if (instance == null) {
            instance = new SessionManager(context);
        }
    }

    public static SessionManager get() {
        if (instance == null) {
            throw new IllegalStateException("SessionManager.init() must be called in Application.onCreate()");
        }
        return instance;
    }

    // ------------------------------------------------------------------
    // Authentication / demo mode
    // ------------------------------------------------------------------

    public boolean isDemoMode() {
        return prefs.getBoolean(Constants.KEY_DEMO_MODE, false);
    }

    public void startDemoSession() {
        prefs.edit()
                .putBoolean(Constants.KEY_DEMO_MODE, true)
                .putString(Constants.KEY_DEMO_EMAIL, Constants.DEMO_EMAIL)
                .apply();
    }

    public boolean isLoggedIn() {
        if (isDemoMode()) {
            return true;
        }
        try {
            return FirebaseAuth.getInstance().getCurrentUser() != null;
        } catch (Exception e) {
            // Firebase may not be configured yet; fail closed.
            return false;
        }
    }

    @Nullable
    public String getUserId() {
        if (isDemoMode()) {
            return Constants.DEMO_USER_ID;
        }
        try {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            return user == null ? null : user.getUid();
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    private FirebaseUser firebaseUserOrNull() {
        try {
            return FirebaseAuth.getInstance().getCurrentUser();
        } catch (Exception e) {
            return null;
        }
    }

    public String getEmail() {
        FirebaseUser user = firebaseUserOrNull();
        if (user != null && user.getEmail() != null && !user.getEmail().isEmpty()) {
            return user.getEmail();
        }
        if (isDemoMode()) {
            return prefs.getString(Constants.KEY_DEMO_EMAIL, Constants.DEMO_EMAIL);
        }
        return "";
    }

    public String getDisplayName() {
        FirebaseUser user = firebaseUserOrNull();
        if (user != null && user.getDisplayName() != null && !user.getDisplayName().isEmpty()) {
            return user.getDisplayName();
        }
        if (isDemoMode()) {
            return prefs.getString(Constants.KEY_DEMO_NAME, "Demo user");
        }
        return "";
    }

    public String getPhotoUrl() {
        FirebaseUser user = firebaseUserOrNull();
        if (user != null && user.getPhotoUrl() != null) {
            return user.getPhotoUrl().toString();
        }
        return "";
    }

    /** Clears app-side session state. FirebaseAuth sign-out is done by AuthRepository. */
    public void setDemoDisplayName(String name) {
        prefs.edit().putString(Constants.KEY_DEMO_NAME, name).apply();
    }

    public void exitDemoMode() {
        prefs.edit()
                .remove(Constants.KEY_DEMO_MODE)
                .remove(Constants.KEY_DEMO_EMAIL)
                .remove(Constants.KEY_DEMO_NAME)
                .remove(Constants.KEY_SELECTED_DEVICE)
                .apply();
        selectedDeviceId.setValue(null);
    }

    public void clearSession() {
        prefs.edit()
                .remove(Constants.KEY_DEMO_MODE)
                .remove(Constants.KEY_DEMO_EMAIL)
                .remove(Constants.KEY_DEMO_NAME)
                .remove(Constants.KEY_SELECTED_DEVICE)
                .apply();
        selectedDeviceId.setValue(null);
    }

    // ------------------------------------------------------------------
    // Selected device
    // ------------------------------------------------------------------

    public LiveData<String> getSelectedDeviceLiveData() {
        return selectedDeviceId;
    }

    @Nullable
    public String getSelectedDeviceId() {
        return selectedDeviceId.getValue();
    }

    public void setSelectedDeviceId(@Nullable String deviceId) {
        prefs.edit().putString(Constants.KEY_SELECTED_DEVICE, deviceId).apply();
        selectedDeviceId.setValue(deviceId);
    }

    /** Stores the last time we saw a location, used by the offline banner worker. */
    public void setLastSeen(String deviceId, long timestampMs) {
        if (deviceId == null || timestampMs <= 0) {
            return;
        }
        prefs.edit().putLong(Constants.KEY_LAST_SEEN_PREFIX + deviceId, timestampMs).apply();
    }

    public long getLastSeen(String deviceId) {
        if (deviceId == null) {
            return 0L;
        }
        return prefs.getLong(Constants.KEY_LAST_SEEN_PREFIX + deviceId, 0L);
    }

    // ------------------------------------------------------------------
    // Units / map / theme
    // ------------------------------------------------------------------

    public String getUnits() {
        String v = units.getValue();
        return v == null ? Constants.UNITS_KM : v;
    }

    public LiveData<String> getUnitsLiveData() {
        return units;
    }

    public void setUnits(String value) {
        prefs.edit().putString(Constants.KEY_UNITS, value).apply();
        units.setValue(value);
    }

    public String getMapType() {
        String v = mapType.getValue();
        return v == null ? Constants.MAP_NORMAL : v;
    }

    public LiveData<String> getMapTypeLiveData() {
        return mapType;
    }

    public void setMapType(String value) {
        prefs.edit().putString(Constants.KEY_MAP_TYPE, value).apply();
        mapType.setValue(value);
    }

    public String getTheme() {
        return prefs.getString(Constants.KEY_THEME, Constants.THEME_SYSTEM);
    }

    public void setTheme(String value) {
        prefs.edit().putString(Constants.KEY_THEME, value).apply();
        applyTheme();
    }

    /** Applies the saved light/dark preference to the whole app. */
    public void applyTheme() {
        switch (getTheme()) {
            case Constants.THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case Constants.THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }

    // ------------------------------------------------------------------
    // Last selected bottom navigation tab (used after rotation/recreate)
    // ------------------------------------------------------------------

    public int getLastTab() {
        return prefs.getInt(Constants.KEY_LAST_TAB, 0);
    }

    public void setLastTab(int itemId) {
        prefs.edit().putInt(Constants.KEY_LAST_TAB, itemId).apply();
    }

    // ------------------------------------------------------------------
    // Notification preferences
    // ------------------------------------------------------------------

    public boolean isNotificationsMasterEnabled() {
        return prefs.getBoolean(Constants.KEY_NOTIF_MASTER, true);
    }

    public void setNotificationsMasterEnabled(boolean enabled) {
        prefs.edit().putBoolean(Constants.KEY_NOTIF_MASTER, enabled).apply();
    }

    public boolean isGeofenceAlertsEnabled() {
        return prefs.getBoolean(Constants.KEY_NOTIF_GEOFENCE, true);
    }

    public void setGeofenceAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(Constants.KEY_NOTIF_GEOFENCE, enabled).apply();
    }

    public boolean isLowBatteryAlertsEnabled() {
        return prefs.getBoolean(Constants.KEY_NOTIF_BATTERY, true);
    }

    public void setLowBatteryAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(Constants.KEY_NOTIF_BATTERY, enabled).apply();
    }

    public boolean isOfflineAlertsEnabled() {
        return prefs.getBoolean(Constants.KEY_NOTIF_OFFLINE, true);
    }

    public void setOfflineAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(Constants.KEY_NOTIF_OFFLINE, enabled).apply();
    }

    public boolean isChargingAlertsEnabled() {
        return prefs.getBoolean(Constants.KEY_NOTIF_CHARGING, true);
    }

    public void setChargingAlertsEnabled(boolean enabled) {
        prefs.edit().putBoolean(Constants.KEY_NOTIF_CHARGING, enabled).apply();
    }

    /** Maps a database alert type to its notification toggle. */
    public boolean isAlertTypeEnabled(String type) {
        if (!isNotificationsMasterEnabled()) {
            return false;
        }
        if (type == null) {
            return true;
        }
        switch (type) {
            case Constants.ALERT_GEOFENCE_ENTER:
            case Constants.ALERT_GEOFENCE_EXIT:
                return isGeofenceAlertsEnabled();
            case Constants.ALERT_LOW_BATTERY:
                return isLowBatteryAlertsEnabled();
            case Constants.ALERT_OFFLINE:
                return isOfflineAlertsEnabled();
            case Constants.ALERT_CHARGING_STARTED:
            case Constants.ALERT_CHARGING_STOPPED:
                return isChargingAlertsEnabled();
            default:
                return true;
        }
    }

    public boolean isQuietHoursEnabled() {
        return prefs.getBoolean(Constants.KEY_QUIET_ENABLED, false);
    }

    public void setQuietHoursEnabled(boolean enabled) {
        prefs.edit().putBoolean(Constants.KEY_QUIET_ENABLED, enabled).apply();
    }

    public int getQuietStartMinutes() {
        return prefs.getInt(Constants.KEY_QUIET_START, 22 * 60);
    }

    public void setQuietStartMinutes(int minutes) {
        prefs.edit().putInt(Constants.KEY_QUIET_START, minutes).apply();
    }

    public int getQuietEndMinutes() {
        return prefs.getInt(Constants.KEY_QUIET_END, 7 * 60);
    }

    public void setQuietEndMinutes(int minutes) {
        prefs.edit().putInt(Constants.KEY_QUIET_END, minutes).apply();
    }

    /** True when the current local time is inside the quiet-hours window. */
    public boolean isInQuietHoursNow() {
        if (!isQuietHoursEnabled()) {
            return false;
        }
        Calendar c = Calendar.getInstance();
        int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int start = getQuietStartMinutes();
        int end = getQuietEndMinutes();
        if (start == end) {
            return false;
        }
        if (start < end) {
            return now >= start && now < end;
        }
        // Window crosses midnight (for example 22:00 -> 07:00).
        return now >= start || now < end;
    }

    public static String formatMinutesOfDay(int minutes) {
        int hour = (minutes / 60) % 24;
        int minute = minutes % 60;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(c.getTime());
    }
}
