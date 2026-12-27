package com.example.pawtrack.ui.history;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.FragmentHistoryBinding;
import com.example.pawtrack.model.DayStats;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.MapUtils;
import com.example.pawtrack.utils.SessionManager;
import com.example.pawtrack.viewmodel.HistoryViewModel;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Objects;

/** Route history with daily stats and a simple animated replay. */
public class HistoryFragment extends Fragment {

    private FragmentHistoryBinding binding;
    private HistoryViewModel viewModel;

    private Polyline routeLine;
    private Marker replayMarker;
    private final List<LocationPayload> points = new ArrayList<>();

    private final Handler replayHandler = new Handler(Looper.getMainLooper());
    private boolean playing;
    private boolean pendingFit;
    private int replayIndex;
    private Long fittedDay;
    private String fittedDeviceId;

    private final Runnable replayRunnable = new Runnable() {
        @Override
        public void run() {
            if (!playing || binding == null) {
                return;
            }
            if (replayIndex >= points.size()) {
                stopReplay();
                return;
            }
            LocationPayload point = points.get(replayIndex++);
            showReplayPoint(point);
            replayHandler.postDelayed(this, 450L);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(HistoryViewModel.class);

        setupMap();
        setupListeners();
        setupObservers();
    }

    private void setupMap() {
        MapView map = binding.mapView;
        MapUtils.configureMap(map);
        MapUtils.applyMapType(map, SessionManager.get().getMapType());
        routeLine = MapUtils.createTrail(requireContext());
        map.getOverlays().add(routeLine);
        map.addOnLayoutChangeListener((view, left, top, right, bottom,
                                        oldLeft, oldTop, oldRight, oldBottom) ->
                fitRouteIfPossible());

        SessionManager.get().getMapTypeLiveData().observe(getViewLifecycleOwner(), type ->
                MapUtils.applyMapType(binding.mapView, type));
    }

    private void setupListeners() {
        binding.btnPrevDay.setOnClickListener(v -> viewModel.previousDay());
        binding.btnNextDay.setOnClickListener(v -> viewModel.nextDay());
        binding.dateTitleContainer.setOnClickListener(v -> openDatePicker());
        binding.btnReplay.setOnClickListener(v -> toggleReplay());
    }

    private void setupObservers() {
        viewModel.getSelectedDay().observe(getViewLifecycleOwner(), day -> {
            if (day == null) {
                return;
            }
            binding.tvDate.setText(GeoUtils.formatDayTitle(requireContext(), day));
            binding.btnNextDay.setEnabled(!viewModel.isTodaySelected());
            binding.btnNextDay.setAlpha(viewModel.isTodaySelected() ? 0.38f : 1f);
            stopReplay();
        });

        viewModel.getPoints().observe(getViewLifecycleOwner(), list -> {
            points.clear();
            if (list != null) {
                points.addAll(list);
            }
            routeLine.setPoints(MapUtils.toGeoPoints(points));
            if (!points.isEmpty() && (!Objects.equals(fittedDay, viewModel.getSelectedDay().getValue())
                    || !Objects.equals(fittedDeviceId,
                    SessionManager.get().getSelectedDeviceId()))) {
                pendingFit = true;
            }
            fitRouteIfPossible();
            binding.mapView.invalidate();

            boolean empty = points.isEmpty();
            if (empty) {
                stopReplay();
            }
            binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.btnReplay.setVisibility(empty ? View.GONE : View.VISIBLE);
            binding.tvPointsCount.setVisibility(empty ? View.GONE : View.VISIBLE);
            if (!empty) {
                binding.tvPointsCount.setText(
                        getString(R.string.history_points_count, points.size()));
            }
        });

        viewModel.getStats().observe(getViewLifecycleOwner(), this::bindStats);
    }

    private void fitRouteIfPossible() {
        if (binding == null || !pendingFit || isHidden() || points.isEmpty()
                || binding.mapView.getWidth() <= 0 || binding.mapView.getHeight() <= 0) {
            return;
        }
        pendingFit = false;
        fittedDay = viewModel.getSelectedDay().getValue();
        fittedDeviceId = SessionManager.get().getSelectedDeviceId();
        MapUtils.fitPoints(binding.mapView, MapUtils.toGeoPoints(points), 80);
    }

    private void bindStats(@Nullable DayStats stats) {
        if (stats == null) {
            binding.tvDistance.setText("--");
            binding.tvActiveTime.setText("--");
            binding.tvMaxSpeed.setText("--");
            return;
        }
        binding.tvDistance.setText(GeoUtils.formatDistance(requireContext(), stats.distanceMeters));
        binding.tvActiveTime.setText(stats.activeMillis > 0
                ? GeoUtils.formatDuration(requireContext(), stats.activeMillis)
                : getString(R.string.duration_minutes, 0));
        binding.tvMaxSpeed.setText(GeoUtils.formatSpeed(requireContext(), stats.maxSpeedKmh));
    }

    private void openDatePicker() {
        Long day = viewModel.getSelectedDay().getValue();
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(day == null ? System.currentTimeMillis() : day);
        DatePickerDialog dialog = new DatePickerDialog(requireContext(),
                (picker, year, month, dayOfMonth) -> {
                    Calendar chosen = Calendar.getInstance();
                    chosen.set(year, month, dayOfMonth, 0, 0, 0);
                    chosen.set(Calendar.MILLISECOND, 0);
                    viewModel.setDay(chosen.getTimeInMillis());
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void toggleReplay() {
        if (points.isEmpty()) {
            return;
        }
        if (playing) {
            stopReplay();
        } else {
            startReplay();
        }
    }

    private void startReplay() {
        if (points.isEmpty()) {
            return;
        }
        playing = true;
        replayIndex = 0;
        binding.btnReplay.setText(R.string.replay_pause);
        binding.btnReplay.setIconResource(R.drawable.ic_pause);
        binding.btnReplay.setContentDescription(getString(R.string.cd_pause_replay));
        if (replayMarker == null) {
            replayMarker = MapUtils.createPetMarker(binding.mapView, requireContext(),
                    getString(R.string.replay_play));
            binding.mapView.getOverlays().add(replayMarker);
        }
        replayHandler.removeCallbacks(replayRunnable);
        replayHandler.post(replayRunnable);
    }

    private void showReplayPoint(LocationPayload point) {
        if (!point.hasValidGps()) {
            return;
        }
        GeoPoint geoPoint = new GeoPoint(point.lat, point.lng);
        if (replayMarker == null) {
            replayMarker = MapUtils.createPetMarker(binding.mapView, requireContext(),
                    getString(R.string.replay_play));
            binding.mapView.getOverlays().add(replayMarker);
        }
        replayMarker.setPosition(geoPoint);
        binding.mapView.getController().animateTo(geoPoint);
        binding.mapView.invalidate();
    }

    private void stopReplay() {
        playing = false;
        replayHandler.removeCallbacks(replayRunnable);
        if (binding != null) {
            binding.btnReplay.setText(R.string.replay_play);
            binding.btnReplay.setIconResource(R.drawable.ic_play);
            binding.btnReplay.setContentDescription(getString(R.string.cd_play_replay));
        }
        if (replayMarker != null && binding != null) {
            binding.mapView.getOverlays().remove(replayMarker);
            replayMarker = null;
            binding.mapView.invalidate();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            binding.mapView.onResume();
            fitRouteIfPossible();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (binding == null) {
            return;
        }
        if (hidden) {
            stopReplay();
            binding.mapView.onPause();
        } else {
            binding.mapView.onResume();
            fitRouteIfPossible();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        stopReplay();
        if (binding != null) {
            binding.mapView.onPause();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        replayHandler.removeCallbacks(replayRunnable);
        if (binding != null) {
            binding.mapView.onDetach();
        }
        binding = null;
    }
}
