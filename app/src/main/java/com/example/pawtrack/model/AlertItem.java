package com.example.pawtrack.model;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;

import java.util.HashMap;
import java.util.Map;

/**
 * One entry in the alert history.
 * Stored at /users/{uid}/alerts/{id}.
 *
 * Cloud mode alerts are written by the Cloud Function. Demo mode generates
 * equivalent alerts locally.
 */
public class AlertItem {

    public String id = "";
    public String type = "";
    public String message = "";
    public long timestamp;        // milliseconds since epoch
    public double lat;
    public double lng;
    public String deviceId = "";
    public String geofenceId = "";

    public AlertItem() {
        // Required empty constructor for Firebase mapping.
    }

    public AlertItem(String type, String message, long timestamp,
                     double lat, double lng, String deviceId, String geofenceId) {
        this.type = type;
        this.message = message;
        this.timestamp = timestamp;
        this.lat = lat;
        this.lng = lng;
        this.deviceId = deviceId == null ? "" : deviceId;
        this.geofenceId = geofenceId == null ? "" : geofenceId;
    }

    public boolean hasLocation() {
        return lat != 0.0 || lng != 0.0;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("type", type);
        map.put("message", message);
        map.put("timestamp", timestamp);
        map.put("lat", lat);
        map.put("lng", lng);
        map.put("deviceId", deviceId);
        map.put("geofenceId", geofenceId);
        return map;
    }

    public static AlertItem fromSnapshot(@NonNull DataSnapshot snapshot) {
        AlertItem a = new AlertItem();
        a.id = snapshot.getKey() == null ? "" : snapshot.getKey();
        String type = snapshot.child("type").getValue(String.class);
        a.type = type == null ? "" : type;
        String message = snapshot.child("message").getValue(String.class);
        a.message = message == null ? "" : message;
        Long ts = snapshot.child("timestamp").getValue(Long.class);
        a.timestamp = ts == null ? 0L : ts;
        a.lat = number(snapshot.child("lat"));
        a.lng = number(snapshot.child("lng"));
        String deviceId = snapshot.child("deviceId").getValue(String.class);
        a.deviceId = deviceId == null ? "" : deviceId;
        String fenceId = snapshot.child("geofenceId").getValue(String.class);
        a.geofenceId = fenceId == null ? "" : fenceId;
        return a;
    }

    /** Builds an alert from an FCM data payload (all values are strings in FCM). */
    public static AlertItem fromFcmData(@NonNull Map<String, String> data) {
        AlertItem a = new AlertItem();
        a.id = value(data, "alertId");
        a.type = value(data, "type");
        a.message = value(data, "message");
        a.timestamp = parseLong(value(data, "timestamp"), System.currentTimeMillis());
        a.lat = parseDouble(value(data, "lat"));
        a.lng = parseDouble(value(data, "lng"));
        a.deviceId = value(data, "deviceId");
        a.geofenceId = value(data, "geofenceId");
        if (a.id.isEmpty()) {
            a.id = String.valueOf(System.currentTimeMillis());
        }
        return a;
    }

    private static String value(Map<String, String> data, String key) {
        String v = data.get(key);
        return v == null ? "" : v;
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private static double number(DataSnapshot snapshot) {
        Long l = snapshot.getValue(Long.class);
        if (l != null) {
            return l.doubleValue();
        }
        Double d = snapshot.getValue(Double.class);
        return d == null ? 0.0 : d;
    }
}
