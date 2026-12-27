package com.example.pawtrack.ui.auth;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.example.pawtrack.R;
import com.example.pawtrack.utils.AuthValidators;

/** Compact checklist shown under password fields and updated as the user types. */
public class PasswordRequirementsView extends LinearLayout {

    private final Requirement[] requirements = new Requirement[]{
            new Requirement(R.string.password_req_length),
            new Requirement(R.string.password_req_mixed),
            new Requirement(R.string.password_req_number),
            new Requirement(R.string.password_req_symbol)
    };

    public PasswordRequirementsView(@NonNull Context context) {
        this(context, null);
    }

    public PasswordRequirementsView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        setBaselineAligned(false);
        for (int i = 0; i < requirements.length; i++) {
            requirements[i].row = buildRow(i);
        }
        update("");
    }

    public void update(String password) {
        setRequirement(0, AuthValidators.hasLengthRequirement(password));
        setRequirement(1, AuthValidators.hasMixedCaseRequirement(password));
        setRequirement(2, AuthValidators.hasNumberRequirement(password));
        setRequirement(3, AuthValidators.hasSymbolRequirement(password));
    }

    private LinearLayout buildRow(int index) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams rowParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = index == 0 ? 0 : dp(8);
        row.setLayoutParams(rowParams);

        ImageView icon = new ImageView(getContext());
        ImageViewCompat.setImageTintList(icon,
                ColorStateList.valueOf(resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant)));
        icon.setImageResource(R.drawable.ic_check);
        icon.setContentDescription(null);
        LayoutParams iconParams = new LayoutParams(dp(16), dp(16));
        iconParams.setMarginEnd(dp(8));
        icon.setLayoutParams(iconParams);

        TextView text = new TextView(getContext());
        text.setText(requirements[index].textRes);
        text.setTextAppearance(getContext(), R.style.TextAppearance_PawTrack_BodySmall);
        text.setLayoutParams(new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        text.setTextColor(resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant));

        requirements[index].icon = icon;
        requirements[index].text = text;
        row.addView(icon);
        row.addView(text);
        addView(row);
        return row;
    }

    private void setRequirement(int index, boolean met) {
        Requirement requirement = requirements[index];
        int color = met
                ? ContextCompat.getColor(getContext(), R.color.success_green)
                : resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant);
        ImageViewCompat.setImageTintList(requirement.icon, ColorStateList.valueOf(color));
        requirement.text.setTextColor(met ? color : resolveColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
        requirement.icon.setAlpha(met ? 1f : 0.45f);
        requirement.text.setAlpha(met ? 1f : 0.72f);
    }

    private int resolveColor(int attr) {
        return com.google.android.material.color.MaterialColors.getColor(this, attr);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private static final class Requirement {
        private final int textRes;
        private LinearLayout row;
        private ImageView icon;
        private TextView text;

        private Requirement(int textRes) {
            this.textRes = textRes;
        }
    }
}
