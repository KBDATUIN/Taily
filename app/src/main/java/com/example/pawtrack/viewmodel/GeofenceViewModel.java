package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import androidx.lifecycle.Transformations;

import com.example.pawtrack.R;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.repository.GeofenceRepository;
import com.example.pawtrack.repository.TrackingRepository;
import com.example.pawtrack.utils.ResultCallback;
import com.example.pawtrack.utils.SessionManager;

import java.util.List;

/** Safe zone list and editing operations. */
public class GeofenceViewModel extends AndroidViewModel {

    private final GeofenceRepository repository;

    private final LiveData<List<GeoFence>> geofences;
    private final LiveData<LocationPayload> live;
    private final MutableLiveData<Boolean> saving = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private final MutableLiveData<String> info = new MutableLiveData<>();

    public GeofenceViewModel(@NonNull Application application) {
        super(application);
        repository = new GeofenceRepository(application);
        TrackingRepository trackingRepository = new TrackingRepository(application);
        geofences = repository.observeGeofences();
        live = Transformations.switchMap(SessionManager.get().getSelectedDeviceLiveData(),
                trackingRepository::observeLive);
    }

    public LiveData<List<GeoFence>> getGeofences() {
        return geofences;
    }

    public LiveData<LocationPayload> getLive() {
        return live;
    }

    public LiveData<Boolean> getSaving() {
        return saving;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<String> getInfo() {
        return info;
    }

    public void clearMessages() {
        error.setValue(null);
        info.setValue(null);
    }

    public void addFence(String name, double lat, double lng, double radius,
                         boolean notifyOnEnter, boolean notifyOnExit) {
        saving.setValue(true);
        repository.addGeofence(name, lat, lng, radius, notifyOnEnter, notifyOnExit,
                new ResultCallback() {
                    @Override
                    public void onSuccess() {
                        saving.setValue(false);
                        info.setValue(getApplication().getString(R.string.zone_saved));
                    }

                    @Override
                    public void onError(String message) {
                        saving.setValue(false);
                        error.setValue(message);
                    }
                });
    }

    public void updateFence(GeoFence fence, String name, double lat, double lng, double radius,
                            boolean notifyOnEnter, boolean notifyOnExit) {
        saving.setValue(true);
        fence.name = name;
        fence.lat = lat;
        fence.lng = lng;
        fence.radius = radius;
        fence.notifyOnEnter = notifyOnEnter;
        fence.notifyOnExit = notifyOnExit;
        repository.updateGeofence(fence, new ResultCallback() {
            @Override
            public void onSuccess() {
                saving.setValue(false);
                info.setValue(getApplication().getString(R.string.zone_saved));
            }

            @Override
            public void onError(String message) {
                saving.setValue(false);
                error.setValue(message);
            }
        });
    }

    public void setActive(GeoFence fence, boolean active) {
        repository.setActive(fence, active, new ResultCallback() {
            @Override
            public void onSuccess() {
                // The Firebase listener updates the list automatically.
            }

            @Override
            public void onError(String message) {
                error.setValue(message);
            }
        });
    }

    public void delete(GeoFence fence) {
        repository.delete(fence, new ResultCallback() {
            @Override
            public void onSuccess() {
                info.setValue(getApplication().getString(R.string.zone_deleted));
            }

            @Override
            public void onError(String message) {
                error.setValue(message);
            }
        });
    }
}
