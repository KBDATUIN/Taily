package com.example.pawtrack.model;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;

/**
 * One GPS update from the tracker.
 *
 * Matches the JSON sent by the ESP32-S3:
 * { deviceId, lat, lng, speed, battery, signal, satellites, charging, timestamp }
 *
 * timestamp is a Unix timestamp in SECONDS (as sent by the tracker).
 */
public class LocationPayload {

    public String deviceId = "";
    public double lat;
    public double lng;
    public double speed;          // km/h
    public int battery;           // 0..100
    public int signal;            // CSQ 0..31 from the cellular modem
    public int satellites;
    public boolean charging;
    public long timestamp;        // seconds since epoch

    public LocationPayload() {
        // Required empty constructor for automatic Firebase mapping.
    }

    public boolean hasValidGps() {
        return lat != 0.0 || lng != 0.0;
    }

    /** Unix timestamp in milliseconds (handy for formatting). */
    public long timestampMs() {
        return timestamp * 1000L;
    }

    public static LocationPayload fromSnapshot(@NonNull DataSnapshot snapshot) {
        LocationPayload p = new LocationPayload();
        p.deviceId = stringValue(snapshot.child("deviceId"));
        p.lat = doubleValue(snapshot.child("lat"));
        p.lng = doubleValue(snapshot.child("lng"));
        p.speed = doubleValue(snapshot.child("speed"));
        p.battery = intValue(snapshot.child("battery"));
        p.signal = intValue(snapshot.child("signal"));
        p.satellites = intValue(snapshot.child("satellites"));
        p.charging = booleanValue(snapshot.child("charging"));
        p.timestamp = longValue(snapshot.child("timestamp"));
        return p;
    }

    private static String stringValue(DataSnapshot s) {
        String v = s.getValue(String.class);
        return v == null ? "" : v;
    }

    private static double doubleValue(DataSnapshot s) {
        Long l = s.getValue(Long.class);
        if (l != null) {
            return l.doubleValue();
        }
        Double d = s.getValue(Double.class);
        return d == null ? 0.0 : d;
    }

    private static int intValue(DataSnapshot s) {
        Long l = s.getValue(Long.class);
        if (l != null) {
            return l.intValue();
        }
        Double d = s.getValue(Double.class);
        return d == null ? 0 : d.intValue();
    }

    private static long longValue(DataSnapshot s) {
        Long l = s.getValue(Long.class);
        if (l != null) {
            return l;
        }
        Double d = s.getValue(Double.class);
        return d == null ? 0L : d.longValue();
    }

    private static boolean booleanValue(DataSnapshot s) {
        Boolean b = s.getValue(Boolean.class);
        return b != null && b;
    }
}
