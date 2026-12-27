package com.example.pawtrack.ui.pets;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.FragmentMyPetBinding;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.ui.devices.AddDeviceActivity;
import com.example.pawtrack.ui.status.DeviceStatusActivity;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.viewmodel.MyPetViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Standalone bottom-navigation screen for every pet on this account. */
public class MyPetFragment extends Fragment {

    private static final String PREFS_PERMISSIONS = "pawtrack_permissions";
    private static final String KEY_MEDIA_ASKED = "media_asked";

    private FragmentMyPetBinding binding;
    private MyPetViewModel viewModel;
    private PetAdapter adapter;
    private String selectedPhotoDeviceId;

    private static String mediaReadPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private final ActivityResultLauncher<String> mediaPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    launchPhotoPicker();
                } else if (shouldShowRequestPermissionRationale(mediaReadPermission())) {
                    showMessage(getString(R.string.photo_permission_needed));
                } else {
                    showOpenSettingsDialog();
                }
            });

    private final ActivityResultLauncher<String> photoPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null && selectedPhotoDeviceId != null) {
                    viewModel.updatePetPhoto(selectedPhotoDeviceId, uri);
                }
            });

    private void requestPhotoWithPermission() {
        if (ContextCompat.checkSelfPermission(requireContext(), mediaReadPermission())
                == PackageManager.PERMISSION_GRANTED) {
            launchPhotoPicker();
            return;
        }
        if (shouldShowRequestPermissionRationale(mediaReadPermission())) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.permission_rationale_photos_title)
                    .setMessage(R.string.permission_rationale_photos_text)
                    .setPositiveButton(R.string.action_allow,
                            (dialog, which) -> launchMediaPermission())
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_PERMISSIONS, android.content.Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_MEDIA_ASKED, false)) {
            showOpenSettingsDialog();
            return;
        }
        launchMediaPermission();
    }

    private void launchMediaPermission() {
        requireActivity()
                .getSharedPreferences(PREFS_PERMISSIONS, android.content.Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_MEDIA_ASKED, true).apply();
        mediaPermission.launch(mediaReadPermission());
    }

    private void launchPhotoPicker() {
        photoPicker.launch("image/*");
    }

    private void showOpenSettingsDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.permission_blocked_title)
                .setMessage(R.string.permission_blocked_text)
                .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + requireContext().getPackageName()));
                    startActivity(intent);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentMyPetBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(MyPetViewModel.class);

        binding.recyclerPets.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new PetAdapter(new PetAdapter.Listener() {
            @Override
            public void onSelect(DeviceInfo pet) {
                viewModel.selectPet(pet.deviceId);
            }

            @Override
            public void onPhoto(DeviceInfo pet) {
                selectedPhotoDeviceId = pet.deviceId;
                requestPhotoWithPermission();
            }

            @Override
            public void onRename(DeviceInfo pet) {
                showRenameDialog(pet);
            }

            @Override
            public void onStatus(DeviceInfo pet) {
                Intent intent = new Intent(requireContext(), DeviceStatusActivity.class);
                intent.putExtra(Constants.EXTRA_DEVICE_ID, pet.deviceId);
                startActivity(intent);
            }

            @Override
            public void onRemove(DeviceInfo pet) {
                confirmRemove(pet);
            }
        });
        binding.recyclerPets.setAdapter(adapter);
        binding.btnAddPet.setOnClickListener(v -> openAddPet());
        binding.btnEmptyAddPet.setOnClickListener(v -> openAddPet());

        setupObservers();
    }

    private void setupObservers() {
        AtomicReference<List<DeviceInfo>> latestList = new AtomicReference<>();
        AtomicReference<String> latestSelected = new AtomicReference<>();

        viewModel.getDevices().observe(getViewLifecycleOwner(), list -> {
            latestList.set(list);
            int size = list == null ? 0 : list.size();
            binding.tvPetCount.setText(getResources()
                    .getQuantityString(R.plurals.pet_count, size, size));
            if (size == 0) {
                showEmptyState();
            } else {
                binding.recyclerPets.setVisibility(View.VISIBLE);
                binding.emptyState.setVisibility(View.GONE);
                binding.btnAddPet.setVisibility(View.VISIBLE);
                if (size == 1 && latestSelected.get() == null) {
                    viewModel.selectPet(list.get(0).deviceId);
                }
            }
            adapter.submit(list, latestSelected.get());
        });
        viewModel.getSelectedDeviceId().observe(getViewLifecycleOwner(), selected -> {
            latestSelected.set(selected);
            adapter.submit(latestList.get(), selected);
        });
        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
        viewModel.getError().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
    }

    private void showEmptyState() {
        binding.recyclerPets.setVisibility(View.GONE);
        binding.emptyState.setVisibility(View.VISIBLE);
        binding.btnAddPet.setVisibility(View.GONE);
    }

    private void openAddPet() {
        startActivity(new Intent(requireContext(), AddDeviceActivity.class));
    }

    private void showRenameDialog(DeviceInfo pet) {
        View content = getLayoutInflater().inflate(R.layout.dialog_rename_pet, null);
        TextInputEditText input = content.findViewById(R.id.input_pet_name);
        input.setText(pet.name);
        input.setSelection(input.length());

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.rename_pet_title)
                .setMessage(pet.deviceId)
                .setView(content)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null)
                .create();
        dialog.setOnShowListener(d -> {
            com.google.android.material.button.MaterialButton positive =
                    (com.google.android.material.button.MaterialButton) dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String name = input.getText() == null ? "" : input.getText().toString().trim();
                if (TextUtils.isEmpty(name) || name.length() > 60) {
                    input.setError(getString(R.string.error_pet_name));
                    return;
                }
                viewModel.updatePetName(pet.deviceId, name);
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private void confirmRemove(DeviceInfo pet) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.remove_pet_title)
                .setMessage(getString(R.string.remove_pet_message, pet.name))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.remove_pet, (dialog, which) ->
                        viewModel.removePet(pet.deviceId))
                .show();
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
