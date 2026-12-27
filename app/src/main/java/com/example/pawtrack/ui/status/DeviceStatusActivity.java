package com.example.pawtrack.ui.status;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityDeviceStatusBinding;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.model.LocationPayload;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.GeoUtils;
import com.example.pawtrack.utils.GlideUtils;
import com.example.pawtrack.utils.SessionManager;
import com.example.pawtrack.viewmodel.DeviceStatusViewModel;
import com.google.android.material.snackbar.Snackbar;

/** Battery, signal, firmware, interval and "find my pet" controls. */
public class DeviceStatusActivity extends AppCompatActivity {

    private ActivityDeviceStatusBinding binding;
    private DeviceStatusViewModel viewModel;
    private String deviceId;
    private boolean bindingInterval;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDeviceStatusBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        deviceId = getIntent().getStringExtra(Constants.EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }

        viewModel = new ViewModelProvider(this).get(DeviceStatusViewModel.class);
        viewModel.start(deviceId);

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.tvInfoDeviceId.setText(deviceId);
        binding.tvDemoNote.setVisibility(
                SessionManager.get().isDemoMode() ? View.VISIBLE : View.GONE);

        binding.btnFind.setOnClickListener(v -> viewModel.findMyPet(true));
        binding.btnStop.setOnClickListener(v -> viewModel.findMyPet(false));
        setupIntervalChips();

        viewModel.getPetInfo().observe(this, this::bindPet);
        viewModel.getLive().observe(this, this::bindLive);
        viewModel.getFirmware().observe(this, firmware -> {
            boolean unknown = TextUtils.isEmpty(firmware) || "Unknown".equalsIgnoreCase(firmware);
            binding.tvFirmware.setText(unknown ? getString(R.string.firmware_unknown) : firmware);
        });
        viewModel.getUpdateInterval().observe(this, this::bindInterval);
        viewModel.getSendingCommand().observe(this, sending -> {
            boolean busy = Boolean.TRUE.equals(sending);
            binding.progress.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnFind.setEnabled(!busy);
            binding.btnStop.setEnabled(!busy);
        });
        viewModel.getMessage().observe(this, message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
        viewModel.getError().observe(this, message -> {
            if (message != null && !message.isEmpty()) {
                showMessage(message);
                viewModel.clearMessages();
            }
        });
    }

    private void setupIntervalChips() {
        binding.chipGroupInterval.setOnCheckedChangeListener((group, checkedId) -> {
            if (bindingInterval || checkedId == View.NO_ID) {
                return;
            }
            int seconds;
            if (checkedId == R.id.chip_10) {
                seconds = 10;
            } else if (checkedId == R.id.chip_30) {
                seconds = 30;
            } else if (checkedId == R.id.chip_60) {
                seconds = 60;
            } else if (checkedId == R.id.chip_300) {
                seconds = 300;
            } else {
                return;
            }
            viewModel.setUpdateInterval(seconds);
        });
    }

    private void bindPet(DeviceInfo pet) {
        if (pet == null) {
            binding.tvName.setText(R.string.loading);
            GlideUtils.loadPetPhoto(binding.imgPhoto, null);
            return;
        }
        binding.tvName.setText(pet.name);
        binding.tvDeviceId.setText(pet.deviceId);
        GlideUtils.loadPetPhoto(binding.imgPhoto, pet);
    }

    private void bindLive(LocationPayload payload) {
        if (payload == null) {
            binding.tvBattery.setText("--");
            binding.tvCharging.setText(R.string.no_status_data);
            binding.tvSignal.setText("--");
            binding.tvSatellites.setText("--");
            binding.tvLastSync.setText(R.string.never);
            binding.chipStatus.setText(R.string.status_offline);
            binding.chipStatus.setBackgroundResource(R.drawable.bg_chip_offline);
            binding.chipStatus.setTextColor(ContextCompat.getColor(this,
                    R.color.status_offline_text));
            binding.batteryBar.setProgressCompat(0, false);
            return;
        }
        boolean online = GeoUtils.isOnline(payload);
        binding.chipStatus.setText(online ? R.string.status_online : R.string.status_offline);
        binding.chipStatus.setBackgroundResource(online
                ? R.drawable.bg_chip_online : R.drawable.bg_chip_offline);
        binding.chipStatus.setTextColor(ContextCompat.getColor(this, online
                ? R.color.status_online_text : R.color.status_offline_text));

        int battery = Math.max(0, Math.min(100, payload.battery));
        binding.batteryBar.setProgressCompat(battery, true);
        binding.batteryBar.setIndicatorColor(ContextCompat.getColor(this,
                battery >= 40 ? R.color.success_green
                        : battery >= 20 ? R.color.amber_warning : R.color.error_red));
        binding.tvBattery.setText(getString(R.string.value_battery, payload.battery));
        binding.tvCharging.setText(payload.charging
                ? R.string.status_charging : R.string.status_on_battery);
        binding.tvSignal.setText(getString(R.string.value_signal, payload.signal));
        binding.tvSatellites.setText(getString(R.string.value_satellites, payload.satellites));
        binding.tvLastSync.setText(GeoUtils.timeAgo(this, payload.timestampMs()));
    }

    private void bindInterval(Integer seconds) {
        if (seconds == null) {
            return;
        }
        int chipId;
        if (seconds <= 10) {
            chipId = R.id.chip_10;
        } else if (seconds <= 30) {
            chipId = R.id.chip_30;
        } else if (seconds <= 60) {
            chipId = R.id.chip_60;
        } else {
            chipId = R.id.chip_300;
        }
        bindingInterval = true;
        binding.chipGroupInterval.check(chipId);
        bindingInterval = false;
    }

    private void showMessage(String message) {
        Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
    }
}
