package com.example.pawtrack.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.pawtrack.R;
import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.NotificationHelper;
import com.example.pawtrack.utils.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * In-memory fake tracker used by Demo mode.
 *
 * A handler produces a new GPS fix every 4 seconds for each demo pet, moving it
 * around a small park. Battery drains, charging starts automatically below 20%,
 * and AlertEngine evaluates geofence/battery transitions locally. This makes
 * the whole app testable without Firebase or hardware.
 */
public final class DemoBackend {

    private static final long TICK_MS = 4000L;
    private static DemoBackend instance;

    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Map<String, DemoDevice> devices = new LinkedHashMap<>();
    private final MutableLiveData<List<DeviceInfo>> devicesLive = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<GeoFence>> fencesLive = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<AlertItem>> alertsLive = new MutableLiveData<>(new ArrayList<>());

    private boolean running;
    private int nextDeviceOffset;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            try {
                for (DemoDevice device : new ArrayList<>(devices.values())) {
                    generateNextPoint(device);
                }
            } catch (Exception ignored) {
                // The demo simulation must never crash the app.
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    private DemoBackend(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static synchronized DemoBackend get(Context context) {
        if (instance == null) {
            instance = new DemoBackend(context);
        }
        return instance;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    public synchronized void start() {
        if (running) {
            return;
        }
        if (devices.isEmpty()) {
            seedData();
        }
        running = true;
        handler.post(ticker);
    }

    /** Called on logout so demo alerts do not continue in the background. */
    public synchronized void stopAndReset() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        devices.clear();
        devicesLive.setValue(new ArrayList<>());
        fencesLive.setValue(new ArrayList<>());
        alertsLive.setValue(new ArrayList<>());
        nextDeviceOffset = 0;
    }

    private void seedData() {
        nextDeviceOffset = 0;

        DemoDevice bella = createDevice("PET001", "Bella", "");
        publishDevices();

        double baseLat = bella.baseLat;
        double baseLng = bella.baseLng;

        GeoFence home = new GeoFence("zone-home", "Home", baseLat, baseLng, 70);
        home.notifyOnEnter = true;
        home.notifyOnExit = true;

        GeoFence park = new GeoFence("zone-park", "Park", baseLat + 0.0012, baseLng, 95);
        park.notifyOnEnter = false;
        park.notifyOnExit = true;
        publishFences(new ArrayList<>(java.util.Arrays.asList(home, park)));

        List<AlertItem> seeded = new ArrayList<>();
        seeded.add(new AlertItem(Constants.ALERT_GEOFENCE_EXIT,
                appContext.getString(R.string.alert_geofence_exit_msg, "Bella", "Home"),
                System.currentTimeMillis() - 25 * 60_000L,
                baseLat + 0.0009, baseLng, "PET001", "zone-home"));
        seeded.add(new AlertItem(Constants.ALERT_LOW_BATTERY,
                appContext.getString(R.string.alert_battery_low_msg, "Bella", 18),
                System.currentTimeMillis() - 2 * 60 * 60_000L,
                baseLat, baseLng + 0.0008, "PET001", ""));
        alertsLive.setValue(seeded);
    }

    // ------------------------------------------------------------------
    // Devices
    // ------------------------------------------------------------------

    private DemoDevice createDevice(String deviceId, String name, String photoUrl) {
        int index = nextDeviceOffset++;
        DemoDevice d = new DemoDevice();
        d.index = index;
        d.deviceId = deviceId;
        d.petName = name;
        d.baseLat = Constants.DEFAULT_LAT + index * 0.011;
        d.baseLng = Constants.DEFAULT_LNG + index * 0.009;
        d.tick = 100 + index * 23;
        d.batteryInternal = 34.0 - index * 4.0;
        d.commands.put("updateInterval", Constants.DEFAULT_UPDATE_INTERVAL_SECONDS);
        d.commands.put("findMode", false);
        d.info = new DeviceInfo(deviceId, name, photoUrl, System.currentTimeMillis());
        d.live = new MutableLiveData<>();
        d.trail = new MutableLiveData<>(new ArrayList<>());
        d.intervalLive = new MutableLiveData<>(Constants.DEFAULT_UPDATE_INTERVAL_SECONDS);
        d.firmwareLive = new MutableLiveData<>("pawtrack-demo-1.2.0");
        devices.put(deviceId, d);
        seedRecentTrail(d);
        generateNextPoint(d);
        return d;
    }

    public LiveData<List<DeviceInfo>> observeDevices() {
        return devicesLive;
    }

    public LiveData<List<GeoFence>> observeFences() {
        return fencesLive;
    }

    public LiveData<List<AlertItem>> observeAlerts() {
        return alertsLive;
    }

    public LiveData<LocationPayload> observeLive(String deviceId) {
        DemoDevice d = devices.get(deviceId);
        if (d != null) {
            return d.live;
        }
        return new MutableLiveData<>(null);
    }

    public LiveData<List<LocationPayload>> observeTrail(String deviceId) {
        DemoDevice d = devices.get(deviceId);
        if (d != null) {
            return d.trail;
        }
        return new MutableLiveData<>(new ArrayList<>());
    }

    public LiveData<Integer> observeUpdateInterval(String deviceId) {
        DemoDevice d = devices.get(deviceId);
        if (d != null) {
            return d.intervalLive;
        }
        return new MutableLiveData<>(Constants.DEFAULT_UPDATE_INTERVAL_SECONDS);
    }

    public LiveData<String> observeFirmware(String deviceId) {
        DemoDevice d = devices.get(deviceId);
        if (d != null) {
            return d.firmwareLive;
        }
        return new MutableLiveData<>("Unknown");
    }

    public LiveData<List<LocationPayload>> observeHistory(String deviceId,
                                                          long dayStartMs,
                                                          long dayEndMs) {
        DemoDevice d = devices.get(deviceId);
        if (d == null) {
            return new MutableLiveData<>(new ArrayList<>());
        }
        if (GeoUtils.startOfDay(System.currentTimeMillis()) == dayStartMs) {
            return Transformations.map(d.trail, points -> filterRange(points, dayStartMs, dayEndMs));
        }
        if (dayStartMs > System.currentTimeMillis()) {
            return new MutableLiveData<>(new ArrayList<>());
        }
        return new MutableLiveData<>(generatePastDay(d, dayStartMs, dayEndMs));
    }

    public String getPetName(String deviceId) {
        DemoDevice d = devices.get(deviceId);
        return d == null ? "Your pet" : d.petName;
    }

    public void addDevice(DeviceInfo info) {
        DemoDevice existing = devices.get(info.deviceId);
        if (existing != null) {
            existing.petName = info.name;
            existing.info = info;
            publishDevices();
            return;
        }
        createDevice(info.deviceId, info.name, info.photoUrl);
        publishDevices();
    }

    public void removeDevice(String deviceId) {
        devices.remove(deviceId);
        publishDevices();
    }

    public boolean updateDeviceName(String deviceId, String name) {
        DemoDevice device = devices.get(deviceId);
        if (device == null || device.info == null) {
            return false;
        }
        device.petName = name;
        device.info = new DeviceInfo(deviceId, name, device.info.photoUrl,
                device.info.addedAt);
        publishDevices();
        return true;
    }

    public boolean updateDevicePhoto(String deviceId, String photoUrl) {
        DemoDevice device = devices.get(deviceId);
        if (device == null || device.info == null) {
            return false;
        }
        device.info = new DeviceInfo(deviceId, device.info.name, photoUrl,
                device.info.addedAt);
        publishDevices();
        return true;
    }

    // ------------------------------------------------------------------
    // Geofences / alerts
    // ------------------------------------------------------------------

    public void addGeofence(GeoFence fence) {
        if (fence.id == null || fence.id.isEmpty()) {
            fence.id = UUID.randomUUID().toString().substring(0, 8);
        }
        List<GeoFence> list = new ArrayList<>(currentFences());
        list.removeIf(f -> f.id.equals(fence.id));
        list.add(fence);
        publishFences(list);
    }

    public void updateGeofenceActive(String id, boolean active) {
        List<GeoFence> list = new ArrayList<>(currentFences());
        for (GeoFence f : list) {
            if (f.id.equals(id)) {
                f.active = active;
            }
        }
        publishFences(list);
    }

    public void deleteGeofence(String id) {
        List<GeoFence> list = new ArrayList<>(currentFences());
        list.removeIf(f -> f.id.equals(id));
        publishFences(list);
    }

    public void addAlert(AlertItem alert) {
        List<AlertItem> list = new ArrayList<>(currentAlerts());
        list.add(0, alert);
        if (list.size() > 100) {
            list = new ArrayList<>(list.subList(0, 100));
        }
        alertsLive.setValue(list);
    }

    public void clearAlerts() {
        alertsLive.setValue(new ArrayList<>());
    }

    private List<GeoFence> currentFences() {
        List<GeoFence> list = fencesLive.getValue();
        return list == null ? new ArrayList<>() : list;
    }

    private List<AlertItem> currentAlerts() {
        List<AlertItem> list = alertsLive.getValue();
        return list == null ? new ArrayList<>() : list;
    }

    private void publishFences(List<GeoFence> list) {
        fencesLive.setValue(list);
    }

    private void publishDevices() {
        List<DeviceInfo> list = new ArrayList<>();
        for (DemoDevice d : devices.values()) {
            list.add(d.info);
        }
        devicesLive.setValue(list);
    }

    // ------------------------------------------------------------------
    // Commands
    // ------------------------------------------------------------------

    public void sendCommand(String deviceId, Map<String, Object> command) {
        DemoDevice d = devices.get(deviceId);
        if (d == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : command.entrySet()) {
            d.commands.put(entry.getKey(), entry.getValue());
        }
        Object interval = command.get("updateInterval");
        if (interval instanceof Number) {
            d.intervalLive.setValue(((Number) interval).intValue());
        }
        Object find = command.get("findMode");
        if (find instanceof Boolean && (Boolean) find) {
            handler.postDelayed(() ->
                    NotificationHelper.postFindConfirmation(appContext, d.petName), 900);
        }
    }

    // ------------------------------------------------------------------
    // Simulation internals
    // ------------------------------------------------------------------

    private void generateNextPoint(DemoDevice d) {
        long now = System.currentTimeMillis();
        d.tick++;
        LocationPayload p = positionForTick(d, d.tick, now / 1000L);

        if (d.lastPoint != null) {
            double meters = GeoUtils.distanceMeters(
                    d.lastPoint.lat, d.lastPoint.lng, p.lat, p.lng);
            p.speed = (meters / (TICK_MS / 1000.0)) * 3.6;
        } else {
            p.speed = 0.0;
        }

        if (d.charging) {
            d.batteryInternal += 0.8;
            if (d.batteryInternal >= 95) {
                d.batteryInternal = 95;
                d.charging = false;
            }
        } else {
            d.batteryInternal -= 0.2;
            if (d.batteryInternal <= 19) {
                d.charging = true;
            }
        }
        p.battery = (int) Math.max(0, Math.min(100, Math.round(d.batteryInternal)));
        p.charging = d.charging;
        p.satellites = 7 + (int) (Math.abs(Math.sin(d.tick * 0.11)) * 7);
        p.signal = 12 + (int) (Math.abs(Math.cos(d.tick * 0.07)) * 17);

        if (!d.todayPoints.isEmpty()) {
            long lastMs = d.todayPoints.get(d.todayPoints.size() - 1).timestampMs();
            if (!GeoUtils.isSameDay(lastMs, now)) {
                d.todayPoints.clear();
            }
        }
        d.todayPoints.add(p);
        if (d.todayPoints.size() > 800) {
            d.todayPoints.remove(0);
        }

        // Evaluate alerts using the previous point, exactly like production.
        List<AlertItem> generated = AlertEngine.evaluate(appContext,
                d.lastPoint, p, currentFences(), d.petName, d.deviceId);
        for (AlertItem alert : generated) {
            addAlert(alert);
            NotificationHelper.postAlert(appContext, alert);
        }

        d.lastPoint = p;
        d.live.setValue(p);
        d.trail.setValue(new ArrayList<>(d.todayPoints));
        SessionManager.get().setLastSeen(d.deviceId, p.timestampMs());
    }

    /**
     * Parametric "walking pet" path. The amplitudes are tuned so the pet
     * regularly crosses in and out of the seeded safe zones.
     */
    private LocationPayload positionForTick(DemoDevice d, int tick, long timeSeconds) {
        double t = tick * 0.018 + d.index * 1.7;
        LocationPayload p = new LocationPayload();
        p.deviceId = d.deviceId;
        p.lat = d.baseLat + 0.00075 * Math.sin(t) + 0.00018 * Math.cos(2.7 * t);
        p.lng = d.baseLng + 0.00085 * Math.cos(0.85 * t) + 0.00015 * Math.sin(1.9 * t);
        p.timestamp = timeSeconds;
        return p;
    }

    /** Fills today's history with the last ~3 hours so the History screen is useful immediately. */
    private void seedRecentTrail(DemoDevice d) {
        long now = System.currentTimeMillis();
        int seedTicks = 180;
        long stepMs = 60_000L;
        int startTick = d.tick - seedTicks * (int) (stepMs / TICK_MS);
        List<LocationPayload> points = new ArrayList<>();
        LocationPayload previous = null;
        double simulatedBattery = Math.min(100, d.batteryInternal + 12);
        for (int i = 0; i < seedTicks; i++) {
            int tick = startTick + i * (int) (stepMs / TICK_MS);
            long time = now - (seedTicks - i) * stepMs;
            LocationPayload p = positionForTick(d, tick, time / 1000L);
            if (previous != null) {
                double meters = GeoUtils.distanceMeters(
                        previous.lat, previous.lng, p.lat, p.lng);
                p.speed = (meters / (stepMs / 1000.0)) * 3.6;
            }
            simulatedBattery = Math.max(21, simulatedBattery - 0.03);
            p.battery = (int) Math.round(simulatedBattery);
            p.charging = false;
            p.satellites = 8;
            p.signal = 20;
            points.add(p);
            previous = p;
        }
        d.todayPoints.addAll(points);
    }

    /** Builds a believable route for a date in the past (no real points exist in demo mode). */
    private List<LocationPayload> generatePastDay(DemoDevice d, long dayStartMs, long dayEndMs) {
        List<LocationPayload> result = new ArrayList<>();
        long start = dayStartMs + 8 * 60 * 60_000L;
        long end = dayStartMs + 18 * 60 * 60_000L;
        if (end > dayEndMs) {
            end = dayEndMs;
        }
        if (start >= end) {
            return result;
        }
        Random random = new Random(dayStartMs / 86_400_000L * 31 + d.index);
        int count = 140;
        LocationPayload previous = null;
        for (int i = 0; i < count; i++) {
            double progress = i / (double) (count - 1);
            long time = start + (long) ((end - start) * progress);
            double angle = progress * Math.PI * 5 + random.nextDouble() * 0.2;
            LocationPayload p = new LocationPayload();
            p.deviceId = d.deviceId;
            p.lat = d.baseLat + 0.0022 * Math.sin(angle) + 0.0003 * Math.cos(angle * 3.1);
            p.lng = d.baseLng + 0.0024 * Math.cos(angle * 0.8) + 0.0002 * Math.sin(angle * 2.3);
            p.timestamp = time / 1000L;
            p.battery = (int) Math.max(15, 90 - progress * 60);
            p.satellites = 7 + random.nextInt(7);
            p.signal = 10 + random.nextInt(19);
            p.charging = false;
            if (previous != null) {
                double meters = GeoUtils.distanceMeters(
                        previous.lat, previous.lng, p.lat, p.lng);
                double seconds = Math.max(1, (p.timestamp - previous.timestamp));
                p.speed = (meters / seconds) * 3.6;
            }
            result.add(p);
            previous = p;
        }
        return result;
    }

    private List<LocationPayload> filterRange(List<LocationPayload> points,
                                              long startMs, long endMs) {
        List<LocationPayload> result = new ArrayList<>();
        if (points == null) {
            return result;
        }
        for (LocationPayload p : points) {
            long ms = p.timestampMs();
            if (ms >= startMs && ms <= endMs) {
                result.add(p);
            }
        }
        return result;
    }

    private static final class DemoDevice {
        int index;
        String deviceId;
        String petName;
        DeviceInfo info;
        double baseLat;
        double baseLng;
        int tick;
        double batteryInternal;
        boolean charging;
        LocationPayload lastPoint;
        final List<LocationPayload> todayPoints = new ArrayList<>();
        MutableLiveData<LocationPayload> live;
        MutableLiveData<List<LocationPayload>> trail;
        MutableLiveData<Integer> intervalLive;
        MutableLiveData<String> firmwareLive;
        final Map<String, Object> commands = new HashMap<>();
    }
}
