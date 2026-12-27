package com.example.pawtrack;

import android.app.Application;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.example.pawtrack.notifications.TokenSyncWorker;
import com.example.pawtrack.repository.DemoBackend;
import com.example.pawtrack.utils.NotificationHelper;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.FirebaseApp;
import com.google.firebase.database.FirebaseDatabase;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;

import java.io.File;
import java.util.concurrent.TimeUnit;

/**
 * Application class: initializes Firebase, map caching, notifications and the
 * demo simulator before any screen is created.
 */
public class PawTrackApp extends Application {

    private static final String TAG = "PawTrackApp";

    @Override
    public void onCreate() {
        super.onCreate();

        SessionManager.init(this);
        SessionManager.get().applyTheme();

        // Firebase is configured by app/google-services.json + the Gradle plugin.
        try {
            FirebaseApp.initializeApp(this);
        } catch (Exception e) {
            Log.e(TAG, "Firebase initialization failed. Is google-services.json valid?", e);
        }

        // Keep a cache so the last known pet position is visible offline.
        try {
            FirebaseDatabase.getInstance().setPersistenceEnabled(true);
        } catch (Exception e) {
            // Already enabled (for example after a process restart) - safe to ignore.
            Log.d(TAG, "Realtime Database persistence already enabled");
        }

        initOsmdroid();
        NotificationHelper.createChannels(this);
        scheduleTokenSync();

        if (SessionManager.get().isDemoMode()) {
            DemoBackend.get(this).start();
        }
    }

    private void initOsmdroid() {
        // Storing tiles in app-private cache avoids storage permissions.
        try {
            IConfigurationProvider osm = Configuration.getInstance();
            osm.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE));
            osm.setUserAgentValue(BuildConfig.APPLICATION_ID + "/" + BuildConfig.VERSION_NAME);
            File mapCache = new File(getCacheDir(), "osmdroid");
            osm.setOsmdroidBasePath(mapCache);
            osm.setOsmdroidTileCache(new File(mapCache, "tiles"));
        } catch (Exception e) {
            Log.w(TAG, "Could not initialize osmdroid", e);
        }
    }

    private void scheduleTokenSync() {
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();
            PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                    TokenSyncWorker.class, 1, TimeUnit.DAYS)
                    .setConstraints(constraints)
                    .build();
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                    "pawtrack_token_sync",
                    ExistingPeriodicWorkPolicy.KEEP,
                    request);
        } catch (Exception e) {
            Log.w(TAG, "Could not schedule token sync", e);
        }
    }

    @NonNull
    public static PawTrackApp from(@NonNull android.content.Context context) {
        return (PawTrackApp) context.getApplicationContext();
    }
}
