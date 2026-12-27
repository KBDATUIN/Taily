package com.example.pawtrack.utils;

import android.graphics.drawable.Drawable;
import android.util.Base64;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.pawtrack.R;
import com.example.pawtrack.model.DeviceInfo;

import java.io.File;

/** Loads pet photos from a URL (cloud) or a local file (demo). */
public final class GlideUtils {

    private GlideUtils() {
        // Utility class.
    }

    /** Loads the signed-in user's avatar and falls back when no photo is available. */
    public static void loadProfilePhoto(ImageView imageView, String photoUrl, View fallback) {
        if (photoUrl == null || photoUrl.isEmpty()) {
            imageView.setVisibility(View.GONE);
            if (fallback != null) {
                fallback.setVisibility(View.VISIBLE);
            }
            return;
        }
        imageView.setVisibility(View.VISIBLE);
        if (fallback != null) {
            fallback.setVisibility(View.GONE);
        }
        Glide.with(imageView)
                .load(photoUrl)
                .circleCrop()
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                Target<Drawable> target, boolean isFirstResource) {
                        imageView.setVisibility(View.GONE);
                        if (fallback != null) {
                            fallback.setVisibility(View.VISIBLE);
                        }
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(@NonNull Drawable resource, @NonNull Object model,
                                                   Target<Drawable> target, @NonNull DataSource dataSource,
                                                   boolean isFirstResource) {
                        return false;
                    }
                })
                .into(imageView);
    }

    public static void loadPetPhoto(ImageView imageView, DeviceInfo device) {
        String path = device == null ? "" : device.photoUrl;
        if (path != null && path.startsWith("data:")) {
            int comma = path.indexOf(',');
            if (comma > 0) {
                try {
                    byte[] bytes = Base64.decode(path.substring(comma + 1), Base64.NO_WRAP);
                    if (bytes.length > 0) {
                        Glide.with(imageView)
                                .load(bytes)
                                .transform(new CenterCrop(), new RoundedCorners(dp(imageView, 18)))
                                .placeholder(R.drawable.ic_placeholder_pet)
                                .error(R.drawable.ic_placeholder_pet)
                                .into(imageView);
                        return;
                    }
                } catch (IllegalArgumentException e) {
                    // Corrupted data URI; fall through to the placeholder.
                }
            }
            imageView.setImageResource(R.drawable.ic_placeholder_pet);
            return;
        }
        if (path != null && path.startsWith("http")) {
            Glide.with(imageView)
                    .load(path)
                    .transform(new CenterCrop(), new RoundedCorners(dp(imageView, 18)))
                    .placeholder(R.drawable.ic_placeholder_pet)
                    .error(R.drawable.ic_placeholder_pet)
                    .into(imageView);
        } else if (path != null && !path.isEmpty() && new File(path).exists()) {
            Glide.with(imageView)
                    .load(new File(path))
                    .transform(new CenterCrop(), new RoundedCorners(dp(imageView, 18)))
                    .placeholder(R.drawable.ic_placeholder_pet)
                    .error(R.drawable.ic_placeholder_pet)
                    .into(imageView);
        } else {
            imageView.setImageResource(R.drawable.ic_placeholder_pet);
        }
    }

    private static int dp(ImageView view, int dp) {
        return Math.round(dp * view.getResources().getDisplayMetrics().density);
    }
}
