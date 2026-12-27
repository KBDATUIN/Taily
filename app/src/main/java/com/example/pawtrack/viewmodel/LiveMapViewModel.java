package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.Transformations;

import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.repository.DeviceRepository;
import com.example.pawtrack.repository.TrackingRepository;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

/**
 * MVVM for the live map.
 *
 * Alerts are evaluated by the Cloud Function so they also arrive while the
 * app is closed. FCM pushes are filtered by the user's notification settings.
 */
public class LiveMapViewModel extends AndroidViewModel {

    private final TrackingRepository trackingRepository;
    private final DeviceRepository deviceRepository;
    private final SessionManager sessionManager;

    private final LiveData<List<DeviceInfo>> devices;
    private final LiveData<String> selectedDeviceId;
    private final LiveData<LocationPayload> liveLocation;
    private final LiveData<List<LocationPayload>> trail;
    private final MediatorLiveData<DeviceInfo> selectedDevice = new MediatorLiveData<>();
    private final MutableLiveData<Boolean> devicesLoaded = new MutableLiveData<>(false);

    private List<DeviceInfo> latestDevices = new ArrayList<>();

    private final Observer<List<DeviceInfo>> devicesObserver;
    private final Observer<LocationPayload> liveObserver = payload -> {
        if (payload == null) {
            return;
        }
        SessionManager.get().setLastSeen(payload.deviceId, payload.timestampMs());
    };

    public LiveMapViewModel(@NonNull Application application) {
        super(application);
        sessionManager = SessionManager.get();
        deviceRepository = new DeviceRepository(application);
        trackingRepository = new TrackingRepository(application);

        devices = deviceRepository.observeDevices();
        selectedDeviceId = sessionManager.getSelectedDeviceLiveData();

        // Auto-select the first pet when none is selected yet, or when the
        // selected pet was removed.
        devicesObserver = list -> {
            latestDevices = list == null ? new ArrayList<>() : list;
            devicesLoaded.setValue(true);
            String selected = sessionManager.getSelectedDeviceId();
            boolean exists = false;
            for (DeviceInfo d : latestDevices) {
                if (d.deviceId.equals(selected)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                sessionManager.setSelectedDeviceId(
                        latestDevices.isEmpty() ? null : latestDevices.get(0).deviceId);
            }
            publishSelectedDevice();
        };
        devices.observeForever(devicesObserver);

        selectedDevice.addSource(selectedDeviceId, id -> publishSelectedDevice());

        liveLocation = Transformations.switchMap(selectedDeviceId, id ->
                trackingRepository.observeLive(id));
        trail = Transformations.switchMap(selectedDeviceId, id ->
                trackingRepository.observeTrailToday(id, GeoUtils.todayStart()));

        liveLocation.observeForever(liveObserver);
    }

    private void publishSelectedDevice() {
        String selected = sessionManager.getSelectedDeviceId();
        for (DeviceInfo d : latestDevices) {
            if (d.deviceId.equals(selected)) {
                selectedDevice.setValue(d);
                return;
            }
        }
        selectedDevice.setValue(null);
    }

    public LiveData<List<DeviceInfo>> getDevices() {
        return devices;
    }

    public LiveData<DeviceInfo> getSelectedDevice() {
        return selectedDevice;
    }

    public LiveData<LocationPayload> getLiveLocation() {
        return liveLocation;
    }

    public LiveData<List<LocationPayload>> getTrail() {
        return trail;
    }

    public LiveData<Boolean> getDevicesLoaded() {
        return devicesLoaded;
    }

    @Override
    protected void onCleared() {
        liveLocation.removeObserver(liveObserver);
        devices.removeObserver(devicesObserver);
    }
}
