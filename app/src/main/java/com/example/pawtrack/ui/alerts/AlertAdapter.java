package com.example.pawtrack.ui.alerts;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ItemAlertBinding;
import com.example.pawtrack.model.AlertItem;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.GeoUtils;

import java.util.ArrayList;
import java.util.List;

/** Alert history rows. */
public class AlertAdapter extends RecyclerView.Adapter<AlertAdapter.ViewHolder> {

    public interface Listener {
        void onViewLocation(AlertItem alert);
    }

    private final List<AlertItem> alerts = new ArrayList<>();
    private final Listener listener;

    public AlertAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<AlertItem> list) {
        alerts.clear();
        if (list != null) {
            alerts.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemAlertBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(alerts.get(position));
    }

    @Override
    public int getItemCount() {
        return alerts.size();
    }

    class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemAlertBinding binding;

        ViewHolder(ItemAlertBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(AlertItem alert) {
            Context context = binding.getRoot().getContext();
            int titleRes = titleForType(context, alert.type);
            binding.tvTitle.setText(titleRes);
            binding.tvMessage.setText(alert.message);
            binding.tvTime.setText(GeoUtils.timeAgo(context, alert.timestamp));
            binding.imgIcon.setImageResource(iconForType(alert.type));
            binding.imgIcon.setContentDescription(context.getString(titleRes));

            boolean teal = Constants.ALERT_GEOFENCE_ENTER.equals(alert.type)
                    || Constants.ALERT_GEOFENCE_EXIT.equals(alert.type)
                    || Constants.ALERT_CHARGING_STARTED.equals(alert.type)
                    || Constants.ALERT_CHARGING_STOPPED.equals(alert.type);
            binding.imgIcon.setBackgroundResource(teal
                    ? R.drawable.bg_circle_teal_container
                    : R.drawable.bg_circle_orange_container);
            binding.imgIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(
                    context, teal ? R.color.teal_secondary : R.color.orange_primary)));

            boolean hasLocation = alert.hasLocation();
            binding.btnLocation.setVisibility(hasLocation ? View.VISIBLE : View.GONE);
            binding.btnLocation.setOnClickListener(v -> listener.onViewLocation(alert));
            binding.getRoot().setOnClickListener(hasLocation
                    ? v -> listener.onViewLocation(alert) : null);
        }

        private int titleForType(Context context, String type) {
            if (type == null) {
                return R.string.notification_title_generic;
            }
            switch (type) {
                case Constants.ALERT_GEOFENCE_ENTER:
                case Constants.ALERT_GEOFENCE_EXIT:
                    return R.string.alert_type_geofence;
                case Constants.ALERT_LOW_BATTERY:
                    return R.string.alert_type_battery;
                case Constants.ALERT_OFFLINE:
                    return R.string.alert_type_offline;
                case Constants.ALERT_CHARGING_STARTED:
                case Constants.ALERT_CHARGING_STOPPED:
                    return R.string.alert_type_charging;
                default:
                    return R.string.notification_title_generic;
            }
        }

        private int iconForType(String type) {
            if (type == null) {
                return R.drawable.ic_alert;
            }
            switch (type) {
                case Constants.ALERT_GEOFENCE_ENTER:
                case Constants.ALERT_GEOFENCE_EXIT:
                    return R.drawable.ic_geofence;
                case Constants.ALERT_LOW_BATTERY:
                    return R.drawable.ic_battery;
                case Constants.ALERT_OFFLINE:
                    return R.drawable.ic_cloud_off;
                case Constants.ALERT_CHARGING_STARTED:
                case Constants.ALERT_CHARGING_STOPPED:
                    return R.drawable.ic_charging;
                default:
                    return R.drawable.ic_alert;
            }
        }
    }
}
