package com.example.pawtrack.repository;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.PhotoUtils;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;
import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reads and writes the user's pets.
 *
 * Firebase layout:
 *   /users/{uid}/devices/{deviceId}        -> name / photoUrl / addedAt
 *   /devices/{deviceId}/owners/{uid}       -> true (used by the Cloud Function)
 */
public class DeviceRepository {

    private static final String TAG = "DeviceRepository";

    private final Context context;
    private final Executor ioExecutor = command -> {
        Thread thread = new Thread(command, "pet-photo-io");
        thread.setDaemon(true);
        thread.start();
    };
    private final Executor mainExecutor;
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());

    public DeviceRepository(Context context) {
        this.context = context.getApplicationContext();
        this.mainExecutor = ContextCompat.getMainExecutor(this.context);
    }

    public LiveData<List<DeviceInfo>> observeDevices() {
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeDevices();
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            return new MutableLiveData<>(new ArrayList<>());
        }

        return new LiveData<List<DeviceInfo>>() {
            private ValueEventListener listener;
            private DatabaseReference reference;

            @Override
            protected void onActive() {
                reference = FirebaseDatabase.getInstance()
                        .getReference(Constants.DB_USERS)
                        .child(uid)
                        .child(Constants.DB_USER_DEVICES);
                listener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<DeviceInfo> devices = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (child.getKey() != null) {
                                devices.add(DeviceInfo.fromSnapshot(child.getKey(), child));
                            }
                        }
                        Collections.sort(devices, (a, b) -> Long.compare(a.addedAt, b.addedAt));
                        setValue(devices);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.w(TAG, "Devices listener cancelled: " + error.getMessage());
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

    /**
     * Adds a pet. The photo is stored in the Realtime Database as a compressed data URI
     * in cloud mode, and copied to app-private storage in demo mode.
     */
    public void addDevice(String petName, String deviceId, Uri photoUri, ResultCallback callback) {
        String cleanId = deviceId == null ? "" : deviceId.trim();
        String cleanName = petName == null ? "" : petName.trim();
        if (TextUtils.isEmpty(cleanId)) {
            callback.onError(context.getString(R.string.error_device_id));
            return;
        }
        if (TextUtils.isEmpty(cleanName)) {
            callback.onError(context.getString(R.string.error_pet_name));
            return;
        }

        if (SessionManager.get().isDemoMode()) {
            if (photoUri == null) {
                finishDemoAdd(cleanId, cleanName, "", callback);
                return;
            }
            ioExecutor.execute(() -> {
                String localPhoto = PhotoUtils.createScaledJpeg(context, photoUri,
                        "pet_" + cleanId + ".jpg");
                mainExecutor.execute(() ->
                        finishDemoAdd(cleanId, cleanName, localPhoto, callback));
            });
            return;
        }

        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }

        long addedAt = System.currentTimeMillis();
        DeviceInfo noPhotoInfo = new DeviceInfo(cleanId, cleanName, "", addedAt);

        if (photoUri == null) {
            saveDeviceMetadata(uid, noPhotoInfo, callback);
            return;
        }

        // No Cloud Storage needed: the photo is compressed and stored in the
        // Realtime Database as a data URI, inside the same record as the pet.
        // The photo is processed first so a failure is visible instead of silently lost.
        ioExecutor.execute(() -> {
            String dataUri = PhotoUtils.readScaledDataUri(context, photoUri);
            if (dataUri == null) {
                Log.w(TAG, "Could not read the chosen photo");
                notifySavedWithoutPhoto(uid, noPhotoInfo, callback);
                return;
            }
            saveDeviceMetadata(uid, new DeviceInfo(cleanId, cleanName, dataUri, addedAt), callback);
        });
    }

    /** Saves the pet without a photo and reports why the photo could not be stored. */
    private void notifySavedWithoutPhoto(String uid, DeviceInfo info,
                                         ResultCallback callback) {
        saveDeviceMetadata(uid, info, new ResultCallback() {
            @Override
            public void onSuccess() {
                callback.onError(context.getString(R.string.error_photo_upload));
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    public void updateDeviceName(String deviceId, String name, ResultCallback callback) {
        String cleanId = deviceId == null ? "" : deviceId.trim();
        String cleanName = name == null ? "" : name.trim();
        if (TextUtils.isEmpty(cleanId)) {
            callback.onError(context.getString(R.string.error_device_id));
            return;
        }
        if (TextUtils.isEmpty(cleanName) || cleanName.length() > 60) {
            callback.onError(context.getString(R.string.error_pet_name));
            return;
        }

        if (SessionManager.get().isDemoMode()) {
            if (!DemoBackend.get(context).updateDeviceName(cleanId, cleanName)) {
                callback.onError(context.getString(R.string.error_device_id));
                return;
            }
            callback.onSuccess();
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        try {
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_USER_DEVICES)
                    .child(cleanId)
                    .child("name")
                    .setValue(cleanName)
                    .addOnCompleteListener(task -> mainExecutor.execute(() -> {
                        if (task.isSuccessful()) {
                            callback.onSuccess();
                        } else {
                            Log.w(TAG, "Could not rename pet", task.getException());
                            callback.onError(context.getString(R.string.error_save_device));
                        }
                    }));
        } catch (Exception e) {
            Log.w(TAG, "Could not rename pet", e);
            callback.onError(context.getString(R.string.error_save_device));
        }
    }

    public void updateDevicePhoto(String deviceId, Uri photoUri, ResultCallback callback) {
        String cleanId = deviceId == null ? "" : deviceId.trim();
        if (TextUtils.isEmpty(cleanId)) {
            callback.onError(context.getString(R.string.error_device_id));
            return;
        }
        if (photoUri == null) {
            callback.onError(context.getString(R.string.error_photo_required));
            return;
        }

        if (SessionManager.get().isDemoMode()) {
            ioExecutor.execute(() -> {
                String localPhoto = PhotoUtils.createScaledJpeg(context, photoUri,
                        "pet_" + cleanId + ".jpg");
                mainExecutor.execute(() -> {
                    if (TextUtils.isEmpty(localPhoto)) {
                        callback.onError(context.getString(R.string.error_photo_update));
                        return;
                    }
                    DemoBackend.get(context).updateDevicePhoto(cleanId, localPhoto);
                    callback.onSuccess();
                });
            });
            return;
        }

        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }
        ioExecutor.execute(() -> {
            String dataUri = PhotoUtils.readScaledDataUri(context, photoUri);
            if (dataUri == null) {
                Log.w(TAG, "Could not read the chosen photo");
                mainExecutor.execute(() ->
                        callback.onError(context.getString(R.string.error_photo_upload)));
                return;
            }
            updatePhotoUrl(uid, cleanId, dataUri, callback);
        });
    }

    private void updatePhotoUrl(String uid, String deviceId, String photoUrl,
                                ResultCallback callback) {
        try {
            Map<String, Object> update = new HashMap<>();
            update.put("photoUrl", photoUrl);
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_USER_DEVICES)
                    .child(deviceId)
                    .updateChildren(update)
                    .addOnCompleteListener(task -> mainExecutor.execute(() -> {
                        if (task.isSuccessful()) {
                            callback.onSuccess();
                        } else {
                            callback.onError(context.getString(R.string.error_photo_update));
                        }
                    }));
        } catch (Exception e) {
            mainExecutor.execute(() -> callback.onError(context.getString(R.string.error_photo_update)));
        }
    }

    private void finishDemoAdd(String deviceId, String name, String photoPath,
                               ResultCallback callback) {
        DeviceInfo info = new DeviceInfo(deviceId, name, photoPath, System.currentTimeMillis());
        DemoBackend.get(context).addDevice(info);
        SessionManager.get().setSelectedDeviceId(deviceId);
        callback.onSuccess();
    }

    private void saveDeviceMetadata(String uid, DeviceInfo info, ResultCallback callback) {
        try {
            DatabaseReference userDeviceRef = FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_USER_DEVICES)
                    .child(info.deviceId);

            AtomicBoolean finished = new AtomicBoolean(false);
            Runnable[] timedOut = new Runnable[1];
            timedOut[0] = () -> completeDeviceSave(finished, false, null, timedOut[0],
                    uid, info, callback);
            timeoutHandler.postDelayed(timedOut[0], 2_000L);
            userDeviceRef.setValue(info.toMap())
                    .addOnCompleteListener(task -> mainExecutor.execute(() ->
                            completeDeviceSave(finished, true, task, timedOut[0], uid, info, callback)));
        } catch (Exception e) {
            Log.w(TAG, "Could not save pet", e);
            callback.onError(context.getString(R.string.error_save_device));
        }
    }

    private void completeDeviceSave(AtomicBoolean finished, boolean completed,
                                    @Nullable Task<Void> task, Runnable timeout,
                                    String uid, DeviceInfo info, ResultCallback callback) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        timeoutHandler.removeCallbacks(timeout);
        if (!completed || task == null || !task.isSuccessful()) {
            Exception failure = task == null ? null : task.getException();
            Log.w(TAG, "Saving device failed", failure);
            callback.onError(databaseErrorMessage(failure, completed));
            return;
        }

        SessionManager.get().setSelectedDeviceId(info.deviceId);
        // Owner index lets the Cloud Function find this user's FCM token.
        FirebaseDatabase.getInstance()
                .getReference(Constants.DB_DEVICES)
                .child(info.deviceId)
                .child(Constants.DB_OWNERS)
                .child(uid)
                .setValue(true)
                .addOnFailureListener(e -> Log.w(TAG, "Could not write owner index", e));
        callback.onSuccess();
    }

    private String databaseErrorMessage(@Nullable Exception failure, boolean completed) {
        if (!completed) {
            return context.getString(R.string.error_firebase_timeout);
        }
        String message = failure == null || failure.getMessage() == null
                ? "" : failure.getMessage();
        String normalized = message.toLowerCase(java.util.Locale.ROOT);
        if (normalized.contains("permission denied") || normalized.contains("permission_denied")
                || normalized.contains("denied")) {
            return context.getString(R.string.error_firebase_permission);
        }
        if (normalized.contains("different region") || normalized.contains("database url")
                || normalized.contains("unable to connect") || normalized.contains("couldn't")
                || normalized.contains("firebasedatabase.app")) {
            return context.getString(R.string.error_firebase_timeout);
        }
        return context.getString(R.string.error_save_device);
    }

    public void removeDevice(String deviceId, ResultCallback callback) {
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).removeDevice(deviceId);
            if (deviceId.equals(SessionManager.get().getSelectedDeviceId())) {
                SessionManager.get().setSelectedDeviceId(null);
            }
            callback.onSuccess();
            return;
        }

        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            callback.onError(context.getString(R.string.error_auth_generic));
            return;
        }

        FirebaseDatabase db = FirebaseDatabase.getInstance();
        db.getReference(Constants.DB_USERS)
                .child(uid)
                .child(Constants.DB_USER_DEVICES)
                .child(deviceId)
                .removeValue()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(context.getString(R.string.error_delete_device));
                        return;
                    }
                    // Remove this user from the device owner list. Device data stays.
                    try {
                        db.getReference(Constants.DB_DEVICES)
                                .child(deviceId)
                                .child(Constants.DB_OWNERS)
                                .child(uid)
                                .removeValue();
                    } catch (Exception ignored) {
                    }
                    if (deviceId.equals(SessionManager.get().getSelectedDeviceId())) {
                        SessionManager.get().setSelectedDeviceId(null);
                    }
                    callback.onSuccess();
                });
    }
}
