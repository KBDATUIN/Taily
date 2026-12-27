package com.example.pawtrack.ui.geofence;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.FragmentGeofenceBinding;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.MapUtils;
import com.example.pawtrack.utils.SessionManager;
import com.example.pawtrack.viewmodel.GeofenceViewModel;
import com.google.android.material.snackbar.Snackbar;

import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
import java.util.List;

/**
 * Safe zone editor: tap the map, set a radius and enter/exit alerts.
 */
public class GeofenceFragment extends Fragment {

    private static final float SHEET_COLLAPSED_FRACTION = 0.38f;
    private static final float SHEET_EXPANDED_FRACTION = 0.78f;
    private static final long SHEET_ANIM_MS = 220L;

    private FragmentGeofenceBinding binding;
    private GeofenceViewModel viewModel;
    private SessionManager session;

    private final List<GeoFence> fences = new ArrayList<>();
    private final List<Polygon> drawnFences = new ArrayList<>();
    private GeoFence editingFence;
    private GeoPoint selectedCenter;
    private Polygon previewCircle;
    private Marker petMarker;
    private boolean centeredOnPet;
    private boolean pendingReset;
    private boolean sheetOpen = true;
    private boolean sheetExpanded;
    private int sheetParentWidth;
    private int collapsedHeight;
    private int expandedHeight;
    private ValueAnimator sheetAnimator;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentGeofenceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(GeofenceViewModel.class);
        session = SessionManager.get();

        setupMap();
        setupListeners();
        setupObservers();
        updateSheetControls();
        view.addOnLayoutChangeListener((v, left, top, right, bottom,
                                        oldLeft, oldTop, oldRight, oldBottom) ->
                updateSheetMetrics());
        updateSheetMetrics();
    }

    private void setupMap() {
        MapView map = binding.mapView;
        MapUtils.configureMap(map);
        MapUtils.applyMapType(map, session.getMapType());
        map.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override
            public boolean singleTapConfirmedHelper(GeoPoint p) {
                selectCenter(p);
                return true;
            }

            @Override
            public boolean longPressHelper(GeoPoint p) {
                return false;
            }
        }));

        session.getMapTypeLiveData().observe(getViewLifecycleOwner(), type ->
                MapUtils.applyMapType(binding.mapView, type));
    }

    private void setupListeners() {
        binding.radiusSlider.addOnChangeListener((slider, value, fromUser) -> {
            binding.tvRadiusValue.setText(
                    GeoUtils.formatRadius(requireContext(), value));
            updatePreview();
        });
        binding.tvRadiusValue.setText(GeoUtils.formatRadius(requireContext(),
                binding.radiusSlider.getValue()));
        binding.btnSaveZone.setOnClickListener(v -> saveZone());
        binding.btnManageZones.setOnClickListener(v ->
                new GeofenceListSheet().show(getParentFragmentManager(), "geofence_list"));
        binding.btnToggleSheet.setOnClickListener(v -> toggleSheet());
        binding.btnCloseEditor.setOnClickListener(v -> closeEditor());
        binding.fabAddZone.setOnClickListener(v -> onAddZoneClick());

        getParentFragmentManager().setFragmentResultListener(
                GeofenceListSheet.RESULT_EDIT, getViewLifecycleOwner(), (key, bundle) -> {
                    String id = bundle.getString(GeofenceListSheet.KEY_ID, "");
                    for (GeoFence fence : fences) {
                        if (fence.id.equals(id)) {
                            loadForEdit(fence);
                            return;
                        }
                    }
                });
    }

    private void setupObservers() {
        viewModel.getGeofences().observe(getViewLifecycleOwner(), list -> {
            fences.clear();
            if (list != null) {
                fences.addAll(list);
            }
            drawFences();
        });
        viewModel.getLive().observe(getViewLifecycleOwner(), this::onLiveUpdate);
        viewModel.getSaving().observe(getViewLifecycleOwner(), saving -> {
            boolean busy = Boolean.TRUE.equals(saving);
            binding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnSaveZone.setEnabled(!busy);
        });
        viewModel.getError().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                pendingReset = false;
                showMessage(message);
                viewModel.clearMessages();
            }
        });
        viewModel.getInfo().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
                if (pendingReset) {
                    pendingReset = false;
                    resetForm();
                    closeEditor();
                }
            }
        });
    }

    private void drawFences() {
        if (binding == null) {
            return;
        }
        for (Polygon polygon : drawnFences) {
            binding.mapView.getOverlays().remove(polygon);
        }
        drawnFences.clear();
        for (GeoFence fence : fences) {
            Polygon circle = MapUtils.fenceCircle(requireContext(), fence, false);
            drawnFences.add(circle);
            binding.mapView.getOverlays().add(circle);
        }
        if (petMarker != null) {
            binding.mapView.getOverlays().remove(petMarker);
            binding.mapView.getOverlays().add(petMarker);
        }
        if (previewCircle != null) {
            binding.mapView.getOverlays().remove(previewCircle);
            binding.mapView.getOverlays().add(previewCircle);
        }
        binding.mapView.invalidate();
    }

    private void onLiveUpdate(@Nullable LocationPayload payload) {
        if (binding == null || payload == null || !payload.hasValidGps()) {
            return;
        }
        GeoPoint point = new GeoPoint(payload.lat, payload.lng);
        if (petMarker == null) {
            petMarker = MapUtils.createPetMarker(binding.mapView, requireContext(),
                    getString(R.string.app_name));
            binding.mapView.getOverlays().add(petMarker);
        }
        petMarker.setPosition(point);
        if (!centeredOnPet) {
            centeredOnPet = true;
            binding.mapView.getController().setZoom(16.5);
            binding.mapView.getController().animateTo(point);
        }
        binding.mapView.invalidate();
    }

    private void selectCenter(GeoPoint point) {
        selectedCenter = point;
        updatePreview();
        binding.tvHelper.setText(R.string.zone_center_selected);
    }

    private void updatePreview() {
        if (binding == null) {
            return;
        }
        if (previewCircle != null) {
            binding.mapView.getOverlays().remove(previewCircle);
            previewCircle = null;
        }
        if (selectedCenter != null) {
            GeoFence preview = new GeoFence("", "", selectedCenter.getLatitude(),
                    selectedCenter.getLongitude(), binding.radiusSlider.getValue());
            previewCircle = MapUtils.fenceCircle(requireContext(), preview, true);
            binding.mapView.getOverlays().add(previewCircle);
        }
        binding.mapView.invalidate();
    }

    private void updateSheetMetrics() {
        if (binding == null) {
            return;
        }
        View root = binding.getRoot();
        int width = root.getWidth();
        int height = root.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        if (width == sheetParentWidth && collapsedHeight > 0) {
            return;
        }
        sheetParentWidth = width;
        collapsedHeight = Math.max(1, Math.round(height * SHEET_COLLAPSED_FRACTION));
        expandedHeight = Math.max(collapsedHeight,
                Math.round(height * SHEET_EXPANDED_FRACTION));
        if (sheetOpen) {
            applySheetHeight(sheetExpanded ? expandedHeight : collapsedHeight, false);
        }
    }

    private void applySheetHeight(int height, boolean animate) {
        if (binding == null) {
            return;
        }
        View sheet = binding.zoneEditorSheet;
        ViewGroup.LayoutParams params = sheet.getLayoutParams();
        cancelSheetAnimator();
        if (!animate) {
            params.height = height;
            sheet.setLayoutParams(params);
            return;
        }
        int start = sheet.getHeight();
        if (start == height) {
            params.height = height;
            sheet.setLayoutParams(params);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofInt(start, height);
        animator.setDuration(SHEET_ANIM_MS);
        animator.setInterpolator(new FastOutSlowInInterpolator());
        animator.addUpdateListener(a -> {
            params.height = (int) a.getAnimatedValue();
            sheet.setLayoutParams(params);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (sheetAnimator != animation) {
                    return;
                }
                sheetAnimator = null;
                params.height = height;
                sheet.setLayoutParams(params);
            }
        });
        sheetAnimator = animator;
        animator.start();
    }

    private void cancelSheetAnimator() {
        if (sheetAnimator != null) {
            ValueAnimator running = sheetAnimator;
            sheetAnimator = null;
            running.cancel();
        }
    }

    private void updateSheetControls() {
        if (binding == null) {
            return;
        }
        binding.btnToggleSheet.setImageResource(sheetExpanded
                ? R.drawable.ic_expand_less : R.drawable.ic_expand_more);
        binding.btnToggleSheet.setContentDescription(getString(sheetExpanded
                ? R.string.cd_collapse_zone_editor : R.string.cd_expand_zone_editor));
    }

    private void toggleSheet() {
        if (binding == null) {
            return;
        }
        sheetExpanded = !sheetExpanded;
        if (collapsedHeight > 0) {
            applySheetHeight(sheetExpanded ? expandedHeight : collapsedHeight, true);
        }
        if (!sheetExpanded) {
            binding.zoneEditorScroll.scrollTo(0, 0);
        }
        updateSheetControls();
    }

    private void openEditor(boolean expanded) {
        if (binding == null) {
            return;
        }
        View sheet = binding.zoneEditorSheet;
        cancelSheetAnimator();
        sheet.animate().cancel();
        sheetOpen = true;
        sheetExpanded = expanded;
        updateSheetControls();
        binding.fabAddZone.setVisibility(View.GONE);
        int targetHeight = expanded ? expandedHeight : collapsedHeight;
        if (targetHeight > 0) {
            applySheetHeight(targetHeight, false);
        }
        boolean wasHidden = sheet.getVisibility() != View.VISIBLE;
        sheet.setVisibility(View.VISIBLE);
        if (wasHidden) {
            int offset = targetHeight > 0 ? targetHeight : sheet.getHeight();
            sheet.setTranslationY(offset);
            sheet.setAlpha(1f);
        }
        sheet.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(SHEET_ANIM_MS)
                .setInterpolator(new FastOutSlowInInterpolator())
                .start();
        binding.zoneEditorScroll.scrollTo(0, 0);
    }

    private void closeEditor() {
        if (binding == null || !sheetOpen) {
            return;
        }
        cancelSheetAnimator();
        sheetOpen = false;
        sheetExpanded = false;
        View sheet = binding.zoneEditorSheet;
        sheet.animate().cancel();
        sheet.animate()
                .translationY(sheet.getHeight())
                .alpha(0f)
                .setDuration(SHEET_ANIM_MS)
                .setInterpolator(new FastOutSlowInInterpolator())
                .withEndAction(() -> {
                    if (binding == null || sheetOpen) {
                        return;
                    }
                    sheet.setVisibility(View.GONE);
                    sheet.setTranslationY(0f);
                    sheet.setAlpha(1f);
                    binding.fabAddZone.setVisibility(View.VISIBLE);
                })
                .start();
    }

    private void onAddZoneClick() {
        if (editingFence != null) {
            resetForm();
        }
        openEditor(false);
    }

    private void saveZone() {
        String name = binding.etZoneName.getText() == null
                ? "" : binding.etZoneName.getText().toString().trim();
        if (name.isEmpty()) {
            binding.etZoneName.setError(getString(R.string.error_zone_name));
            return;
        }
        binding.etZoneName.setError(null);
        if (selectedCenter == null) {
            showMessage(getString(R.string.error_zone_center));
            return;
        }
        double radius = binding.radiusSlider.getValue();
        boolean enter = binding.switchEnter.isChecked();
        boolean exit = binding.switchExit.isChecked();
        pendingReset = true;
        if (editingFence != null) {
            viewModel.updateFence(editingFence, name, selectedCenter.getLatitude(),
                    selectedCenter.getLongitude(), radius, enter, exit);
        } else {
            viewModel.addFence(name, selectedCenter.getLatitude(),
                    selectedCenter.getLongitude(), radius, enter, exit);
        }
    }

    private void loadForEdit(GeoFence fence) {
        editingFence = fence;
        selectedCenter = new GeoPoint(fence.lat, fence.lng);
        binding.tvZoneEditorTitle.setText(R.string.zone_editor_edit);
        binding.btnSaveZone.setText(R.string.action_update_zone);
        binding.btnSaveZone.setIconResource(R.drawable.ic_edit);
        binding.etZoneName.setText(fence.name);
        binding.etZoneName.setError(null);
        float radius = Math.round(fence.radius / 5f) * 5f;
        radius = Math.max(20, Math.min(500, radius));
        binding.radiusSlider.setValue(radius);
        binding.switchEnter.setChecked(fence.notifyOnEnter);
        binding.switchExit.setChecked(fence.notifyOnExit);
        binding.tvRadiusValue.setText(GeoUtils.formatRadius(requireContext(), radius));
        binding.tvHelper.setText(R.string.zone_center_selected);
        updatePreview();
        binding.mapView.getController().setZoom(16.5);
        binding.mapView.getController().animateTo(selectedCenter);
        openEditor(true);
    }

    private void resetForm() {
        editingFence = null;
        selectedCenter = null;
        binding.tvZoneEditorTitle.setText(R.string.zone_editor_new);
        binding.btnSaveZone.setText(R.string.action_save_zone);
        binding.btnSaveZone.setIconResource(R.drawable.ic_add);
        binding.etZoneName.setText("");
        binding.etZoneName.setError(null);
        binding.radiusSlider.setValue(100f);
        binding.switchEnter.setChecked(true);
        binding.switchExit.setChecked(true);
        binding.tvRadiusValue.setText(GeoUtils.formatRadius(requireContext(), 100));
        binding.tvHelper.setText(R.string.geofence_helper);
        updatePreview();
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
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (binding != null) {
            binding.mapView.onPause();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        cancelSheetAnimator();
        if (binding != null) {
            binding.zoneEditorSheet.animate().cancel();
            binding.mapView.onDetach();
        }
        binding = null;
    }
}
