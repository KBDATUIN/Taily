package com.example.pawtrack.ui.settings;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.pawtrack.BuildConfig;
import com.example.pawtrack.R;
import com.example.pawtrack.databinding.FragmentSettingsBinding;
import com.example.pawtrack.repository.AuthRepository;
import com.example.pawtrack.ui.account.AccountSettingsActivity;
import com.example.pawtrack.ui.auth.LoginActivity;
import com.example.pawtrack.ui.devices.AddDeviceActivity;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.GlideUtils;
import com.example.pawtrack.utils.SessionManager;
import com.example.pawtrack.viewmodel.SettingsViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;

/** Settings overview: compact account and pet shortcuts, preferences and logout. */
public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;
    private SettingsViewModel viewModel;
    private SessionManager session;

    private interface ChoiceAction {
        void onChosen(int which);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(SettingsViewModel.class);
        session = SessionManager.get();

        bindProfile();
        bindPreferenceValues();
        binding.tvVersion.setText(getString(R.string.version_format, BuildConfig.VERSION_NAME));
        binding.demoCard.setVisibility(session.isDemoMode() ? View.VISIBLE : View.GONE);
        if (isAccountSample()) {
            binding.tvDemoNote.setText(R.string.demo_note_account);
            binding.demoCard.setOnClickListener(v -> confirmConnectRealTracker());
        }

        setupListeners();
        setupObservers();
    }

    private boolean isAccountSample() {
        if (!session.isDemoMode()) {
            return false;
        }
        try {
            return FirebaseAuth.getInstance().getCurrentUser() != null;
        } catch (Exception e) {
            return false;
        }
    }

    private void confirmConnectRealTracker() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.connect_real_tracker_title)
                .setMessage(R.string.connect_real_tracker_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_continue, (dialog, which) -> {
                    new AuthRepository(requireContext()).exitSampleMode();
                    startActivity(new Intent(requireContext(), AddDeviceActivity.class));
                    requireActivity().recreate();
                })
                .show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            bindProfile();
        }
    }

    private void bindProfile() {
        String name = session.getDisplayName();
        String email = session.getEmail();
        if (name == null || name.isEmpty()) {
            name = email == null || email.isEmpty() ? getString(R.string.app_name) : email;
        }
        binding.tvProfileName.setText(name);
        binding.tvEmail.setText(email);
        GlideUtils.loadProfilePhoto(binding.ivProfilePhoto, session.getPhotoUrl(),
                binding.ivProfilePaw);
    }

    private void bindPreferenceValues() {
        binding.tvUnits.setText(Constants.UNITS_MILES.equals(viewModel.getUnits())
                ? R.string.unit_miles_short : R.string.unit_km_short);
        binding.tvMapType.setText(mapTypeLabel(viewModel.getMapType()));
        binding.tvTheme.setText(themeLabel(viewModel.getTheme()));
    }

    private void setupListeners() {
        binding.cardAccountSummary.setOnClickListener(v -> openAccountSettings());
        binding.btnAccountEdit.setOnClickListener(v -> openAccountSettings());
        binding.rowUnits.setOnClickListener(v -> chooseUnits());
        binding.rowMapType.setOnClickListener(v -> chooseMapType());
        binding.rowTheme.setOnClickListener(v -> chooseTheme());
        binding.rowNotifications.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), NotificationSettingsActivity.class)));
        binding.btnLogout.setOnClickListener(v -> confirmLogout());
    }

    private void setupObservers() {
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

    private void openAccountSettings() {
        startActivity(new Intent(requireContext(), AccountSettingsActivity.class));
    }

    private void chooseUnits() {
        boolean miles = Constants.UNITS_MILES.equals(viewModel.getUnits());
        String[] labels = {getString(R.string.unit_km), getString(R.string.unit_miles)};
        showChoiceDialog(R.string.units, labels, miles ? 1 : 0, which -> {
            viewModel.setUnits(which == 1 ? Constants.UNITS_MILES : Constants.UNITS_KM);
            bindPreferenceValues();
        });
    }

    private void chooseMapType() {
        String current = viewModel.getMapType();
        String[] labels = {getString(R.string.map_normal), getString(R.string.map_satellite),
                getString(R.string.map_terrain)};
        int checked = Constants.MAP_SATELLITE.equals(current) ? 1
                : Constants.MAP_TERRAIN.equals(current) ? 2 : 0;
        showChoiceDialog(R.string.map_type, labels, checked, which -> {
            String value = which == 1 ? Constants.MAP_SATELLITE
                    : which == 2 ? Constants.MAP_TERRAIN : Constants.MAP_NORMAL;
            viewModel.setMapType(value);
            bindPreferenceValues();
        });
    }

    private void chooseTheme() {
        String current = viewModel.getTheme();
        String[] labels = {getString(R.string.theme_system), getString(R.string.theme_light),
                getString(R.string.theme_dark)};
        int checked = Constants.THEME_LIGHT.equals(current) ? 1
                : Constants.THEME_DARK.equals(current) ? 2 : 0;
        showChoiceDialog(R.string.dark_mode, labels, checked, which -> {
            String value = which == 1 ? Constants.THEME_LIGHT
                    : which == 2 ? Constants.THEME_DARK : Constants.THEME_SYSTEM;
            viewModel.setTheme(value);
            bindPreferenceValues();
        });
    }

    private void showChoiceDialog(int title, String[] labels, int checked, ChoiceAction action) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    action.onChosen(which);
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private int mapTypeLabel(String mapType) {
        if (Constants.MAP_SATELLITE.equals(mapType)) {
            return R.string.map_satellite;
        }
        if (Constants.MAP_TERRAIN.equals(mapType)) {
            return R.string.map_terrain;
        }
        return R.string.map_normal;
    }

    private int themeLabel(String theme) {
        if (Constants.THEME_LIGHT.equals(theme)) {
            return R.string.theme_light;
        }
        if (Constants.THEME_DARK.equals(theme)) {
            return R.string.theme_dark;
        }
        return R.string.theme_system;
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.logout_confirm_title)
                .setMessage(R.string.logout_confirm_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_logout, (dialog, which) -> {
                    viewModel.logout();
                    Intent intent = new Intent(requireContext(), LoginActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    if (getActivity() != null) {
                        getActivity().finish();
                    }
                })
                .show();
    }

    private void showMessage(String message) {
        if (binding != null) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
