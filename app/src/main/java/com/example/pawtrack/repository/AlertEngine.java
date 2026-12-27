package com.example.pawtrack.repository;

import android.content.Context;

import com.example.pawtrack.R;
import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.GeoUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Local alert evaluation for Demo mode.
 *
 * Cloud mode uses the equivalent rules in the Cloud Function so alerts also
 * arrive when the app is closed. Comparing the previous and the new location
 * is the key: an alert is only created when the pet actually crosses a
 * boundary, crosses below 20% battery, or starts/stops charging.
 */
public final class AlertEngine {

    private AlertEngine() {
        // Utility class.
    }

    public static List<AlertItem> evaluate(Context context,
                                          LocationPayload previous,
                                          LocationPayload current,
                                          List<GeoFence> fences,
                                          String petName,
                                          String deviceId) {
        List<AlertItem> result = new ArrayList<>();
        if (previous == null || current == null) {
            // We need two points to detect a transition. The first point after
            // opening the app only establishes the starting state.
            return result;
        }

        String name = petName == null || petName.isEmpty()
                ? context.getString(R.string.app_name) : petName;
        long timestampMs = current.timestamp > 0
                ? current.timestampMs() : System.currentTimeMillis();

        // ----- Geofences ---------------------------------------------------
        if (fences != null) {
            for (GeoFence fence : fences) {
                if (!fence.active || fence.radius <= 0) {
                    continue;
                }
                boolean wasInside = GeoUtils.isInside(previous.lat, previous.lng, fence);
                boolean isInside = GeoUtils.isInside(current.lat, current.lng, fence);

                if (wasInside && !isInside && fence.notifyOnExit) {
                    String message = context.getString(
                            R.string.alert_geofence_exit_msg, name, fence.name);
                    result.add(new AlertItem(Constants.ALERT_GEOFENCE_EXIT, message,
                            timestampMs, current.lat, current.lng, deviceId, fence.id));
                } else if (!wasInside && isInside && fence.notifyOnEnter) {
                    String message = context.getString(
                            R.string.alert_geofence_enter_msg, name, fence.name);
                    result.add(new AlertItem(Constants.ALERT_GEOFENCE_ENTER, message,
                            timestampMs, current.lat, current.lng, deviceId, fence.id));
                }
            }
        }

        // ----- Low battery -------------------------------------------------
        if (previous.battery > 0 && current.battery > 0
                && previous.battery >= Constants.LOW_BATTERY_THRESHOLD
                && current.battery < Constants.LOW_BATTERY_THRESHOLD) {
            String message = context.getString(
                    R.string.alert_battery_low_msg, name, current.battery);
            result.add(new AlertItem(Constants.ALERT_LOW_BATTERY, message,
                    timestampMs, current.lat, current.lng, deviceId, ""));
        }

        // ----- Charging transitions ---------------------------------------
        if (!previous.charging && current.charging) {
            String message = context.getString(R.string.alert_charging_started_msg, name);
            result.add(new AlertItem(Constants.ALERT_CHARGING_STARTED, message,
                    timestampMs, current.lat, current.lng, deviceId, ""));
        } else if (previous.charging && !current.charging) {
            String message = context.getString(R.string.alert_charging_stopped_msg, name);
            result.add(new AlertItem(Constants.ALERT_CHARGING_STOPPED, message,
                    timestampMs, current.lat, current.lng, deviceId, ""));
        }

        return result;
    }
}
