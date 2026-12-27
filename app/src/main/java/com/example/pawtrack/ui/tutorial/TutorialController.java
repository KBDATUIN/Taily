package com.example.pawtrack.ui.tutorial;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;

import com.example.pawtrack.R;
import com.example.pawtrack.ui.main.MainActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * Drives the one-time interactive walkthrough across the main app screens.
 *
 * The tour is started by {@link MainActivity} only after the user reaches the
 * main app, so login, sign-up and password screens are never covered.
 */
public final class TutorialController {

    private final MainActivity activity;
    private final List<TutorialStep> steps = new ArrayList<>();
    @Nullable
    private TutorialOverlayView overlay;
    @Nullable
    private OnBackPressedCallback backCallback;
    private int index;
    private int token;
    private boolean active;

    public TutorialController(MainActivity activity) {
        this.activity = activity;
    }

    public boolean isActive() {
        return active;
    }

    /** Starts (or resumes) the tour unless it was already finished or skipped. */
    public void startIfNeeded() {
        if (active || activity.isFinishing() || activity.isDestroyed()
                || TutorialPrefs.isCompleted(activity)) {
            return;
        }
        buildSteps();
        if (steps.isEmpty()) {
            return;
        }
        int saved = TutorialPrefs.getStep(activity);
        index = Math.max(0, Math.min(saved, steps.size() - 1));
        active = true;
        attachOverlay();
        registerBackCallback();
        showCurrentStep();
    }

    private void buildSteps() {
        steps.clear();

        // Map screen.
        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_welcome_title, R.string.tutorial_welcome_body));

        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_pet_card_title, R.string.tutorial_pet_card_body,
                new TutorialStep.Candidate(R.id.empty_state,
                        R.string.tutorial_no_pet_title, R.string.tutorial_no_pet_body),
                new TutorialStep.Candidate(R.id.device_card)));

        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_quick_actions_title, R.string.tutorial_quick_actions_hidden_body,
                new TutorialStep.Candidate(R.id.fab_column,
                        R.string.tutorial_quick_actions_title,
                        R.string.tutorial_quick_actions_body)));

        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_stats_title, R.string.tutorial_stats_hidden_body,
                new TutorialStep.Candidate(R.id.stats_card,
                        R.string.tutorial_stats_title, R.string.tutorial_stats_body)));

        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_nav_title, R.string.tutorial_nav_body,
                new TutorialStep.Candidate(R.id.bottom_nav)));

        // Safe zones screen.
        steps.add(new TutorialStep(R.id.nav_geofence,
                R.string.tutorial_zone_map_title, R.string.tutorial_zone_map_body,
                new TutorialStep.Candidate(R.id.helper_card)));

        steps.add(new TutorialStep(R.id.nav_geofence,
                R.string.tutorial_zone_name_title, R.string.tutorial_zone_name_body,
                new TutorialStep.Candidate(R.id.et_zone_name)));

        steps.add(new TutorialStep(R.id.nav_geofence,
                R.string.tutorial_zone_radius_title, R.string.tutorial_zone_radius_body,
                new TutorialStep.Candidate(R.id.radius_slider)));

        steps.add(new TutorialStep(R.id.nav_geofence,
                R.string.tutorial_zone_alerts_title, R.string.tutorial_zone_alerts_body,
                new TutorialStep.Candidate(R.id.alert_switches)));

        steps.add(new TutorialStep(R.id.nav_geofence,
                R.string.tutorial_zone_save_title, R.string.tutorial_zone_save_body,
                new TutorialStep.Candidate(R.id.btn_save_zone)));

        steps.add(new TutorialStep(R.id.nav_geofence,
                R.string.tutorial_zone_manage_title, R.string.tutorial_zone_manage_body,
                new TutorialStep.Candidate(R.id.btn_manage_zones)));

        // History screen.
        steps.add(new TutorialStep(R.id.nav_history,
                R.string.tutorial_history_date_title, R.string.tutorial_history_date_body,
                new TutorialStep.Candidate(R.id.date_card)));

        steps.add(new TutorialStep(R.id.nav_history,
                R.string.tutorial_history_replay_title, R.string.tutorial_history_replay_hidden_body,
                new TutorialStep.Candidate(R.id.btn_replay,
                        R.string.tutorial_history_replay_title,
                        R.string.tutorial_history_replay_body)));

        steps.add(new TutorialStep(R.id.nav_history,
                R.string.tutorial_history_stats_title, R.string.tutorial_history_stats_body,
                new TutorialStep.Candidate(R.id.stats_card)));

        // Alerts screen.
        steps.add(new TutorialStep(R.id.nav_alerts,
                R.string.tutorial_alerts_title, R.string.tutorial_alerts_body,
                new TutorialStep.Candidate(R.id.recycler_alerts),
                new TutorialStep.Candidate(R.id.empty_state,
                        R.string.tutorial_alerts_title, R.string.tutorial_alerts_empty_body)));

        steps.add(new TutorialStep(R.id.nav_alerts,
                R.string.tutorial_clear_alerts_title, R.string.tutorial_clear_alerts_body,
                new TutorialStep.Candidate(R.id.btn_clear)));

        // Pets screen.
        steps.add(new TutorialStep(R.id.nav_pets,
                R.string.tutorial_add_pet_title, R.string.tutorial_add_pet_body,
                new TutorialStep.Candidate(R.id.btn_add_pet),
                new TutorialStep.Candidate(R.id.btn_empty_add_pet)));

        steps.add(new TutorialStep(R.id.nav_pets,
                R.string.tutorial_pets_list_title, R.string.tutorial_pets_list_body,
                new TutorialStep.Candidate(R.id.recycler_pets),
                new TutorialStep.Candidate(R.id.empty_state,
                        R.string.tutorial_pets_list_title, R.string.tutorial_pets_empty_body)));

        // Settings entry point, then the settings screens.
        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_settings_title, R.string.tutorial_settings_body,
                new TutorialStep.Candidate(R.id.btn_settings)));

        steps.add(new TutorialStep(TutorialStep.SCREEN_SETTINGS,
                R.string.tutorial_account_title, R.string.tutorial_account_body,
                new TutorialStep.Candidate(R.id.card_account_summary)));

        steps.add(new TutorialStep(TutorialStep.SCREEN_SETTINGS,
                R.string.tutorial_units_title, R.string.tutorial_units_body,
                new TutorialStep.Candidate(R.id.row_units)));

        steps.add(new TutorialStep(TutorialStep.SCREEN_SETTINGS,
                R.string.tutorial_map_type_title, R.string.tutorial_map_type_body,
                new TutorialStep.Candidate(R.id.row_map_type)));

        steps.add(new TutorialStep(TutorialStep.SCREEN_SETTINGS,
                R.string.tutorial_theme_title, R.string.tutorial_theme_body,
                new TutorialStep.Candidate(R.id.row_theme)));

        steps.add(new TutorialStep(TutorialStep.SCREEN_SETTINGS,
                R.string.tutorial_notifications_title, R.string.tutorial_notifications_body,
                new TutorialStep.Candidate(R.id.row_notifications)));

        steps.add(new TutorialStep(TutorialStep.SCREEN_SETTINGS,
                R.string.tutorial_logout_title, R.string.tutorial_logout_body,
                new TutorialStep.Candidate(R.id.btn_logout)));

        // Finish on the map.
        steps.add(new TutorialStep(R.id.nav_map,
                R.string.tutorial_done_title, R.string.tutorial_done_body));
    }

    private void attachOverlay() {
        if (overlay != null) {
            return;
        }
        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) {
            return;
        }
        overlay = new TutorialOverlayView(activity);
        overlay.setListener(new TutorialOverlayView.Listener() {
            @Override
            public void onNext() {
                next();
            }

            @Override
            public void onBack() {
                previous();
            }

            @Override
            public void onSkip() {
                finish();
            }
        });
        content.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void registerBackCallback() {
        if (backCallback != null) {
            backCallback.remove();
        }
        backCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                previous();
            }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, backCallback);
    }

    private void showCurrentStep() {
        if (!active || index < 0 || index >= steps.size()) {
            return;
        }
        final int myToken = ++token;
        final TutorialStep step = steps.get(index);
        TutorialPrefs.setStep(activity, index);

        activity.tutorialPrepareScreen(step.screen);
        if (overlay != null) {
            overlay.setVisibility(View.INVISIBLE);
        }

        final View decor = activity.getWindow().getDecorView();
        decor.postDelayed(() -> {
            if (!active || myToken != token) {
                return;
            }
            final Resolved resolved = resolve(step);
            if (resolved.target != null) {
                scrollIntoView(resolved.target);
            }
            decor.postDelayed(() -> {
                if (active && myToken == token) {
                    present(resolved);
                }
            }, resolved.target != null ? 100 : 0);
        }, 140);
    }

    private Resolved resolve(TutorialStep step) {
        for (TutorialStep.Candidate candidate : step.candidates) {
            View view = activity.tutorialFindTarget(step.screen, candidate.viewId);
            if (isUsable(view)) {
                int title = candidate.titleRes != 0 ? candidate.titleRes : step.titleRes;
                int body = candidate.bodyRes != 0 ? candidate.bodyRes : step.bodyRes;
                return new Resolved(view, title, body);
            }
        }
        return new Resolved(null, step.titleRes, step.bodyRes);
    }

    private boolean isUsable(@Nullable View view) {
        return view != null && view.isShown()
                && view.getWidth() > 0 && view.getHeight() > 0;
    }

    private void scrollIntoView(View target) {
        Rect rect = new Rect(0, 0, target.getWidth(), target.getHeight());
        target.requestRectangleOnScreen(rect, true);
    }

    private void present(Resolved resolved) {
        if (overlay == null || overlay.getParent() == null) {
            return;
        }
        Rect rect = null;
        if (resolved.target != null && isUsable(resolved.target)) {
            int[] targetPos = new int[2];
            resolved.target.getLocationOnScreen(targetPos);
            int[] overlayPos = new int[2];
            overlay.getLocationOnScreen(overlayPos);
            int pad = dp(6);
            rect = new Rect(
                    targetPos[0] - overlayPos[0] - pad,
                    targetPos[1] - overlayPos[1] - pad,
                    targetPos[0] - overlayPos[0] + resolved.target.getWidth() + pad,
                    targetPos[1] - overlayPos[1] + resolved.target.getHeight() + pad);
            if (!rect.intersect(0, 0, overlay.getWidth(), overlay.getHeight())) {
                rect = null;
            }
        }
        overlay.setStepData(resolved.titleRes, resolved.bodyRes, index, steps.size(),
                index > 0, index == steps.size() - 1, rect);
        overlay.bringToFront();
        overlay.setVisibility(View.VISIBLE);
    }

    private void next() {
        if (!active) {
            return;
        }
        if (index >= steps.size() - 1) {
            finish();
            return;
        }
        index++;
        showCurrentStep();
    }

    private void previous() {
        if (!active || index <= 0) {
            return;
        }
        index--;
        showCurrentStep();
    }

    private void finish() {
        if (!active) {
            return;
        }
        active = false;
        TutorialPrefs.markCompleted(activity);
        if (backCallback != null) {
            backCallback.remove();
            backCallback = null;
        }
        if (overlay != null) {
            ViewGroup parent = (ViewGroup) overlay.getParent();
            if (parent != null) {
                parent.removeView(overlay);
            }
            overlay = null;
        }
        activity.tutorialPrepareScreen(R.id.nav_map);
    }

    private int dp(float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static final class Resolved {
        @Nullable
        final View target;
        final int titleRes;
        final int bodyRes;

        Resolved(@Nullable View target, int titleRes, int bodyRes) {
            this.target = target;
            this.titleRes = titleRes;
            this.bodyRes = bodyRes;
        }
    }
}
