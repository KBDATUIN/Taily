package com.example.pawtrack.ui.tutorial;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ViewTutorialTooltipBinding;

/**
 * Full-screen dim layer with a highlighted hole and a step card.
 *
 * Touches are consumed outside the card so the tour cannot accidentally trigger
 * app buttons while it is running.
 */
public class TutorialOverlayView extends FrameLayout {

    public interface Listener {
        void onNext();

        void onBack();

        void onSkip();
    }

    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path dimPath = new Path();
    private final RectF hole = new RectF();
    private final View tooltipView;
    private final ViewTutorialTooltipBinding tooltipBinding;
    private boolean hasTarget;
    @Nullable
    private Listener listener;

    public TutorialOverlayView(@NonNull Context context) {
        this(context, null);
    }

    public TutorialOverlayView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
        int horizontalMargin = dp(16);
        setPadding(horizontalMargin, 0, horizontalMargin, 0);

        dimPaint.setColor(0xB0000000);
        borderPaint.setColor(ContextCompat.getColor(context, R.color.orange_primary));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(2));

        tooltipBinding = ViewTutorialTooltipBinding.inflate(
                LayoutInflater.from(context), this, false);
        tooltipView = tooltipBinding.getRoot();
        addView(tooltipView, new LayoutParams(LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT));

        tooltipBinding.btnTutorialNext.setOnClickListener(v -> {
            if (listener != null) {
                listener.onNext();
            }
        });
        tooltipBinding.btnTutorialBack.setOnClickListener(v -> {
            if (listener != null) {
                listener.onBack();
            }
        });
        tooltipBinding.btnTutorialSkip.setOnClickListener(v -> {
            if (listener != null) {
                listener.onSkip();
            }
        });
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public void setStepData(@StringRes int titleRes, @StringRes int bodyRes,
                            int stepIndex, int stepCount, boolean canGoBack,
                            boolean isLast, @Nullable Rect targetRect) {
        Context context = getContext();
        tooltipBinding.tvTutorialTitle.setText(titleRes);
        tooltipBinding.tvTutorialBody.setText(bodyRes);
        tooltipBinding.tvTutorialStep.setText(context.getString(
                R.string.tutorial_step_counter, stepIndex + 1, stepCount));
        tooltipBinding.progressTutorial.setMax(stepCount);
        tooltipBinding.progressTutorial.setProgressCompat(stepIndex + 1, true);
        tooltipBinding.btnTutorialBack.setVisibility(canGoBack ? VISIBLE : INVISIBLE);
        tooltipBinding.btnTutorialSkip.setVisibility(isLast ? GONE : VISIBLE);
        tooltipBinding.btnTutorialNext.setText(
                isLast ? R.string.tutorial_finish : R.string.tutorial_next);

        hasTarget = targetRect != null
                && targetRect.width() > 0 && targetRect.height() > 0;
        if (hasTarget) {
            hole.set(targetRect);
        } else {
            hole.setEmpty();
        }

        tooltipView.animate().cancel();
        tooltipView.setAlpha(0f);
        tooltipView.animate().alpha(1f).setDuration(180).start();
        requestLayout();
        invalidate();
        announceStep(context.getString(titleRes) + ". " + context.getString(bodyRes));
    }

    @SuppressWarnings("deprecation")
    private void announceStep(CharSequence text) {
        announceForAccessibility(text);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (tooltipView == null || tooltipView.getMeasuredWidth() == 0) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        int tooltipWidth = tooltipView.getMeasuredWidth();
        int tooltipHeight = tooltipView.getMeasuredHeight();
        int margin = dp(16);
        int gap = dp(12);

        int x = getPaddingLeft();
        int y;
        if (!hasTarget) {
            y = Math.round(height * 0.62f - tooltipHeight / 2f);
        } else {
            float belowTop = hole.bottom + gap;
            float aboveTop = hole.top - gap - tooltipHeight;
            if (belowTop + tooltipHeight <= height - margin) {
                y = Math.round(belowTop);
            } else if (aboveTop >= margin) {
                y = Math.round(aboveTop);
            } else {
                y = height - tooltipHeight - margin;
            }
        }
        y = Math.max(margin, Math.min(y, height - tooltipHeight - margin));
        x = Math.max(x, Math.min(x, width - tooltipWidth));
        tooltipView.layout(x, y, x + tooltipWidth, y + tooltipHeight);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        float radius = dp(18);

        dimPath.reset();
        dimPath.setFillType(Path.FillType.EVEN_ODD);
        dimPath.addRect(0, 0, width, height, Path.Direction.CW);
        if (hasTarget) {
            dimPath.addRoundRect(hole, radius, radius, Path.Direction.CW);
        }
        canvas.drawPath(dimPath, dimPaint);
        if (hasTarget) {
            canvas.drawRoundRect(hole, radius, radius, borderPaint);
        }

        super.dispatchDraw(canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
