package com.example.pawtrack.ui.map;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.net.Uri;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.FragmentLiveMapBinding;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.ui.devices.AddDeviceActivity;
import com.example.pawtrack.ui.status.DeviceStatusActivity;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.FusedMyLocationProvider;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.GlideUtils;
import com.example.pawtrack.utils.MapUtils;
import com.example.pawtrack.utils.SessionManager;
import com.example.pawtrack.viewmodel.LiveMapViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

import java.util.ArrayList;
import java.util.List;

/**
 * Live tracking map with trail, stats, pet switcher and quick actions.
 */
public class LiveMapFragment extends Fragment {

    private FragmentLiveMapBinding binding;
    private LiveMapViewModel viewModel;
    private SessionManager session;

    private final List<DeviceInfo> devices = new ArrayList<>();
    private DeviceInfo selectedPet;
    private LocationPayload latestPayload;
    private String selectedDeviceId;

    private Marker petMarker;
    private Polyline trailLine;
    private MyLocationNewOverlay locationOverlay;
    private boolean firstFix = true;

    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private final Runnable timeRunnable = new Runnable() {
        @Override
        public void run() {
            if (binding != null) {
                updateStatusUi();
            }
            timeHandler.postDelayed(this, 30_000L);
        }
    };

    private static final String PREFS_PERMISSIONS = "pawtrack_permissions";
    private static final String KEY_LOCATION_ASKED = "location_asked";

    private final ActivityResultLauncher<String[]> locationPermissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean fine = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                boolean coarse = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (fine || coarse) {
                    enableMyLocation();
                } else if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    showMessage(getString(R.string.permission_location_needed));
                } else {
                    showOpenSettingsDialog(R.string.permission_blocked_title,
                            R.string.permission_blocked_text);
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLiveMapBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LiveMapViewModel.class);
        session = SessionManager.get();

        setupMap();
        setupClickListeners();
        setupObservers();
    }

    private void setupMap() {
        MapView map = binding.mapView;
        MapUtils.configureMap(map);
        MapUtils.applyMapType(map, session.getMapType());

        trailLine = MapUtils.createTrail(requireContext());
        map.getOverlays().add(trailLine);

        session.getMapTypeLiveData().observe(getViewLifecycleOwner(), type ->
                MapUtils.applyMapType(binding.mapView, type));
    }

    private void setupClickListeners() {
        binding.deviceCard.setOnClickListener(v -> showDevicePicker());
        binding.btnStatus.setOnClickListener(v -> openDeviceStatus());
        binding.btnAddPet.setOnClickListener(v -> openAddDevice());
        binding.btnCenter.setOnClickListener(v -> centerOnPet());
        binding.btnNavigate.setOnClickListener(v -> navigateToPet());
        binding.btnShare.setOnClickListener(v -> shareLocation());
        binding.btnMyLocation.setOnClickListener(v -> requestMyLocation());
    }

    private void setupObservers() {
        viewModel.getDevices().observe(getViewLifecycleOwner(), list -> {
            devices.clear();
            if (list != null) {
                devices.addAll(list);
            }
            updateEmptyState();
        });
        viewModel.getDevicesLoaded().observe(getViewLifecycleOwner(), loaded -> updateEmptyState());

        viewModel.getSelectedDevice().observe(getViewLifecycleOwner(), pet -> {
            String newId = pet == null ? null : pet.deviceId;
            boolean changed = selectedDeviceId == null
                    ? newId != null
                    : !selectedDeviceId.equals(newId);
            selectedPet = pet;
            selectedDeviceId = newId;
            if (changed) {
                firstFix = true;
                latestPayload = null;
                if (petMarker != null) {
                    binding.mapView.getOverlays().remove(petMarker);
                    petMarker = null;
                }
                trailLine.setPoints(new ArrayList<>());
                binding.mapView.invalidate();
                updateStats(null);
                updateStatusUi();
            }
            if (pet == null) {
                binding.tvPetName.setText(R.string.no_device_title);
                binding.tvLastUpdate.setText(R.string.waiting_for_fix);
            } else {
                binding.tvPetName.setText(pet.name);
                GlideUtils.loadPetPhoto(binding.imgPet, pet);
            }
            updateEmptyState();
        });

        viewModel.getLiveLocation().observe(getViewLifecycleOwner(), this::onLiveUpdate);
        viewModel.getTrail().observe(getViewLifecycleOwner(), this::onTrailUpdate);
    }

    private void onLiveUpdate(@Nullable LocationPayload payload) {
        latestPayload = payload;
        if (payload == null) {
            updateStats(null);
            updateStatusUi();
            return;
        }

        if (petMarker == null) {
            petMarker = MapUtils.createPetMarker(binding.mapView, requireContext(),
                    selectedPet == null ? "" : selectedPet.name);
            binding.mapView.getOverlays().add(petMarker);
        }
        if (selectedPet != null) {
            petMarker.setTitle(selectedPet.name);
        }

        if (payload.hasValidGps()) {
            GeoPoint point = new GeoPoint(payload.lat, payload.lng);
            petMarker.setPosition(point);
            if (firstFix) {
                firstFix = false;
                binding.mapView.getController().setZoom(17.0);
                binding.mapView.getController().animateTo(point);
            }
            binding.mapView.invalidate();
        }

        updateStats(payload);
        updateStatusUi();
    }

    private void onTrailUpdate(@Nullable List<LocationPayload> points) {
        if (binding == null) {
            return;
        }
        trailLine.setPoints(MapUtils.toGeoPoints(points));
        binding.mapView.invalidate();
    }

    private void updateStats(@Nullable LocationPayload payload) {
        if (payload == null) {
            binding.tvSpeed.setText("--");
            binding.tvBattery.setText("--");
            binding.tvSignal.setText("--");
            return;
        }
        binding.tvSpeed.setText(GeoUtils.formatSpeed(requireContext(), payload.speed));
        binding.tvBattery.setText(getString(R.string.value_battery, payload.battery));
        binding.tvSignal.setText(getString(R.string.value_signal, payload.signal));
    }

    private void updateStatusUi() {
        if (binding == null) {
            return;
        }
        boolean hasDevices = !devices.isEmpty();
        boolean online = latestPayload != null && GeoUtils.isOnline(latestPayload);

        binding.chipStatus.setText(online ? R.string.status_online : R.string.status_offline);
        binding.chipStatus.setBackgroundResource(online
                ? R.drawable.bg_chip_online : R.drawable.bg_chip_offline);
        binding.chipStatus.setTextColor(ContextCompat.getColor(requireContext(),
                online ? R.color.status_online_text : R.color.status_offline_text));

        if (latestPayload == null) {
            binding.tvLastUpdate.setText(R.string.waiting_for_fix);
        } else {
            binding.tvLastUpdate.setText(
                    GeoUtils.lastUpdated(requireContext(), latestPayload.timestampMs()));
        }

        binding.waitingCard.setVisibility(hasDevices && latestPayload == null
                ? View.VISIBLE : View.GONE);
        binding.offlineBanner.setVisibility(hasDevices && latestPayload != null && !online
                ? View.VISIBLE : View.GONE);
    }

    private void updateEmptyState() {
        if (binding == null) {
            return;
        }
        boolean loaded = Boolean.TRUE.equals(viewModel.getDevicesLoaded().getValue());
        boolean empty = loaded && devices.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.deviceCard.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.statsCard.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.fabColumn.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            binding.offlineBanner.setVisibility(View.GONE);
            binding.waitingCard.setVisibility(View.GONE);
        } else {
            updateStatusUi();
        }
    }

    private void showDevicePicker() {
        if (devices.isEmpty()) {
            openAddDevice();
            return;
        }
        String[] names = new String[devices.size()];
        int checked = -1;
        String selected = session.getSelectedDeviceId();
        for (int i = 0; i < devices.size(); i++) {
            DeviceInfo pet = devices.get(i);
            names[i] = pet.name;
            if (pet.deviceId.equals(selected)) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.selected_pet)
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    session.setSelectedDeviceId(devices.get(which).deviceId);
                    dialog.dismiss();
                })
                .setPositiveButton(R.string.action_add_pet, (d, w) -> openAddDevice())
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openAddDevice() {
        startActivity(new Intent(requireContext(), AddDeviceActivity.class));
    }

    private void openDeviceStatus() {
        if (selectedPet == null) {
            showMessage(getString(R.string.error_select_device));
            return;
        }
        Intent intent = new Intent(requireContext(), DeviceStatusActivity.class);
        intent.putExtra(Constants.EXTRA_DEVICE_ID, selectedPet.deviceId);
        startActivity(intent);
    }

    private void centerOnPet() {
        if (latestPayload == null || !latestPayload.hasValidGps()) {
            showMessage(getString(R.string.error_no_location_yet));
            return;
        }
        binding.mapView.getController().animateTo(
                new GeoPoint(latestPayload.lat, latestPayload.lng));
    }

    private void navigateToPet() {
        if (latestPayload == null || !latestPayload.hasValidGps()) {
            showMessage(getString(R.string.error_no_location_yet));
            return;
        }
        String name = selectedPet == null ? getString(R.string.app_name) : selectedPet.name;
        Intent intent = new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse(GeoUtils.geoUri(latestPayload.lat, latestPayload.lng, name)));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            showMessage(getString(R.string.error_no_maps_app));
        }
    }

    private void shareLocation() {
        if (latestPayload == null || !latestPayload.hasValidGps()) {
            showMessage(getString(R.string.error_no_location_yet));
            return;
        }
        String name = selectedPet == null ? getString(R.string.app_name) : selectedPet.name;
        String text = getString(R.string.share_location_text,
                name,
                GeoUtils.mapsUrl(latestPayload.lat, latestPayload.lng),
                GeoUtils.formatDateTime(latestPayload.timestampMs()));
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(intent, getString(R.string.share_chooser_title)));
    }

    private void requestMyLocation() {
        boolean fine = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (fine || coarse) {
            enableMyLocation();
            return;
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.permission_rationale_location_title)
                    .setMessage(R.string.permission_rationale_location_text)
                    .setPositiveButton(R.string.action_allow, (dialog, which) -> launchLocationPermissions())
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_PERMISSIONS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_LOCATION_ASKED, false)) {
            showOpenSettingsDialog(R.string.permission_blocked_title, R.string.permission_blocked_text);
            return;
        }
        launchLocationPermissions();
    }

    private void launchLocationPermissions() {
        requireActivity()
                .getSharedPreferences(PREFS_PERMISSIONS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_LOCATION_ASKED, true).apply();
        locationPermissions.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private void enableMyLocation() {
        if (binding == null) {
            return;
        }
        if (!isSystemLocationEnabled()) {
            showLocationDisabledDialog();
            return;
        }
        try {
            if (locationOverlay == null) {
                locationOverlay = new MyLocationNewOverlay(
                        new FusedMyLocationProvider(requireContext()), binding.mapView);
                locationOverlay.enableMyLocation();
                binding.mapView.getOverlays().add(locationOverlay);
            }
            locationOverlay.enableFollowLocation();
            binding.mapView.getController().setZoom(17.0);
            showMessage(getString(R.string.my_location_loading));
        } catch (Exception e) {
            showMessage(getString(R.string.my_location_failed));
        }
    }

    /** True when GPS or the network location provider is switched on (like Maps' location toggle). */
    private boolean isSystemLocationEnabled() {
        LocationManager manager = (LocationManager) requireContext()
                .getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) {
            return true;
        }
        try {
            return manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (SecurityException e) {
            return true;
        }
    }

    /** Same prompt Google Maps shows when the phone's location is off. */
    private void showLocationDisabledDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.location_disabled_title)
                .setMessage(R.string.location_disabled_text)
                .setPositiveButton(R.string.open_location_settings, (dialog, which) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                    } catch (ActivityNotFoundException ignored) {
                        // No settings screen on this device; nothing more we can do.
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    /** Centers the map on a location chosen from an alert. */
    public void focusOn(double lat, double lng) {
        if (binding == null || (lat == 0.0 && lng == 0.0)) {
            return;
        }
        binding.mapView.getController().setZoom(17.0);
        binding.mapView.getController().animateTo(new GeoPoint(lat, lng));
    }

    private void showOpenSettingsDialog(int title, int message) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + requireContext().getPackageName()));
                    startActivity(intent);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showMessage(String message) {
        if (binding != null) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            binding.mapView.onResume();
            if (locationOverlay != null && isSystemLocationEnabled()) {
                try {
                    if (!locationOverlay.isMyLocationEnabled()) {
                        locationOverlay.enableMyLocation();
                    }
                } catch (Exception ignored) {
                    // Permission may have been revoked while backgrounded.
                }
            }
            timeHandler.post(timeRunnable);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        timeHandler.removeCallbacks(timeRunnable);
        if (binding != null) {
            binding.mapView.onPause();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        timeHandler.removeCallbacks(timeRunnable);
        if (locationOverlay != null) {
            locationOverlay.disableFollowLocation();
            locationOverlay.disableMyLocation();
            locationOverlay = null;
        }
        if (binding != null) {
            binding.mapView.onDetach();
        }
        binding = null;
    }
}
