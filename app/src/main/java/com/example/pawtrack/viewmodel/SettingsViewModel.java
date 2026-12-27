package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.example.pawtrack.R;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.repository.DeviceRepository;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;

import java.util.List;

/** Settings, pet management and logout. */
public class SettingsViewModel extends AndroidViewModel {

    private final DeviceRepository deviceRepository;
    private final AuthRepository authRepository;
    private final SessionManager sessionManager;

    private final LiveData<List<DeviceInfo>> devices;
    private final MediatorLiveData<DeviceInfo> selectedDevice = new MediatorLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private List<DeviceInfo> latestDevices;
    private final Observer<List<DeviceInfo>> devicesObserver;

    public SettingsViewModel(@NonNull Application application) {
        super(application);
        deviceRepository = new DeviceRepository(application);
        authRepository = new AuthRepository(application);
        sessionManager = SessionManager.get();

        devices = deviceRepository.observeDevices();
        devicesObserver = list -> {
            latestDevices = list;
            publishSelectedDevice();
        };
        devices.observeForever(devicesObserver);
        selectedDevice.addSource(sessionManager.getSelectedDeviceLiveData(), id -> publishSelectedDevice());
    }

    private void publishSelectedDevice() {
        String selected = sessionManager.getSelectedDeviceId();
        if (latestDevices != null && !latestDevices.isEmpty() && selected == null) {
            selected = latestDevices.get(0).deviceId;
            sessionManager.setSelectedDeviceId(selected);
        }
        if (latestDevices != null && selected != null) {
            for (DeviceInfo d : latestDevices) {
                if (d.deviceId.equals(selected)) {
                    selectedDevice.setValue(d);
                    return;
                }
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

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public void clearMessages() {
        error.setValue(null);
        message.setValue(null);
    }

    public void selectDevice(String deviceId) {
        sessionManager.setSelectedDeviceId(deviceId);
    }

    public void removeDevice(String deviceId) {
        deviceRepository.removeDevice(deviceId, new ResultCallback() {
            @Override
            public void onSuccess() {
                message.setValue(getApplication().getString(R.string.device_removed));
            }

            @Override
            public void onError(String errorMessage) {
                error.setValue(errorMessage);
            }
        });
    }

    public void logout() {
        authRepository.logout();
    }

    public String getUnits() {
        return sessionManager.getUnits();
    }

    public void setUnits(String units) {
        sessionManager.setUnits(units);
    }

    public String getMapType() {
        return sessionManager.getMapType();
    }

    public void setMapType(String type) {
        sessionManager.setMapType(type);
    }

    public String getTheme() {
        return sessionManager.getTheme();
    }

    public void setTheme(String theme) {
        sessionManager.setTheme(theme);
    }

    public String getEmail() {
        return sessionManager.getEmail();
    }

    public boolean isDemoMode() {
        return sessionManager.isDemoMode();
    }

    @Override
    protected void onCleared() {
        devices.removeObserver(devicesObserver);
    }
}
