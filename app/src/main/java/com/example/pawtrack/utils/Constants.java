package com.example.pawtrack.utils;

/**
 * App-wide constant values.
 *
 * Keeping strings such as database paths and preference keys in one place makes
 * it much easier to see how the app talks to Firebase.
 */
public final class Constants {

    private Constants() {
        // Utility class: do not instantiate.
    }

    // ---------------------------------------------------------------------
    // Firebase Realtime Database paths
    // ---------------------------------------------------------------------
    public static final String DB_USERS = "users";
    public static final String DB_DEVICES = "devices";
    public static final String DB_PROFILE = "profile";
    public static final String DB_USER_DEVICES = "devices";
    public static final String DB_GEOFENCES = "geofences";
    public static final String DB_ALERTS = "alerts";
    public static final String DB_FCM_TOKEN = "fcmToken";
    public static final String DB_LIVE = "live";
    public static final String DB_HISTORY = "history";
    public static final String DB_COMMANDS = "commands";
    public static final String DB_INFO = "info";
    public static final String DB_OWNERS = "owners";
    public static final String DB_FIRMWARE = "firmware";

    // ---------------------------------------------------------------------
    // SharedPreferences
    // ---------------------------------------------------------------------
    public static final String PREFS_NAME = "pawtrack_prefs";

    public static final String KEY_DEMO_MODE = "demo_mode";
    public static final String KEY_DEMO_EMAIL = "demo_email";
    public static final String KEY_DEMO_NAME = "demo_name";
    public static final String KEY_SELECTED_DEVICE = "selected_device";
    public static final String KEY_LAST_TAB = "last_tab";

    public static final String KEY_UNITS = "units";
    public static final String KEY_MAP_TYPE = "map_type";
    public static final String KEY_THEME = "theme";

    public static final String KEY_NOTIF_MASTER = "notif_master";
    public static final String KEY_NOTIF_GEOFENCE = "notif_geofence";
    public static final String KEY_NOTIF_BATTERY = "notif_battery";
    public static final String KEY_NOTIF_OFFLINE = "notif_offline";
    public static final String KEY_NOTIF_CHARGING = "notif_charging";
    public static final String KEY_QUIET_ENABLED = "quiet_enabled";
    public static final String KEY_QUIET_START = "quiet_start_minutes";
    public static final String KEY_QUIET_END = "quiet_end_minutes";

    public static final String KEY_LAST_SEEN_PREFIX = "last_seen_";

    // ---------------------------------------------------------------------
    // Units, map types and themes
    // ---------------------------------------------------------------------
    public static final String UNITS_KM = "km";
    public static final String UNITS_MILES = "mi";

    public static final String MAP_NORMAL = "normal";
    public static final String MAP_SATELLITE = "satellite";
    public static final String MAP_TERRAIN = "terrain";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    // ---------------------------------------------------------------------
    // Alert types (must match the Cloud Function strings)
    // ---------------------------------------------------------------------
    public static final String ALERT_GEOFENCE_EXIT = "geofence_exit";
    public static final String ALERT_GEOFENCE_ENTER = "geofence_enter";
    public static final String ALERT_LOW_BATTERY = "low_battery";
    public static final String ALERT_OFFLINE = "offline";
    public static final String ALERT_CHARGING_STARTED = "charging_started";
    public static final String ALERT_CHARGING_STOPPED = "charging_stopped";

    public static final int LOW_BATTERY_THRESHOLD = 20;

    // ---------------------------------------------------------------------
    // Notifications
    // ---------------------------------------------------------------------
    public static final String CHANNEL_ALERTS = "pawtrack_alerts";
    public static final String CHANNEL_FIND = "pawtrack_find";

    public static final String EXTRA_OPEN_ALERTS = "open_alerts";
    public static final String EXTRA_DEVICE_ID = "device_id";
    public static final String EXTRA_PET_NAME = "pet_name";

    // ---------------------------------------------------------------------
    // Misc
    // ---------------------------------------------------------------------
    public static final int ONLINE_TIMEOUT_MS = 5 * 60 * 1000;
    public static final int DEFAULT_UPDATE_INTERVAL_SECONDS = 60;
    public static final double DEFAULT_LAT = 14.5995;
    public static final double DEFAULT_LNG = 120.9842;
    public static final String DEMO_EMAIL = "demo@pawtrack.app";
    public static final String DEMO_USER_ID = "demo-user";
}
