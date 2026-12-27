package com.example.pawtrack.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Safe zones stored at /users/{uid}/geofences/{id}.
 */
public class GeofenceRepository {

    private static final String TAG = "GeofenceRepository";

    private final Context context;

    public GeofenceRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public LiveData<List<GeoFence>> observeGeofences() {
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeFences();
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            return new MutableLiveData<>(new ArrayList<>());
        }

        return new LiveData<List<GeoFence>>() {
            private ValueEventListener listener;
            private DatabaseReference reference;

            @Override
            protected void onActive() {
                reference = FirebaseDatabase.getInstance()
                        .getReference(Constants.DB_USERS)
                        .child(uid)
                        .child(Constants.DB_GEOFENCES);
                listener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<GeoFence> fences = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            fences.add(GeoFence.fromSnapshot(child));
                        }
                        Collections.sort(fences, (a, b) -> Long.compare(a.createdAt, b.createdAt));
                        setValue(fences);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.w(TAG, "Geofence listener cancelled: " + error.getMessage());
                        setValue(new ArrayList<>());
                    }
                };
                reference.addValueEventListener(listener);
            }

            @Override
            protected void onInactive() {
                if (reference != null && listener != null) {
                    reference.removeEventListener(listener);
                }
            }
        };
    }

    public void addGeofence(String name, double lat, double lng, double radius,
                            boolean notifyOnEnter, boolean notifyOnExit,
                            ResultCallback callback) {
        GeoFence fence = new GeoFence("", name, lat, lng, radius);
        fence.notifyOnEnter = notifyOnEnter;
        fence.notifyOnExit = notifyOnExit;

        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).addGeofence(fence);
            callback.onSuccess();
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_GEOFENCES)
                    .push();
            fence.id = ref.getKey() == null ? "" : ref.getKey();
            ref.setValue(fence.toMap()).addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    callback.onSuccess();
                } else {
                    callback.onError(context.getString(R.string.error_save_geofence));
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "Could not add geofence", e);
            callback.onError(context.getString(R.string.error_save_geofence));
        }
    }

    /** Saves changes to an existing safe zone. */
    public void updateGeofence(GeoFence fence, ResultCallback callback) {
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).addGeofence(fence);
            callback.onSuccess();
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        if (fence.id == null || fence.id.isEmpty()) {
            callback.onError(context.getString(R.string.error_save_geofence));
            return;
        }
        FirebaseDatabase.getInstance()
                .getReference(Constants.DB_USERS)
                .child(uid)
                .child(Constants.DB_GEOFENCES)
                .child(fence.id)
                .setValue(fence.toMap())
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        callback.onSuccess();
                    } else {
                        callback.onError(context.getString(R.string.error_save_geofence));
                    }
                });
    }

    public void setActive(GeoFence fence, boolean active, ResultCallback callback) {
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).updateGeofenceActive(fence.id, active);
            callback.onSuccess();
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        FirebaseDatabase.getInstance()
                .getReference(Constants.DB_USERS)
                .child(uid)
                .child(Constants.DB_GEOFENCES)
                .child(fence.id)
                .child("active")
                .setValue(active)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        callback.onSuccess();
                    } else {
                        callback.onError(context.getString(R.string.error_save_geofence));
                    }
                });
    }

    public void delete(GeoFence fence, ResultCallback callback) {
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).deleteGeofence(fence.id);
            callback.onSuccess();
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        FirebaseDatabase.getInstance()
                .getReference(Constants.DB_USERS)
                .child(uid)
                .child(Constants.DB_GEOFENCES)
                .child(fence.id)
                .removeValue()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        callback.onSuccess();
                    } else {
                        callback.onError(context.getString(R.string.error_save_geofence));
                    }
                });
    }
}
