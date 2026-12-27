package com.example.pawtrack.ui.devices;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.databinding.ActivityAddDeviceBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityAddDeviceBinding;
import com.example.pawtrack.viewmodel.AddDeviceViewModel;
import com.google.android.material.snackbar.Snackbar;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import org.json.JSONObject;

/** Pairs a tracker by manual ID or QR scan and stores the pet's photo. */
public class AddDeviceActivity extends AppCompatActivity {

    private static final String PREFS_PERMISSIONS = "pawtrack_permissions";
    private static final String KEY_CAMERA_ASKED = "camera_asked";
    private static final String KEY_MEDIA_ASKED = "media_asked";

    private ActivityAddDeviceBinding binding;
    private AddDeviceViewModel viewModel;
    private Uri selectedPhoto;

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
                if (uri != null) {
                    selectedPhoto = uri;
                    binding.imgPhoto.setImageURI(uri);
                    binding.btnPhoto.setText(R.string.change_photo);
                }
            });

    private static String mediaReadPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private final ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    startScanner();
                } else if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                    showMessage(getString(R.string.camera_permission_needed));
                } else {
                    showOpenSettingsDialog();
                }
            });

    private final ActivityResultLauncher<ScanOptions> scanLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    String deviceId = extractDeviceId(result.getContents());
                    if (!TextUtils.isEmpty(deviceId)) {
                        binding.etDeviceId.setText(deviceId);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddDeviceBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        viewModel = new ViewModelProvider(this).get(AddDeviceViewModel.class);

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.btnPhoto.setOnClickListener(v -> requestPhotoWithPermission());
        binding.imgPhoto.setOnClickListener(v -> requestPhotoWithPermission());
        binding.btnScan.setOnClickListener(v -> requestScanWithPermission());
        binding.btnSave.setOnClickListener(v -> save());

        viewModel.getLoading().observe(this, loading -> {
            boolean busy = Boolean.TRUE.equals(loading);
            binding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnSave.setEnabled(!busy);
            binding.btnScan.setEnabled(!busy);
            binding.btnPhoto.setEnabled(!busy);
            binding.btnSave.setText(busy ? R.string.adding_device : R.string.save_pet);
        });
        viewModel.getError().observe(this, message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
            }
        });
        viewModel.getSuccess().observe(this, success -> {
            if (Boolean.TRUE.equals(success)) {
                setResult(RESULT_OK);
                finish();
            }
        });
    }

    private void requestPhotoWithPermission() {
        String permission = mediaReadPermission();
        if (ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED) {
            launchPhotoPicker();
            return;
        }
        if (shouldShowRequestPermissionRationale(permission)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.permission_rationale_photos_title)
                    .setMessage(R.string.permission_rationale_photos_text)
                    .setPositiveButton(R.string.action_allow,
                            (dialog, which) -> launchMediaPermission())
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_PERMISSIONS, MODE_PRIVATE);
        if (prefs.getBoolean(KEY_MEDIA_ASKED, false)) {
            showOpenSettingsDialog();
            return;
        }
        launchMediaPermission();
    }

    private void launchMediaPermission() {
        getSharedPreferences(PREFS_PERMISSIONS, MODE_PRIVATE)
                .edit().putBoolean(KEY_MEDIA_ASKED, true).apply();
        mediaPermission.launch(mediaReadPermission());
    }

    private void launchPhotoPicker() {
        photoPicker.launch("image/*");
    }

    private void requestScanWithPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startScanner();
            return;
        }
        if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.permission_rationale_camera_title)
                    .setMessage(R.string.permission_rationale_camera_text)
                    .setPositiveButton(R.string.action_allow,
                            (dialog, which) -> launchCameraPermission())
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_PERMISSIONS, MODE_PRIVATE);
        if (prefs.getBoolean(KEY_CAMERA_ASKED, false)) {
            showOpenSettingsDialog();
            return;
        }
        launchCameraPermission();
    }

    private void launchCameraPermission() {
        getSharedPreferences(PREFS_PERMISSIONS, MODE_PRIVATE)
                .edit().putBoolean(KEY_CAMERA_ASKED, true).apply();
        cameraPermission.launch(Manifest.permission.CAMERA);
    }

    private void showOpenSettingsDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.permission_blocked_title)
                .setMessage(R.string.permission_blocked_text)
                .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void startScanner() {
        ScanOptions options = new ScanOptions();
        options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
        options.setPrompt(getString(R.string.qr_prompt));
        options.setBeepEnabled(false);
        options.setOrientationLocked(false);
        scanLauncher.launch(options);
    }

    private void save() {
        String name = binding.etPetName.getText() == null
                ? "" : binding.etPetName.getText().toString().trim();
        String deviceId = binding.etDeviceId.getText() == null
                ? "" : binding.etDeviceId.getText().toString().trim();
        if (TextUtils.isEmpty(name)) {
            binding.etPetName.setError(getString(R.string.error_pet_name));
            return;
        }
        binding.etPetName.setError(null);
        if (TextUtils.isEmpty(deviceId)) {
            binding.etDeviceId.setError(getString(R.string.error_device_id));
            return;
        }
        binding.etDeviceId.setError(null);
        viewModel.addDevice(name, deviceId, selectedPhoto);
    }

    /** Accepts a raw ID, {"deviceId":"PET001"} JSON or a URL with a deviceId parameter. */
    private String extractDeviceId(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (value.startsWith("{")) {
            try {
                JSONObject json = new JSONObject(value);
                String id = json.optString("deviceId", "");
                if (!id.isEmpty()) {
                    return id;
                }
            } catch (Exception ignored) {
            }
        }
        if (value.contains("deviceId=")) {
            try {
                String id = Uri.parse(value).getQueryParameter("deviceId");
                if (id != null && !id.isEmpty()) {
                    return id;
                }
            } catch (Exception ignored) {
            }
        }
        if (value.contains("/")) {
            String[] parts = value.split("/");
            return parts[parts.length - 1];
        }
        return value;
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }
}
