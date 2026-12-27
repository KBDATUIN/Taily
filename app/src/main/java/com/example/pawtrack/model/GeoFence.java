package com.example.pawtrack.model;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;

import java.util.HashMap;
import java.util.Map;

/**
 * A circular safe zone.
 * Stored at /users/{uid}/geofences/{id}.
 */
public class GeoFence {

    public String id = "";
    public String name = "";
    public double lat;
    public double lng;
    public double radius;         // meters
    public boolean active = true;
    public boolean notifyOnEnter = true;
    public boolean notifyOnExit = true;
    public long createdAt;

    public GeoFence() {
        // Required empty constructor for Firebase mapping.
    }

    public GeoFence(String id, String name, double lat, double lng, double radius) {
        this.id = id;
        this.name = name;
        this.lat = lat;
        this.lng = lng;
        this.radius = radius;
        this.createdAt = System.currentTimeMillis();
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("name", name);
        map.put("lat", lat);
        map.put("lng", lng);
        map.put("radius", radius);
        map.put("active", active);
        map.put("notifyOnEnter", notifyOnEnter);
        map.put("notifyOnExit", notifyOnExit);
        map.put("createdAt", createdAt);
        return map;
    }

    public static GeoFence fromSnapshot(@NonNull DataSnapshot snapshot) {
        GeoFence f = new GeoFence();
        f.id = snapshot.getKey() == null ? "" : snapshot.getKey();
        String name = snapshot.child("name").getValue(String.class);
        f.name = name == null ? "Zone" : name;
        f.lat = number(snapshot.child("lat"));
        f.lng = number(snapshot.child("lng"));
        f.radius = number(snapshot.child("radius"));
        Boolean active = snapshot.child("active").getValue(Boolean.class);
        f.active = active == null || active;
        Boolean enter = snapshot.child("notifyOnEnter").getValue(Boolean.class);
        f.notifyOnEnter = enter == null || enter;
        Boolean exit = snapshot.child("notifyOnExit").getValue(Boolean.class);
        f.notifyOnExit = exit == null || exit;
        Long created = snapshot.child("createdAt").getValue(Long.class);
        f.createdAt = created == null ? 0L : created;
        return f;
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
