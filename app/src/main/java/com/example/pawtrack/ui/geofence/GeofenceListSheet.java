package com.example.pawtrack.ui.geofence;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.pawtrack.databinding.SheetGeofenceListBinding;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.viewmodel.GeofenceViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

/** Bottom sheet listing all safe zones with edit/delete/active controls. */
public class GeofenceListSheet extends BottomSheetDialogFragment {

    public static final String RESULT_EDIT = "geofence_edit";
    public static final String KEY_ID = "id";
    public static final String KEY_NAME = "name";
    public static final String KEY_LAT = "lat";
    public static final String KEY_LNG = "lng";
    public static final String KEY_RADIUS = "radius";
    public static final String KEY_ENTER = "enter";
    public static final String KEY_EXIT = "exit";

    private SheetGeofenceListBinding binding;
    private GeofenceViewModel viewModel;
    private GeofenceAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SheetGeofenceListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(GeofenceViewModel.class);

        adapter = new GeofenceAdapter(new GeofenceAdapter.Listener() {
            @Override
            public void onEdit(GeoFence fence) {
                Bundle result = new Bundle();
                result.putString(KEY_ID, fence.id);
                result.putString(KEY_NAME, fence.name);
                result.putDouble(KEY_LAT, fence.lat);
                result.putDouble(KEY_LNG, fence.lng);
                result.putDouble(KEY_RADIUS, fence.radius);
                result.putBoolean(KEY_ENTER, fence.notifyOnEnter);
                result.putBoolean(KEY_EXIT, fence.notifyOnExit);
                getParentFragmentManager().setFragmentResult(RESULT_EDIT, result);
                dismiss();
            }

            @Override
            public void onDelete(GeoFence fence) {
                confirmDelete(fence);
            }

            @Override
            public void onToggle(GeoFence fence, boolean active) {
                viewModel.setActive(fence, active);
            }
        });

        binding.recyclerZones.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recyclerZones.setAdapter(adapter);

        viewModel.getGeofences().observe(getViewLifecycleOwner(), this::onFences);
        viewModel.getError().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
        viewModel.getInfo().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
    }

    private void onFences(List<GeoFence> list) {
        adapter.submit(list);
        boolean empty = list == null || list.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recyclerZones.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void confirmDelete(GeoFence fence) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(com.example.pawtrack.R.string.delete_zone_confirm_title)
                .setMessage(getString(com.example.pawtrack.R.string.delete_zone_confirm_message,
                        fence.name))
                .setNegativeButton(com.example.pawtrack.R.string.action_cancel, null)
                .setPositiveButton(com.example.pawtrack.R.string.action_delete,
                        (dialog, which) -> viewModel.delete(fence))
                .show();
    }

    private void showMessage(String message) {
        if (binding != null) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof BottomSheetDialog) {
            View sheet = getDialog().findViewById(
                    com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
