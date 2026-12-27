package com.example.pawtrack.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.pawtrack.BuildConfig;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.eclipse.paho.client.mqttv3.IMqttActionListener;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.net.ssl.SSLSocketFactory;

/**
 * Receives telemetry from the MQTT tracker firmware and stores it in Firebase.
 *
 * Firmware (firmware/pawtrack_tracker/pawtrack_tracker.ino) publishes JSON
 * {"event", "lat", "lon", "dist", "outside", "batt"} to pet/{deviceId}/data
 * and listens for "buzz" / "stop" / "sethome" on pet/{deviceId}/cmd.
 *
 * The app subscribes to pet/+/data, converts each fix into the regular
 * /devices/{deviceId}/live and /history payloads (so the map, history, alerts
 * and Cloud Functions keep working unchanged) and publishes the find command
 * to the firmware's cmd topic.
 */
public final class MqttTrackerRepository {

    private static final String TAG = "MqttTrackerRepository";
    private static final String TOPIC_PREFIX = "pet";
    private static final long RETRY_DELAY_MS = 15_000L;

    private static MqttTrackerRepository instance;

    private final Context context;
    private final Handler retryHandler = new Handler(Looper.getMainLooper());
    private final Set<String> ownedDevices = new HashSet<>();

    private MqttAsyncClient client;
    private DatabaseReference devicesRef;
    private ValueEventListener devicesListener;
    private String listeningUid;
    private boolean sessionActive;

    private final Runnable reconnectTask = () -> {
        synchronized (MqttTrackerRepository.this) {
            if (sessionActive) {
                ensureConnectedLocked();
            }
        }
    };

    private final MqttCallbackExtended mqttCallback = new MqttCallbackExtended() {
        @Override
        public void connectComplete(boolean reconnect, String serverURI) {
            Log.i(TAG, (reconnect ? "Reconnected to " : "Connected to ") + serverURI);
            synchronized (MqttTrackerRepository.this) {
                if (sessionActive) {
                    subscribeLocked();
                }
            }
        }

        @Override
        public void connectionLost(Throwable cause) {
            Log.w(TAG, "MQTT connection lost; waiting for reconnect", cause);
        }

        @Override
        public void deliveryComplete(IMqttDeliveryToken token) {
        }

        @Override
        public void messageArrived(String topic, MqttMessage message) {
            try {
                handleMessage(topic, new String(message.getPayload(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                Log.w(TAG, "Could not handle MQTT message on " + topic, e);
            }
        }
    };

    public static synchronized MqttTrackerRepository get(Context context) {
        if (instance == null) {
            instance = new MqttTrackerRepository(context);
        }
        return instance;
    }

    private MqttTrackerRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    /** True when local.properties supplies mqtt.host (mqtt.port defaults to 8883). */
    public boolean isConfigured() {
        return !TextUtils.isEmpty(BuildConfig.MQTT_HOST) && BuildConfig.MQTT_PORT > 0;
    }

    /**
     * Starts MQTT for the signed-in cloud user or stops it for demo/logged-out
     * sessions. Safe to call from every MainActivity onCreate.
     */
    public synchronized void syncWithSession() {
        SessionManager session = SessionManager.get();
        if (!isConfigured() || session.isDemoMode() || !session.isLoggedIn()) {
            stopLocked();
            return;
        }
        String uid = session.getUserId();
        if (TextUtils.isEmpty(uid)) {
            stopLocked();
            return;
        }
        sessionActive = true;
        if (!uid.equals(listeningUid)) {
            attachDeviceListener(uid);
        }
        ensureConnectedLocked();
    }

    /** Disconnects and clears session state (logout). */
    public synchronized void stop() {
        stopLocked();
    }

    /**
     * Sends a plain-text command to the tracker's cmd topic. The current
     * firmware understands "buzz", "stop" and "sethome".
     */
    public void publishCommand(@Nullable String deviceId, @Nullable String command) {
        if (TextUtils.isEmpty(deviceId) || TextUtils.isEmpty(command) || !isConfigured()) {
            return;
        }
        final MqttAsyncClient current;
        synchronized (this) {
            current = client;
        }
        if (current == null || !current.isConnected()) {
            return;
        }
        try {
            MqttMessage message = new MqttMessage(command.getBytes(StandardCharsets.UTF_8));
            message.setQos(0);
            message.setRetained(false);
            current.publish(TOPIC_PREFIX + "/" + deviceId + "/cmd", message);
        } catch (Exception e) {
            Log.w(TAG, "Could not publish MQTT command to " + deviceId, e);
        }
    }

    // ------------------------------------------------------------------
    // Session / connection lifecycle (callers hold the instance lock)
    // ------------------------------------------------------------------

    private void stopLocked() {
        sessionActive = false;
        retryHandler.removeCallbacksAndMessages(null);
        ownedDevices.clear();
        listeningUid = null;
        if (devicesRef != null && devicesListener != null) {
            devicesRef.removeEventListener(devicesListener);
        }
        devicesRef = null;
        devicesListener = null;

        MqttAsyncClient current = client;
        client = null;
        if (current != null) {
            try {
                current.disconnectForcibly(0, 1000);
            } catch (Exception ignored) {
            }
            try {
                current.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void attachDeviceListener(String uid) {
        if (devicesRef != null && devicesListener != null) {
            devicesRef.removeEventListener(devicesListener);
        }
        listeningUid = uid;
        ownedDevices.clear();
        devicesRef = FirebaseDatabase.getInstance()
                .getReference(Constants.DB_USERS)
                .child(uid)
                .child(Constants.DB_USER_DEVICES);
        devicesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Set<String> ids = new HashSet<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (child.getKey() != null) {
                        ids.add(child.getKey());
                    }
                }
                synchronized (MqttTrackerRepository.this) {
                    ownedDevices.clear();
                    ownedDevices.addAll(ids);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.w(TAG, "Device list listener cancelled: " + error.getMessage());
            }
        };
        devicesRef.addValueEventListener(devicesListener);
    }

    private void ensureConnectedLocked() {
        if (!sessionActive || !isConfigured() || client != null) {
            return;
        }
        try {
            String clientId = "pawtrack-" + androidId();
            MqttAsyncClient newClient = new MqttAsyncClient(
                    brokerUri(), clientId, new MemoryPersistence());
            newClient.setCallback(mqttCallback);

            MqttConnectOptions options = new MqttConnectOptions();
            options.setCleanSession(true);
            options.setAutomaticReconnect(true);
            options.setConnectionTimeout(15);
            options.setKeepAliveInterval(30);
            options.setMaxInflight(10);
            if (!TextUtils.isEmpty(BuildConfig.MQTT_USER)) {
                options.setUserName(BuildConfig.MQTT_USER);
            }
            if (!TextUtils.isEmpty(BuildConfig.MQTT_PASS)) {
                options.setPassword(BuildConfig.MQTT_PASS.toCharArray());
            }
            if (useTls()) {
                try {
                    options.setSocketFactory(SSLSocketFactory.getDefault());
                } catch (Exception e) {
                    Log.w(TAG, "Could not set default TLS socket factory", e);
                }
            }

            client = newClient;
            newClient.connect(options, null, new IMqttActionListener() {
                @Override
                public void onSuccess(IMqttToken asyncActionToken) {
                    Log.i(TAG, "MQTT connected to " + BuildConfig.MQTT_HOST);
                    synchronized (MqttTrackerRepository.this) {
                        if (sessionActive && client == newClient) {
                            subscribeLocked();
                        }
                    }
                }

                @Override
                public void onFailure(IMqttToken asyncActionToken, Throwable exception) {
                    Log.w(TAG, "MQTT connect failed", exception);
                    synchronized (MqttTrackerRepository.this) {
                        if (client == newClient) {
                            client = null;
                            closeQuietly(newClient);
                            if (sessionActive) {
                                retryHandler.removeCallbacks(reconnectTask);
                                retryHandler.postDelayed(reconnectTask, RETRY_DELAY_MS);
                            }
                        }
                    }
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "Could not start MQTT client", e);
            client = null;
            if (sessionActive) {
                retryHandler.removeCallbacks(reconnectTask);
                retryHandler.postDelayed(reconnectTask, RETRY_DELAY_MS);
            }
        }
    }

    private void subscribeLocked() {
        MqttAsyncClient current = client;
        if (current == null || !current.isConnected()) {
            return;
        }
        try {
            current.subscribe(TOPIC_PREFIX + "/+/data", 0);
        } catch (Exception e) {
            Log.w(TAG, "MQTT subscribe failed", e);
        }
    }

    private String brokerUri() {
        String host = BuildConfig.MQTT_HOST.trim();
        String lower = host.toLowerCase(Locale.ROOT);
        String scheme = null;
        String rest = host;
        int separator = lower.indexOf("://");
        if (separator > 0) {
            scheme = lower.substring(0, separator);
            rest = host.substring(separator + 3);
        }
        if (TextUtils.isEmpty(scheme)) {
            // HiveMQ Cloud uses TLS on 8883; local/Docker HiveMQ 4 uses plain 1883.
            scheme = BuildConfig.MQTT_PORT == 8883 ? "ssl" : "tcp";
        }
        while (rest.endsWith("/")) {
            rest = rest.substring(0, rest.length() - 1);
        }
        boolean hasPort = rest.indexOf(':') >= 0;
        return scheme + "://" + rest + (hasPort ? "" : ":" + BuildConfig.MQTT_PORT);
    }

    private boolean useTls() {
        String uri = brokerUri().toLowerCase(Locale.ROOT);
        return uri.startsWith("ssl://") || uri.startsWith("wss://");
    }

    private String androidId() {
        try {
            String id = Settings.Secure.getString(
                    context.getContentResolver(), Settings.Secure.ANDROID_ID);
            if (!TextUtils.isEmpty(id)) {
                return id.replaceAll("[^A-Za-z0-9]", "");
            }
        } catch (Exception ignored) {
        }
        return "android";
    }

    private static void closeQuietly(MqttAsyncClient target) {
        try {
            target.close();
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Telemetry mapping
    // ------------------------------------------------------------------

    private void handleMessage(String topic, String body) throws Exception {
        String[] parts = topic == null ? new String[0] : topic.split("/");
        if (parts.length != 3 || !TOPIC_PREFIX.equals(parts[0]) || !"data".equals(parts[2])) {
            return;
        }
        final String deviceId = parts[1];
        synchronized (this) {
            if (!sessionActive || !ownedDevices.contains(deviceId)) {
                return;
            }
        }

        JSONObject json = new JSONObject(body);
        double lat = json.optDouble("lat", Double.NaN);
        double lng = json.has("lon")
                ? json.optDouble("lon", Double.NaN)
                : json.optDouble("lng", Double.NaN);
        if (!validGps(lat, lng)) {
            return;
        }

        long timestamp = normalizeTimestamp(json.optLong("timestamp", 0L));
        double speed = json.optDouble("speed", 0.0);
        int battery = batteryPercent(json);
        int signal = clamp(json.optInt("signal", json.optInt("csq", 0)), 0, 31);
        int satellites = Math.max(0, json.optInt("satellites", 0));
        boolean charging = json.optBoolean("charging", false);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("deviceId", deviceId);
        payload.put("lat", lat);
        payload.put("lng", lng);
        payload.put("speed", speed > 0 ? speed : 0.0);
        payload.put("battery", battery);
        payload.put("signal", signal);
        payload.put("satellites", satellites);
        payload.put("charging", charging);
        payload.put("timestamp", timestamp);

        Map<String, Object> updates = new HashMap<>();
        updates.put(Constants.DB_DEVICES + "/" + deviceId + "/" + Constants.DB_LIVE, payload);
        updates.put(Constants.DB_DEVICES + "/" + deviceId + "/" + Constants.DB_HISTORY
                + "/" + timestamp, payload);

        FirebaseDatabase.getInstance().getReference()
                .updateChildren(updates)
                .addOnFailureListener(e ->
                        Log.w(TAG, "Could not store MQTT location for " + deviceId, e));
    }

    private static boolean validGps(double lat, double lng) {
        return !Double.isNaN(lat) && !Double.isNaN(lng)
                && !(lat == 0.0 && lng == 0.0)
                && lat >= -90.0 && lat <= 90.0
                && lng >= -180.0 && lng <= 180.0;
    }

    private static long normalizeTimestamp(long raw) {
        if (raw <= 0L) {
            return System.currentTimeMillis() / 1000L;
        }
        return raw > 100_000_000_000L ? raw / 1000L : raw;
    }

    private static int batteryPercent(JSONObject json) {
        if (json.has("battery")) {
            return clamp((int) Math.round(json.optDouble("battery", 0.0)), 0, 100);
        }
        double volts = json.optDouble("batt", json.optDouble("voltage", Double.NaN));
        if (Double.isNaN(volts) || volts <= 0.0) {
            return 0;
        }
        // Single-cell Li-ion/LiPo: 3.3 V empty, 4.2 V full.
        double ratio = (volts - 3.3) / (4.2 - 3.3);
        return clamp((int) Math.round(ratio * 100.0), 0, 100);
    }

    private static int clamp(int value, int min, int max) {
        return Math.min(max, Math.max(min, value));
    }
}
