package com.example.pawtrack.viewmodel;

import android.app.Application;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.pawtrack.R;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.repository.DeviceRepository;
import com.example.pawtrack.repository.TrackingRepository;
import com.example.pawtrack.utils.ResultCallback;

import java.util.List;

/** Live telemetry, firmware and commands for one tracker. */
public class DeviceStatusViewModel extends AndroidViewModel {

    private final TrackingRepository trackingRepository;
    private final DeviceRepository deviceRepository;

    private final MutableLiveData<String> deviceId = new MutableLiveData<>();
    private final LiveData<LocationPayload> live;
    private final LiveData<Integer> updateInterval;
    private final LiveData<String> firmware;
    private final MediatorLiveData<DeviceInfo> petInfo = new MediatorLiveData<>();

    private final MutableLiveData<Boolean> sendingCommand = new MutableLiveData<>(false);
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();

    private boolean started;

    public DeviceStatusViewModel(@NonNull Application application) {
        super(application);
        trackingRepository = new TrackingRepository(application);
        deviceRepository = new DeviceRepository(application);

        live = Transformations.switchMap(deviceId, id -> trackingRepository.observeLive(id));
        updateInterval = Transformations.switchMap(deviceId,
                id -> trackingRepository.observeUpdateInterval(id));
        firmware = Transformations.switchMap(deviceId,
                id -> trackingRepository.observeFirmware(id));

        LiveData<List<DeviceInfo>> devices = deviceRepository.observeDevices();
        petInfo.addSource(devices, list -> updatePet(list, deviceId.getValue()));
        petInfo.addSource(deviceId, id -> updatePet(devices.getValue(), id));
    }

    private void updatePet(List<DeviceInfo> list, String id) {
        if (list == null || TextUtils.isEmpty(id)) {
            petInfo.setValue(null);
            return;
        }
        for (DeviceInfo d : list) {
            if (d.deviceId.equals(id)) {
                petInfo.setValue(d);
                return;
            }
        }
        petInfo.setValue(null);
    }

    public void start(String id) {
        if (started && id != null && id.equals(deviceId.getValue())) {
            return;
        }
        started = true;
        deviceId.setValue(id);
    }

    public LiveData<LocationPayload> getLive() {
        return live;
    }

    public LiveData<Integer> getUpdateInterval() {
        return updateInterval;
    }

    public LiveData<String> getFirmware() {
        return firmware;
    }

    public LiveData<DeviceInfo> getPetInfo() {
        return petInfo;
    }

    public LiveData<Boolean> getSendingCommand() {
        return sendingCommand;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<String> getError() {
        return error;
    }

    public void clearMessages() {
        message.setValue(null);
        error.setValue(null);
    }

    public void findMyPet(boolean active) {
        String id = deviceId.getValue();
        if (id == null) {
            error.setValue(getApplication().getString(R.string.error_select_device));
            return;
        }
        sendingCommand.setValue(true);
        trackingRepository.sendFindCommand(id, active, new ResultCallback() {
            @Override
            public void onSuccess() {
                sendingCommand.setValue(false);
                message.setValue(getApplication().getString(R.string.command_sent));
            }

            @Override
            public void onError(String errorMessage) {
                sendingCommand.setValue(false);
                error.setValue(errorMessage);
            }
        });
    }

    public void setUpdateInterval(int seconds) {
        String id = deviceId.getValue();
        if (id == null) {
            return;
        }
        trackingRepository.sendUpdateInterval(id, seconds, new ResultCallback() {
            @Override
            public void onSuccess() {
                message.setValue(getApplication().getString(R.string.interval_updated));
            }

            @Override
            public void onError(String errorMessage) {
                error.setValue(errorMessage);
            }
        });
    }
}
