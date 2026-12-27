package com.example.pawtrack.viewmodel;

import android.app.Application;
import android.net.Uri;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.pawtrack.R;
import com.example.pawtrack.repository.DeviceRepository;
import com.example.pawtrack.utils.ResultCallback;

/** Adds a pet and uploads/stores its photo. */
public class AddDeviceViewModel extends AndroidViewModel {

    private static final long ADD_TIMEOUT_MS = 20_000L;

    private final DeviceRepository repository;
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<Boolean> success = new MutableLiveData<>();
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private final Runnable timeoutRunnable = () -> {
        if (completeOperation()) {
            error.setValue(getApplication().getString(R.string.error_add_device_timeout));
        }
    };
    private boolean addCompleted = true;

    public AddDeviceViewModel(@NonNull Application application) {
        super(application);
        repository = new DeviceRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<Boolean> getSuccess() {
        return success;
    }

    public void addDevice(String petName, String deviceId, Uri photoUri) {
        addCompleted = false;
        error.setValue(null);
        timeoutHandler.removeCallbacks(timeoutRunnable);
        timeoutHandler.postDelayed(timeoutRunnable, ADD_TIMEOUT_MS);
        loading.setValue(true);
        repository.addDevice(petName, deviceId, photoUri, new ResultCallback() {
            @Override
            public void onSuccess() {
                if (!completeOperation()) {
                    return;
                }
                success.setValue(true);
            }

            @Override
            public void onError(String message) {
                if (!completeOperation()) {
                    return;
                }
                error.setValue(message);
            }
        });
    }

    @Override
    protected void onCleared() {
        timeoutHandler.removeCallbacks(timeoutRunnable);
    }

    private boolean completeOperation() {
        if (addCompleted) {
            return false;
        }
        addCompleted = true;
        timeoutHandler.removeCallbacks(timeoutRunnable);
        loading.setValue(false);
        return true;
    }
}
