package com.example.pawtrack.repository;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Live locations, history and tracker commands.
 *
 * Firebase layout:
 *   /devices/{deviceId}/live               -> latest payload
 *   /devices/{deviceId}/history/{epochSec} -> payload per update
 *   /devices/{deviceId}/commands           -> findMode / updateInterval
 *   /devices/{deviceId}/info/firmware      -> optional firmware string
 */
public class TrackingRepository {

    private static final String TAG = "TrackingRepository";

    private final Context context;

    public TrackingRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public LiveData<LocationPayload> observeLive(String deviceId) {
        if (TextUtils.isEmpty(deviceId)) {
            return new MutableLiveData<>(null);
        }
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeLive(deviceId);
        }
        return new FirebaseLiveData<LocationPayload>() {
            @Override
            protected Query query() {
                return FirebaseDatabase.getInstance()
                        .getReference(Constants.DB_DEVICES)
                        .child(deviceId)
                        .child(Constants.DB_LIVE);
            }

            @Override
            protected LocationPayload map(DataSnapshot snapshot) {
                return snapshot.exists() ? LocationPayload.fromSnapshot(snapshot) : null;
            }
        };
    }

    /** Trail for the live map: everything recorded today (up to 400 recent points). */
    public LiveData<List<LocationPayload>> observeTrailToday(String deviceId, long dayStartMs) {
        if (TextUtils.isEmpty(deviceId)) {
            return new MutableLiveData<>(new ArrayList<>());
        }
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeTrail(deviceId);
        }
        long startSeconds = dayStartMs / 1000L;
        return new FirebaseHistoryLiveData(deviceId, startSeconds, 0L, 400);
    }

    /** Full route for one day, used by the History screen. */
    public LiveData<List<LocationPayload>> observeHistoryDay(String deviceId,
                                                             long dayStartMs,
                                                             long dayEndMs) {
        if (TextUtils.isEmpty(deviceId)) {
            return new MutableLiveData<>(new ArrayList<>());
        }
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeHistory(deviceId, dayStartMs, dayEndMs);
        }
        return new FirebaseHistoryLiveData(deviceId,
                dayStartMs / 1000L,
                dayEndMs / 1000L,
                1000);
    }

    public LiveData<Integer> observeUpdateInterval(String deviceId) {
        if (TextUtils.isEmpty(deviceId)) {
            return new MutableLiveData<>(Constants.DEFAULT_UPDATE_INTERVAL_SECONDS);
        }
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeUpdateInterval(deviceId);
        }
        return new FirebaseLiveData<Integer>() {
            @Override
            protected Query query() {
                return FirebaseDatabase.getInstance()
                        .getReference(Constants.DB_DEVICES)
                        .child(deviceId)
                        .child(Constants.DB_COMMANDS)
                        .child("updateInterval");
            }

            @Override
            protected Integer map(DataSnapshot snapshot) {
                Long value = snapshot.getValue(Long.class);
                return value == null ? Constants.DEFAULT_UPDATE_INTERVAL_SECONDS : value.intValue();
            }
        };
    }

    public LiveData<String> observeFirmware(String deviceId) {
        if (TextUtils.isEmpty(deviceId)) {
            return new MutableLiveData<>("");
        }
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeFirmware(deviceId);
        }
        return new FirebaseLiveData<String>() {
            @Override
            protected Query query() {
                return FirebaseDatabase.getInstance()
                        .getReference(Constants.DB_DEVICES)
                        .child(deviceId)
                        .child(Constants.DB_INFO)
                        .child(Constants.DB_FIRMWARE);
            }

            @Override
            protected String map(DataSnapshot snapshot) {
                String firmware = snapshot.getValue(String.class);
                return firmware == null ? "" : firmware;
            }
        };
    }

    public void sendFindCommand(String deviceId, boolean active, ResultCallback callback) {
        Map<String, Object> command = new HashMap<>();
        command.put("findMode", active);
        sendCommand(deviceId, command, callback);
    }

    public void sendUpdateInterval(String deviceId, int seconds, ResultCallback callback) {
        Map<String, Object> command = new HashMap<>();
        command.put("updateInterval", seconds);
        sendCommand(deviceId, command, callback);
    }

    public void sendCommand(String deviceId, Map<String, Object> command, ResultCallback callback) {
        if (TextUtils.isEmpty(deviceId)) {
            callback.onError(context.getString(R.string.error_select_device));
            return;
        }
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).sendCommand(deviceId, command);
            callback.onSuccess();
            return;
        }
        if (command.containsKey("findMode")) {
            Object value = command.get("findMode");
            boolean active = Boolean.TRUE.equals(value) || "true".equalsIgnoreCase(String.valueOf(value));
            MqttTrackerRepository.get(context).publishCommand(deviceId, active ? "buzz" : "stop");
        }
        try {
            Map<String, Object> values = new HashMap<>(command);
            values.put("requestedAt", ServerValue.TIMESTAMP);
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_DEVICES)
                    .child(deviceId)
                    .child(Constants.DB_COMMANDS)
                    .updateChildren(values)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful()) {
                            callback.onSuccess();
                        } else {
                            Log.w(TAG, "Command failed", task.getException());
                            callback.onError(context.getString(R.string.command_failed));
                        }
                    });
        } catch (Exception e) {
            Log.w(TAG, "Command failed", e);
            callback.onError(context.getString(R.string.command_failed));
        }
    }

    // ------------------------------------------------------------------
    // Small generic LiveData wrappers around Firebase listeners
    // ------------------------------------------------------------------

    private abstract static class FirebaseLiveData<T> extends LiveData<T> {
        private Query query;
        private ValueEventListener listener;

        protected abstract Query query();

        protected abstract T map(DataSnapshot snapshot);

        @Override
        protected void onActive() {
            query = query();
            listener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    setValue(map(snapshot));
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Log.w("FirebaseLiveData", "Listener cancelled: " + error.getMessage());
                }
            };
            query.addValueEventListener(listener);
        }

        @Override
        protected void onInactive() {
            if (query != null && listener != null) {
                query.removeEventListener(listener);
            }
        }
    }

    private static class FirebaseHistoryLiveData extends LiveData<List<LocationPayload>> {
        private final String deviceId;
        private final long startSeconds;
        private final long endSeconds;       // 0 means "no upper bound"
        private final int limit;
        private Query query;
        private ValueEventListener listener;

        FirebaseHistoryLiveData(String deviceId, long startSeconds, long endSeconds, int limit) {
            this.deviceId = deviceId;
            this.startSeconds = startSeconds;
            this.endSeconds = endSeconds;
            this.limit = limit;
        }

        @Override
        protected void onActive() {
            query = FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_DEVICES)
                    .child(deviceId)
                    .child(Constants.DB_HISTORY)
                    .orderByChild("timestamp")
                    .startAt(startSeconds);
            if (endSeconds > 0) {
                query = query.endAt(endSeconds);
            }
            query = query.limitToLast(limit);

            listener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    List<LocationPayload> points = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) {
                        if (child.hasChild("lat")) {
                            points.add(LocationPayload.fromSnapshot(child));
                        }
                    }
                    Collections.sort(points, Comparator.comparingLong(p -> p.timestamp));
                    setValue(points);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Log.w(TAG, "History listener cancelled: " + error.getMessage());
                    setValue(new ArrayList<>());
                }
            };
            query.addValueEventListener(listener);
        }

        @Override
        protected void onInactive() {
            if (query != null && listener != null) {
                query.removeEventListener(listener);
            }
        }
    }
}
