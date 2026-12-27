package com.example.pawtrack.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.repository.AlertRepository;

import java.util.List;

/** Alert history for the Alerts tab. */
public class AlertsViewModel extends AndroidViewModel {

    private final AlertRepository repository;
    private final LiveData<List<AlertItem>> alerts;

    public AlertsViewModel(@NonNull Application application) {
        super(application);
        repository = new AlertRepository(application);
        alerts = repository.observeAlerts();
    }

    public LiveData<List<AlertItem>> getAlerts() {
        return alerts;
    }

    public void clearAll() {
        repository.clearAll();
    }
}
