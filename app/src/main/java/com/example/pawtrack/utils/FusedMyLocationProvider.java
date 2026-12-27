package com.example.pawtrack.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.IMyLocationConsumer;
import org.osmdroid.views.overlay.mylocation.IMyLocationProvider;

import java.util.List;

/**
 * osmdroid location provider backed by the fused (GPS + network + Wi-Fi) location service,
 * like Google Maps. Falls back to osmdroid's LocationManager provider when Play services
 * are unavailable.
 */
public final class FusedMyLocationProvider implements IMyLocationProvider {

    private static final long UPDATE_INTERVAL_MS = 5_000L;
    private static final float MIN_DISTANCE_METERS = 3f;

    private final Context appContext;
    private final FusedLocationProviderClient fusedClient;
    private final LocationManager locationManager;

    private final IMyLocationConsumer fallbackConsumer =
            (location, source) -> deliver(location);

    private GpsMyLocationProvider fallback;
    private IMyLocationConsumer consumer;
    private LocationCallback locationCallback;
    private volatile Location lastKnown;

    public FusedMyLocationProvider(Context context) {
        appContext = context.getApplicationContext();
        fusedClient = LocationServices.getFusedLocationProviderClient(appContext);
        locationManager = (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
    }

    @SuppressLint("MissingPermission")
    @Override
    public boolean startLocationProvider(IMyLocationConsumer myLocationConsumer) {
        consumer = myLocationConsumer;
        lastKnown = bestLastKnown();

        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
                .setMinUpdateDistanceMeters(MIN_DISTANCE_METERS)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location location = result.getLastLocation();
                if (location != null) {
                    deliver(location);
                }
            }
        };

        try {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
                    .addOnFailureListener(e -> enableFallback());
            fusedClient.getLastLocation().addOnSuccessListener(location -> {
                if (location != null) {
                    deliver(location);
                }
            });
            return true;
        } catch (RuntimeException e) {
            return enableFallback();
        }
    }

    @Override
    public void stopLocationProvider() {
        if (locationCallback != null) {
            fusedClient.removeLocationUpdates(locationCallback);
            locationCallback = null;
        }
        if (fallback != null) {
            fallback.stopLocationProvider();
        }
    }

    @Override
    public Location getLastKnownLocation() {
        if (fallback != null) {
            return fallback.getLastKnownLocation();
        }
        Location cached = lastKnown;
        if (cached != null) {
            return cached;
        }
        return bestLastKnown();
    }

    @Override
    public void destroy() {
        stopLocationProvider();
        if (fallback != null) {
            fallback.destroy();
            fallback = null;
        }
        consumer = null;
    }

    private boolean enableFallback() {
        if (fallback == null) {
            fallback = new GpsMyLocationProvider(appContext);
            fallback.setLocationUpdateMinDistance(MIN_DISTANCE_METERS);
        }
        try {
            return fallback.startLocationProvider(fallbackConsumer);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean deliver(Location location) {
        lastKnown = location;
        IMyLocationConsumer c = consumer;
        if (c != null) {
            c.onLocationChanged(location, this);
        }
        return true;
    }

    @SuppressLint("MissingPermission")
    private Location bestLastKnown() {
        Location freshest = null;
        if (locationManager == null) {
            return null;
        }
        try {
            List<String> providers = locationManager.getProviders(true);
            if (providers == null) {
                return null;
            }
            for (String provider : providers) {
                Location candidate = locationManager.getLastKnownLocation(provider);
                if (candidate != null
                        && (freshest == null || candidate.getTime() > freshest.getTime())) {
                    freshest = candidate;
                }
            }
        } catch (SecurityException | IllegalArgumentException e) {
            return null;
        }
        return freshest;
    }
}
