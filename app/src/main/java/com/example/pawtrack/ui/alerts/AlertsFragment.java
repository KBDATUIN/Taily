package com.example.pawtrack.ui.alerts;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.FragmentAlertsBinding;
import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.ui.main.MainActivity;
import com.example.pawtrack.viewmodel.AlertsViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

/** Alert history plus entry points to notification preferences. */
public class AlertsFragment extends Fragment {

    private FragmentAlertsBinding binding;
    private AlertsViewModel viewModel;
    private AlertAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAlertsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(AlertsViewModel.class);

        adapter = new AlertAdapter(this::openAlertLocation);
        binding.recyclerAlerts.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recyclerAlerts.setAdapter(adapter);

        binding.btnClear.setOnClickListener(v -> confirmClear());

        viewModel.getAlerts().observe(getViewLifecycleOwner(), this::onAlerts);
    }

    private void onAlerts(List<AlertItem> alerts) {
        adapter.submit(alerts);
        boolean empty = alerts == null || alerts.isEmpty();
        binding.emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recyclerAlerts.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.tvCount.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (!empty) {
            binding.tvCount.setText(getResources().getQuantityString(
                    R.plurals.alerts_count, alerts.size(), alerts.size()));
        }
        binding.btnClear.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.btnClear.setEnabled(!empty);
        binding.btnClear.setAlpha(empty ? 0.38f : 1f);
    }

    private void openAlertLocation(AlertItem alert) {
        if (alert == null || !alert.hasLocation()) {
            showMessage(getString(R.string.alert_location_unknown));
            return;
        }
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).showLocationOnMap(alert.lat, alert.lng);
        }
    }

    private void confirmClear() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.clear_alerts_confirm_title)
                .setMessage(R.string.clear_alerts_confirm_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_clear_alerts,
                        (dialog, which) -> viewModel.clearAll())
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
