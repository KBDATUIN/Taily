package com.example.pawtrack.model;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;

import java.util.HashMap;
import java.util.Map;

/**
 * Metadata about one pet/tracker pair.
 * Stored at /users/{uid}/devices/{deviceId}.
 */
public class DeviceInfo {

    public String deviceId = "";
    public String name = "";
    /** Realtime Database data-URI/URL or local file path for the pet photo. Empty when none. */
    public String photoUrl = "";
    public long addedAt;

    public DeviceInfo() {
        // Required empty constructor for Firebase mapping.
    }

    public DeviceInfo(String deviceId, String name, String photoUrl, long addedAt) {
        this.deviceId = deviceId;
        this.name = name;
        this.photoUrl = photoUrl == null ? "" : photoUrl;
        this.addedAt = addedAt;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("deviceId", deviceId);
        map.put("name", name);
        map.put("photoUrl", photoUrl);
        map.put("addedAt", addedAt);
        return map;
    }

    public static DeviceInfo fromSnapshot(String deviceId, @NonNull DataSnapshot snapshot) {
        DeviceInfo d = new DeviceInfo();
        d.deviceId = deviceId;
        String name = snapshot.child("name").getValue(String.class);
        d.name = name == null ? deviceId : name;
        String photo = snapshot.child("photoUrl").getValue(String.class);
        d.photoUrl = photo == null ? "" : photo;
        Long added = snapshot.child("addedAt").getValue(Long.class);
        d.addedAt = added == null ? 0L : added;
        return d;
    }
}
