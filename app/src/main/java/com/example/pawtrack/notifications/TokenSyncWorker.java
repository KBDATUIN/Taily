package com.example.pawtrack.notifications;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.SessionManager;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.concurrent.TimeUnit;

/**
 * Periodic background job that makes sure the FCM token in the database is
 * up to date (tokens can rotate, and onNewToken is not always delivered).
 */
public class TokenSyncWorker extends Worker {

    public TokenSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        SessionManager session = SessionManager.get();
        if (session.isDemoMode()) {
            return Result.success();
        }
        String uid = session.getUserId();
        if (uid == null) {
            return Result.success();
        }
        try {
            String token = Tasks.await(FirebaseMessaging.getInstance().getToken(),
                    20, TimeUnit.SECONDS);
            if (token != null && !token.isEmpty()) {
                Tasks.await(FirebaseDatabase.getInstance()
                                .getReference(Constants.DB_USERS)
                                .child(uid)
                                .child(Constants.DB_FCM_TOKEN)
                                .setValue(token),
                        20, TimeUnit.SECONDS);
            }
            return Result.success();
        } catch (Exception e) {
            // Firebase may not be configured (placeholder google-services.json).
            return Result.retry();
        }
    }
}
