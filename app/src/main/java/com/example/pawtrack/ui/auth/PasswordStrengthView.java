package com.example.pawtrack.ui.auth;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.pawtrack.R;
import com.example.pawtrack.utils.AuthValidators;

/** Segmented password strength meter used by registration and reset screens. */
public class PasswordStrengthView extends LinearLayout {

    private final View[] segments = new View[4];
    private TextView label;

    public PasswordStrengthView(@NonNull Context context) {
        this(context, null);
    }

    public PasswordStrengthView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        setBaselineAligned(false);
        build();
        setPassword("");
    }

    public void setPassword(String password) {
        int score = AuthValidators.passwordStrength(password);
        int color = colorFor(score);
        for (int i = 0; i < segments.length; i++) {
            segments[i].setBackgroundColor(i < score ? color : trackColor());
        }
        if (password == null || password.isEmpty()) {
            label.setText(R.string.password_strength_empty);
            label.setTextColor(resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
        } else {
            label.setText(getContext().getString(R.string.password_strength_value, labelFor(score)));
            label.setTextColor(color);
        }
    }

    private void build() {
        TextView header = new TextView(getContext());
        header.setText(R.string.password_strength_label);
        header.setTextAppearance(getContext(), R.style.TextAppearance_PawTrack_Caption);
        header.setTextColor(resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
        addView(header);

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams rowParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(6);
        row.setLayoutParams(rowParams);
        for (int i = 0; i < segments.length; i++) {
            View segment = new View(getContext());
            LinearLayout.LayoutParams params = new LayoutParams(0, dp(4), 1f);
            if (i > 0) {
                params.leftMargin = dp(4);
            }
            params.topMargin = 0;
            segment.setLayoutParams(params);
            segment.setBackgroundColor(trackColor());
            segments[i] = segment;
            row.addView(segment);
        }
        addView(row);

        label = new TextView(getContext());
        LayoutParams labelParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(6);
        label.setLayoutParams(labelParams);
        label.setTextAppearance(getContext(), R.style.TextAppearance_PawTrack_Caption);
        addView(label);
    }

    private String labelFor(int score) {
        switch (score) {
            case 1:
                return getContext().getString(R.string.password_strength_weak);
            case 2:
                return getContext().getString(R.string.password_strength_fair);
            case 3:
                return getContext().getString(R.string.password_strength_good);
            default:
                return getContext().getString(R.string.password_strength_strong);
        }
    }

    private int colorFor(int score) {
        if (score <= 1) {
            return ContextCompat.getColor(getContext(), R.color.error_red);
        }
        if (score == 2) {
            return ContextCompat.getColor(getContext(), R.color.amber_warning);
        }
        if (score == 3) {
            return resolveColor(com.google.android.material.R.attr.colorSecondary);
        }
        return ContextCompat.getColor(getContext(), R.color.success_green);
    }

    private int trackColor() {
        return resolveColor(com.google.android.material.R.attr.colorSurfaceContainerHighest);
    }

    private int resolveColor(int attr) {
        return com.google.android.material.color.MaterialColors.getColor(this, attr);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
