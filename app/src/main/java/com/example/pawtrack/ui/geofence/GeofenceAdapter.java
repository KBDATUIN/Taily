package com.example.pawtrack.ui.geofence;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ItemGeofenceBinding;
import com.example.pawtrack.model.GeoFence;
import com.example.pawtrack.utils.GeoUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Rows in the safe-zone management sheet. */
public class GeofenceAdapter extends RecyclerView.Adapter<GeofenceAdapter.ViewHolder> {

    public interface Listener {
        void onEdit(GeoFence fence);

        void onDelete(GeoFence fence);

        void onToggle(GeoFence fence, boolean active);
    }

    private final List<GeoFence> fences = new ArrayList<>();
    private final Listener listener;

    public GeofenceAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<GeoFence> list) {
        fences.clear();
        if (list != null) {
            fences.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemGeofenceBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(fences.get(position));
    }

    @Override
    public int getItemCount() {
        return fences.size();
    }

    class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemGeofenceBinding binding;

        ViewHolder(ItemGeofenceBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(GeoFence fence) {
            Context context = binding.getRoot().getContext();
            binding.tvName.setText(fence.name);
            binding.tvCoordinates.setText(String.format(Locale.US, "%.5f, %.5f",
                    fence.lat, fence.lng));
            binding.tvRadius.setText(context.getString(R.string.zone_meta_format,
                    context.getString(R.string.zone_radius_format,
                            GeoUtils.formatRadius(context, fence.radius)),
                    context.getString(alertLabel(fence))));

            binding.switchActive.setOnCheckedChangeListener(null);
            binding.switchActive.setChecked(fence.active);
            binding.switchActive.setOnCheckedChangeListener((button, checked) ->
                    listener.onToggle(fence, checked));

            binding.btnEdit.setOnClickListener(v -> listener.onEdit(fence));
            binding.btnDelete.setOnClickListener(v -> listener.onDelete(fence));
        }

        private int alertLabel(GeoFence fence) {
            if (fence.notifyOnEnter && fence.notifyOnExit) {
                return R.string.alerts_enter_exit;
            }
            if (fence.notifyOnEnter) {
                return R.string.alerts_enter_only;
            }
            if (fence.notifyOnExit) {
                return R.string.alerts_exit_only;
            }
            return R.string.alerts_none;
        }
    }
}
