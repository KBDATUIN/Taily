package com.example.pawtrack.ui.pets;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ItemMyPetBinding;
import com.example.pawtrack.model.DeviceInfo;
import com.example.pawtrack.utils.GlideUtils;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

/** Rows for every pet attached to the signed-in/demo account. */
public class PetAdapter extends RecyclerView.Adapter<PetAdapter.ViewHolder> {

    public interface Listener {
        void onSelect(DeviceInfo pet);
        void onPhoto(DeviceInfo pet);
        void onRename(DeviceInfo pet);
        void onStatus(DeviceInfo pet);
        void onRemove(DeviceInfo pet);
    }

    private final List<DeviceInfo> pets = new ArrayList<>();
    private final Listener listener;
    private String selectedId;

    public PetAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<DeviceInfo> list, String selected) {
        pets.clear();
        if (list != null) {
            pets.addAll(list);
        }
        selectedId = selected;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemMyPetBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(pets.get(position));
    }

    @Override
    public int getItemCount() {
        return pets.size();
    }

    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemMyPetBinding binding;
        private DeviceInfo pet;

        ViewHolder(ItemMyPetBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(DeviceInfo pet) {
            this.pet = pet;
            Context context = binding.getRoot().getContext();
            binding.tvPetName.setText(pet.name);
            binding.tvDeviceId.setText(context.getString(
                    R.string.device_id_format, pet.deviceId));
            boolean selected = selectedId != null && selectedId.equals(pet.deviceId);
            binding.tvSelected.setVisibility(selected ? android.view.View.VISIBLE
                    : android.view.View.GONE);
            GlideUtils.loadPetPhoto(binding.imgPet, pet);

            MaterialCardView card = binding.getRoot();
            card.setStrokeColor(ContextCompat.getColor(context, selected
                    ? R.color.orange_primary : R.color.outline_variant_light));
            float density = context.getResources().getDisplayMetrics().density;
            card.setStrokeWidth(Math.round((selected ? 2f : 1f) * density));

            binding.getRoot().setOnClickListener(v -> listener.onSelect(pet));
            binding.btnMore.setOnClickListener(this::showActions);
        }

        private void showActions(android.view.View anchor) {
            if (pet == null) {
                return;
            }
            DeviceInfo currentPet = pet;
            PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
            menu.inflate(R.menu.pet_item_menu);
            menu.setOnMenuItemClickListener(item -> {
                int id = item.getItemId();
                if (id == R.id.pet_action_photo) {
                    listener.onPhoto(currentPet);
                    return true;
                }
                if (id == R.id.pet_action_rename) {
                    listener.onRename(currentPet);
                    return true;
                }
                if (id == R.id.pet_action_status) {
                    listener.onStatus(currentPet);
                    return true;
                }
                if (id == R.id.pet_action_remove) {
                    listener.onRemove(currentPet);
                    return true;
                }
                return false;
            });
            menu.show();
        }
    }
}
