package com.example.pawtrack.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Alert history stored at /users/{uid}/alerts/{id}.
 * Cloud mode receives alerts from the Cloud Function. Demo mode stores locally
 * generated alerts in the same shape.
 */
public class AlertRepository {

    private static final String TAG = "AlertRepository";

    private final Context context;

    public AlertRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public LiveData<List<AlertItem>> observeAlerts() {
        if (SessionManager.get().isDemoMode()) {
            return DemoBackend.get(context).observeAlerts();
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            return new MutableLiveData<>(new ArrayList<>());
        }

        return new LiveData<List<AlertItem>>() {
            private Query query;
            private ValueEventListener listener;

            @Override
            protected void onActive() {
                query = FirebaseDatabase.getInstance()
                        .getReference(Constants.DB_USERS)
                        .child(uid)
                        .child(Constants.DB_ALERTS)
                        .orderByChild("timestamp")
                        .limitToLast(100);
                listener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<AlertItem> alerts = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            alerts.add(AlertItem.fromSnapshot(child));
                        }
                        // Newest first.
                        Collections.sort(alerts, (a, b) -> Long.compare(b.timestamp, a.timestamp));
                        setValue(alerts);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.w(TAG, "Alert listener cancelled: " + error.getMessage());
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
        };
    }

    /** Stores an alert. Notifications are shown separately by NotificationHelper. */
    public void addAlert(AlertItem alert) {
        if (alert == null) {
            return;
        }
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).addAlert(alert);
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            return;
        }
        try {
            DatabaseReference ref = FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_ALERTS)
                    .push();
            alert.id = ref.getKey() == null ? alert.id : ref.getKey();
            ref.setValue(alert.toMap());
        } catch (Exception e) {
            Log.w(TAG, "Could not save alert", e);
        }
    }

    public void clearAll() {
        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(context).clearAlerts();
            return;
        }
        String uid = SessionManager.get().getUserId();
        if (uid == null) {
            return;
        }
        try {
            FirebaseDatabase.getInstance()
                    .getReference(Constants.DB_USERS)
                    .child(uid)
                    .child(Constants.DB_ALERTS)
                    .removeValue();
        } catch (Exception e) {
            Log.w(TAG, "Could not clear alerts", e);
        }
    }
}
