package com.example.pawtrack.utils;

import android.content.Context;

import com.example.pawtrack.R;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.model.LocationPayload;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Location, distance and date helpers.
 * All distances are in meters unless the method name says otherwise.
 */
public final class GeoUtils {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    private GeoUtils() {
        // Utility class.
    }

    /** Great-circle distance between two coordinates, in meters. */
    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    public static boolean isInside(double lat, double lng, GeoFence fence) {
        return distanceMeters(lat, lng, fence.lat, fence.lng) <= fence.radius;
    }

    public static boolean isOnline(LocationPayload payload) {
        if (payload == null || payload.timestamp <= 0) {
            return false;
        }
        long age = System.currentTimeMillis() - payload.timestampMs();
        return age <= Constants.ONLINE_TIMEOUT_MS;
    }

    // ------------------------------------------------------------------
    // Date helpers
    // ------------------------------------------------------------------

    public static long startOfDay(long timeMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(timeMs);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long todayStart() {
        return startOfDay(System.currentTimeMillis());
    }

    public static long addDays(long dayStartMs, int days) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStartMs);
        c.add(Calendar.DAY_OF_YEAR, days);
        return c.getTimeInMillis();
    }

    public static boolean isSameDay(long a, long b) {
        return startOfDay(a) == startOfDay(b);
    }

    public static long endOfDay(long dayStartMs) {
        return addDays(dayStartMs, 1) - 1;
    }

    public static String formatDayTitle(Context context, long dayStartMs) {
        long today = todayStart();
        if (dayStartMs == today) {
            return context.getString(R.string.time_today);
        }
        if (dayStartMs == addDays(today, -1)) {
            return context.getString(R.string.time_yesterday);
        }
        return new SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
                .format(new Date(dayStartMs));
    }

    public static String formatDateTime(long millis) {
        return new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(new Date(millis));
    }

    public static String formatTime(long millis) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(millis));
    }

    public static String formatFullDateTime(long millis) {
        return new SimpleDateFormat("MMM d, yyyy HH:mm:ss", Locale.getDefault()).format(new Date(millis));
    }

    /** Human friendly age such as "just now", "4 min ago", "2 h ago". */
    public static String timeAgo(Context context, long timestampMs) {
        if (timestampMs <= 0) {
            return context.getString(R.string.never);
        }
        long diff = Math.max(0, System.currentTimeMillis() - timestampMs);
        if (diff < 60_000) {
            return context.getString(R.string.time_just_now);
        }
        long minutes = diff / 60_000;
        if (minutes < 60) {
            return context.getString(R.string.time_minutes_ago, (int) minutes);
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return context.getString(R.string.time_hours_ago, (int) hours);
        }
        long days = hours / 24;
        if (days < 7) {
            return context.getString(R.string.time_days_ago, (int) days);
        }
        return formatDateTime(timestampMs);
    }

    public static String lastUpdated(Context context, long timestampMs) {
        if (timestampMs <= 0) {
            return context.getString(R.string.waiting_for_fix);
        }
        long diff = Math.max(0, System.currentTimeMillis() - timestampMs);
        if (diff < 60_000) {
            return context.getString(R.string.last_updated_just_now);
        }
        if (diff < 60 * 60_000L) {
            return context.getString(R.string.last_updated_minutes, (int) (diff / 60_000));
        }
        return context.getString(R.string.last_updated_at, formatDateTime(timestampMs));
    }

    public static String formatDuration(Context context, long millis) {
        long totalMinutes = millis / 60_000;
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        if (hours > 0) {
            return context.getString(R.string.duration_hours_minutes, hours, minutes);
        }
        return context.getString(R.string.duration_minutes, Math.max(1, minutes));
    }

    // ------------------------------------------------------------------
    // Units
    // ------------------------------------------------------------------

    private static boolean useMiles() {
        return Constants.UNITS_MILES.equals(SessionManager.get().getUnits());
    }

    public static String formatDistance(Context context, double meters) {
        if (useMiles()) {
            double miles = meters / 1609.344;
            if (miles < 0.1) {
                return context.getString(R.string.distance_meters, Math.round(meters * 3.28084));
            }
            return context.getString(R.string.distance_miles, formatNumber(miles, 2));
        }
        if (meters < 1000) {
            return context.getString(R.string.distance_meters, Math.round(meters));
        }
        return context.getString(R.string.distance_km, formatNumber(meters / 1000.0, 2));
    }

    public static String formatSpeed(Context context, double kmh) {
        if (useMiles()) {
            return context.getString(R.string.speed_mph, formatNumber(kmh * 0.621371, 1));
        }
        return context.getString(R.string.speed_kmh, formatNumber(kmh, 1));
    }

    public static String formatRadius(Context context, double meters) {
        if (meters < 1000) {
            return context.getString(R.string.radius_m_format, Math.round(meters));
        }
        return context.getString(R.string.radius_km_format, formatNumber(meters / 1000.0, 1));
    }

    public static String formatNumber(double value, int decimals) {
        return String.format(Locale.US, "%." + decimals + "f", value);
    }

    /** Converts the modem CSQ value (0..31) into 0..4 signal bars. */
    public static int signalBars(int csq) {
        if (csq <= 0) {
            return 0;
        }
        return Math.min(4, (int) Math.ceil(csq / 31.0 * 4));
    }

    public static String signalQuality(Context context, int csq) {
        int bars = signalBars(csq);
        switch (bars) {
            case 0:
                return "No signal";
            case 1:
                return "Weak";
            case 2:
                return "Fair";
            case 3:
                return "Good";
            default:
                return "Excellent";
        }
    }

    // ------------------------------------------------------------------
    // Maps intents
    // ------------------------------------------------------------------

    public static String mapsUrl(double lat, double lng) {
        return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lng);
    }

    public static String geoUri(double lat, double lng, String label) {
        String encodedLabel = label == null ? "" : label.replace(" ", "%20");
        return String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                lat, lng, lat, lng, encodedLabel);
    }
}
