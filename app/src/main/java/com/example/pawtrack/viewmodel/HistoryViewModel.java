package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.pawtrack.model.DayStats;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.repository.TrackingRepository;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

/** Day selection, route points and stats for the History screen. */
public class HistoryViewModel extends AndroidViewModel {

    private final TrackingRepository repository;

    private final MutableLiveData<Long> selectedDay = new MutableLiveData<>(GeoUtils.todayStart());
    private final MediatorLiveData<List<LocationPayload>> points = new MediatorLiveData<>();
    private final LiveData<DayStats> stats;

    private LiveData<List<LocationPayload>> currentSource;
    private String deviceId;

    public HistoryViewModel(@NonNull Application application) {
        super(application);
        repository = new TrackingRepository(application);

        points.addSource(SessionManager.get().getSelectedDeviceLiveData(), id -> {
            deviceId = id;
            rebind();
        });
        points.addSource(selectedDay, day -> rebind());

        stats = Transformations.map(points, this::calculateStats);
    }

    private void rebind() {
        if (currentSource != null) {
            points.removeSource(currentSource);
            currentSource = null;
        }
        Long day = selectedDay.getValue();
        if (deviceId == null || day == null) {
            points.setValue(new ArrayList<>());
            return;
        }
        currentSource = repository.observeHistoryDay(deviceId, day, GeoUtils.endOfDay(day));
        points.addSource(currentSource, points::setValue);
    }

    public LiveData<List<LocationPayload>> getPoints() {
        return points;
    }

    public LiveData<DayStats> getStats() {
        return stats;
    }

    public LiveData<Long> getSelectedDay() {
        return selectedDay;
    }

    public void setDay(long dayStartMs) {
        selectedDay.setValue(GeoUtils.startOfDay(dayStartMs));
    }

    public void previousDay() {
        Long day = selectedDay.getValue();
        if (day != null) {
            selectedDay.setValue(GeoUtils.addDays(day, -1));
        }
    }

    public void nextDay() {
        Long day = selectedDay.getValue();
        long today = GeoUtils.todayStart();
        if (day != null && day < today) {
            long next = GeoUtils.addDays(day, 1);
            selectedDay.setValue(Math.min(next, today));
        }
    }

    public boolean isTodaySelected() {
        Long day = selectedDay.getValue();
        return day != null && day >= GeoUtils.todayStart();
    }

    private DayStats calculateStats(List<LocationPayload> list) {
        double distance = 0;
        long active = 0;
        double maxSpeed = 0;
        if (list != null && !list.isEmpty()) {
            for (int i = 0; i < list.size(); i++) {
                LocationPayload p = list.get(i);
                maxSpeed = Math.max(maxSpeed, p.speed);
                if (i > 0) {
                    LocationPayload prev = list.get(i - 1);
                    double dt = p.timestamp - prev.timestamp;
                    if (dt > 0 && dt <= 120) {
                        active += (long) (dt * 1000);
                    }
                    if (dt > 0 && dt <= 600) {
                        double segment = GeoUtils.distanceMeters(prev.lat, prev.lng, p.lat, p.lng);
                        if (segment < 2000) {
                            distance += segment;
                        }
                    }
                }
            }
        }
        return new DayStats(distance, active, maxSpeed, list == null ? 0 : list.size());
    }
}
