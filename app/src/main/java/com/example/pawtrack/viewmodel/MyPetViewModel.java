package com.example.pawtrack.viewmodel;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.repository.DeviceRepository;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;

import java.util.List;

/** All pets owned by the signed-in/demo user and their local selections. */
public class MyPetViewModel extends AndroidViewModel {

    private final DeviceRepository deviceRepository;
    private final SessionManager sessionManager;

    private final LiveData<List<DeviceInfo>> devices;
    private final LiveData<String> selectedDeviceId;

    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();

    public MyPetViewModel(@NonNull Application application) {
        super(application);
        deviceRepository = new DeviceRepository(application);
        sessionManager = SessionManager.get();
        devices = deviceRepository.observeDevices();
        selectedDeviceId = sessionManager.getSelectedDeviceLiveData();
    }

    public LiveData<List<DeviceInfo>> getDevices() {
        return devices;
    }

    public LiveData<String> getSelectedDeviceId() {
        return selectedDeviceId;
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

    public void selectPet(String deviceId) {
        sessionManager.setSelectedDeviceId(deviceId);
    }

    public void updatePetName(String deviceId, String name) {
        deviceRepository.updateDeviceName(deviceId, name, new ResultCallback() {
            @Override
            public void onSuccess() {
                message.setValue(getApplication().getString(R.string.pet_name_updated));
            }

            @Override
            public void onError(String errorMessage) {
                error.setValue(errorMessage);
            }
        });
    }

    public void updatePetPhoto(String deviceId, Uri photoUri) {
        deviceRepository.updateDevicePhoto(deviceId, photoUri, new ResultCallback() {
            @Override
            public void onSuccess() {
                message.setValue(getApplication().getString(R.string.pet_photo_updated));
            }

            @Override
            public void onError(String errorMessage) {
                error.setValue(errorMessage);
            }
        });
    }

    public void removePet(String deviceId) {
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
}
