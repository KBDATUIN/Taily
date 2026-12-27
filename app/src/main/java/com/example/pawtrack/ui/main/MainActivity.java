package com.example.pawtrack.ui.main;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.pawtrack.R;
import com.example.pawtrack.databinding.ActivityMainBinding;
import com.example.pawtrack.repository.MqttTrackerRepository;
import com.example.pawtrack.ui.alerts.AlertsFragment;
import com.example.pawtrack.ui.pets.MyPetFragment;
import com.example.pawtrack.ui.geofence.GeofenceFragment;
import com.example.pawtrack.ui.history.HistoryFragment;
import com.example.pawtrack.ui.map.LiveMapFragment;
import com.example.pawtrack.ui.settings.SettingsFragment;
import com.example.pawtrack.ui.tutorial.TutorialController;
import com.example.pawtrack.ui.tutorial.TutorialStep;
import com.example.pawtrack.utils.Constants;
import com.example.pawtrack.utils.SessionManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Hosts the five bottom-navigation screens plus the settings screen.
 *
 * Fragments are added once and shown/hidden instead of recreated, so the map,
 * camera position and loaded tiles survive tab switches. Settings is opened from
 * the app bar and temporarily hides the bottom navigation so the primary tabs stay
 * focused and uncluttered.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG_MAP = "tab_map";
    private static final String TAG_GEOFENCE = "tab_geofence";
    private static final String TAG_HISTORY = "tab_history";
    private static final String TAG_ALERTS = "tab_alerts";
    private static final String TAG_PETS = "tab_pets";
    private static final String TAG_SETTINGS = "tab_settings";

    private static final int REQUEST_NOTIFICATIONS = 410;
    private static final String PREFS_PERMISSIONS = "pawtrack_permissions";
    private static final String KEY_NOTIFICATION_ASKED = "notification_asked";

    private ActivityMainBinding binding;
    private int currentTabId = View.NO_ID;
    private int lastContentTab = R.id.nav_map;
    private boolean settingsVisible;
    private OnBackPressedCallback settingsBackCallback;
    private TutorialController tutorialController;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        settingsBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                closeSettings();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, settingsBackCallback);

        binding.bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == currentTabId && !settingsVisible) {
                return true;
            }
            showContentTab(itemId, true);
            return true;
        });
        binding.btnSettings.setOnClickListener(v -> showSettings());
        binding.btnBack.setOnClickListener(v -> closeSettings());

        int initialTab = resolveInitialTab();
        lastContentTab = initialTab;
        binding.bottomNav.setSelectedItemId(initialTab);
        if (currentTabId != initialTab) {
            showContentTab(initialTab, false);
        }
        SessionManager.get().setLastTab(initialTab);
        MqttTrackerRepository.get(this).syncWithSession();

        handleIntentExtras(getIntent());
        requestNotificationPermissionOnce();

        tutorialController = new TutorialController(this);
        binding.getRoot().post(tutorialController::startIfNeeded);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntentExtras(intent);
    }

    private int resolveInitialTab() {
        int stored = SessionManager.get().getLastTab();
        if (stored == R.id.nav_map || stored == R.id.nav_geofence || stored == R.id.nav_history
                || stored == R.id.nav_alerts || stored == R.id.nav_pets) {
            return stored;
        }
        return R.id.nav_map;
    }

    private void showContentTab(int itemId, boolean persistSelection) {
        String tag = tagForTab(itemId);
        if (tag == null || TAG_SETTINGS.equals(tag)) {
            return;
        }
        settingsVisible = false;
        if (settingsBackCallback != null) {
            settingsBackCallback.setEnabled(false);
        }
        currentTabId = itemId;
        lastContentTab = itemId;

        showFragment(tag);
        applyContentChrome(itemId);

        if (binding.bottomNav.getSelectedItemId() != itemId) {
            binding.bottomNav.setSelectedItemId(itemId);
        }
        if (persistSelection) {
            SessionManager.get().setLastTab(itemId);
        }
    }

    private void showSettings() {
        if (settingsVisible) {
            return;
        }
        settingsVisible = true;
        showFragment(TAG_SETTINGS);
        setAppBarTitle(R.string.title_settings);
        binding.btnBack.setVisibility(View.VISIBLE);
        binding.btnSettings.setVisibility(View.GONE);
        binding.bottomNav.setVisibility(View.GONE);
        binding.navDivider.setVisibility(View.GONE);
        if (settingsBackCallback != null) {
            settingsBackCallback.setEnabled(true);
        }
    }

    private void closeSettings() {
        if (!settingsVisible) {
            return;
        }
        showContentTab(lastContentTab, false);
    }

    /** Opens the screen a tutorial step belongs to before it is highlighted. */
    public void tutorialPrepareScreen(int screen) {
        if (screen == TutorialStep.SCREEN_SETTINGS) {
            showSettings();
            return;
        }
        if (settingsVisible) {
            closeSettings();
        }
        if (binding.bottomNav.getSelectedItemId() != screen) {
            binding.bottomNav.setSelectedItemId(screen);
        }
        if (currentTabId != screen) {
            showContentTab(screen, true);
        }
    }

    /** Finds a tutorial target inside the visible fragment for the given screen. */
    @Nullable
    public View tutorialFindTarget(int screen, int viewId) {
        if (viewId == R.id.bottom_nav || viewId == R.id.btn_settings
                || viewId == R.id.btn_back || viewId == R.id.app_bar_title) {
            return binding.getRoot().findViewById(viewId);
        }
        String tag = screen == TutorialStep.SCREEN_SETTINGS ? TAG_SETTINGS : tagForTab(screen);
        if (tag == null) {
            return null;
        }
        Fragment fragment = getSupportFragmentManager().findFragmentByTag(tag);
        if (fragment == null || fragment.getView() == null) {
            return null;
        }
        return fragment.getView().findViewById(viewId);
    }

    private void applyContentChrome(int itemId) {
        setAppBarTitle(titleForTab(itemId));
        binding.btnBack.setVisibility(View.GONE);
        binding.btnSettings.setVisibility(View.VISIBLE);
        binding.bottomNav.setVisibility(View.VISIBLE);
        binding.navDivider.setVisibility(View.VISIBLE);
    }

    private int titleForTab(int itemId) {
        if (itemId == R.id.nav_geofence) {
            return R.string.title_geofences;
        }
        if (itemId == R.id.nav_history) {
            return R.string.title_history;
        }
        if (itemId == R.id.nav_alerts) {
            return R.string.title_alerts;
        }
        if (itemId == R.id.nav_pets) {
            return R.string.my_pets_title;
        }
        return R.string.title_live_map;
    }

    private void setAppBarTitle(int resId) {
        String title = getString(resId);
        if (title.contentEquals(binding.appBarTitle.getText())) {
            return;
        }
        binding.appBarTitle.animate().cancel();
        binding.appBarTitle.setText(title);
        binding.appBarTitle.setAlpha(0f);
        binding.appBarTitle.animate().alpha(1f).setDuration(180).start();
    }

    private void showFragment(String tag) {
        FragmentManager fm = getSupportFragmentManager();
        Fragment target = fm.findFragmentByTag(tag);
        FragmentTransaction transaction = fm.beginTransaction();
        transaction.setCustomAnimations(R.anim.fragment_fade_in, R.anim.fragment_fade_out,
                R.anim.fragment_fade_in, R.anim.fragment_fade_out);
        hideIfPresent(transaction, fm, TAG_MAP, tag);
        hideIfPresent(transaction, fm, TAG_GEOFENCE, tag);
        hideIfPresent(transaction, fm, TAG_HISTORY, tag);
        hideIfPresent(transaction, fm, TAG_ALERTS, tag);
        hideIfPresent(transaction, fm, TAG_PETS, tag);
        hideIfPresent(transaction, fm, TAG_SETTINGS, tag);
        if (target == null) {
            target = createFragment(tag);
            transaction.add(R.id.fragment_container, target, tag);
        } else {
            transaction.show(target);
        }
        transaction.commitNow();
    }

    private void hideIfPresent(FragmentTransaction transaction, FragmentManager fm,
                               String tag, String visibleTag) {
        if (tag.equals(visibleTag)) {
            return;
        }
        Fragment fragment = fm.findFragmentByTag(tag);
        if (fragment != null) {
            transaction.hide(fragment);
        }
    }

    private Fragment createFragment(String tag) {
        if (TAG_MAP.equals(tag)) {
            return new LiveMapFragment();
        }
        if (TAG_GEOFENCE.equals(tag)) {
            return new GeofenceFragment();
        }
        if (TAG_HISTORY.equals(tag)) {
            return new HistoryFragment();
        }
        if (TAG_ALERTS.equals(tag)) {
            return new AlertsFragment();
        }
        if (TAG_PETS.equals(tag)) {
            return new MyPetFragment();
        }
        return new SettingsFragment();
    }

    private String tagForTab(int itemId) {
        if (itemId == R.id.nav_map) {
            return TAG_MAP;
        }
        if (itemId == R.id.nav_geofence) {
            return TAG_GEOFENCE;
        }
        if (itemId == R.id.nav_history) {
            return TAG_HISTORY;
        }
        if (itemId == R.id.nav_alerts) {
            return TAG_ALERTS;
        }
        if (itemId == R.id.nav_pets) {
            return TAG_PETS;
        }
        if (itemId == R.id.nav_settings) {
            return TAG_SETTINGS;
        }
        return null;
    }

    private void handleIntentExtras(Intent intent) {
        if (intent == null) {
            return;
        }
        if (intent.getBooleanExtra(Constants.EXTRA_OPEN_ALERTS, false)) {
            intent.removeExtra(Constants.EXTRA_OPEN_ALERTS);
            if (settingsVisible) {
                closeSettings();
            }
            if (currentTabId != R.id.nav_alerts) {
                binding.bottomNav.setSelectedItemId(R.id.nav_alerts);
                if (currentTabId != R.id.nav_alerts) {
                    showContentTab(R.id.nav_alerts, true);
                }
            }
        }
    }

    /** Opens the live map tab and centers on an alert location. */
    public void showLocationOnMap(double lat, double lng) {
        if (settingsVisible) {
            closeSettings();
        }
        binding.bottomNav.setSelectedItemId(R.id.nav_map);
        if (currentTabId != R.id.nav_map) {
            showContentTab(R.id.nav_map, true);
        }
        Fragment fragment = getSupportFragmentManager().findFragmentByTag(TAG_MAP);
        if (fragment instanceof LiveMapFragment) {
            ((LiveMapFragment) fragment).focusOn(lat, lng);
        }
    }

    private void requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_PERMISSIONS, MODE_PRIVATE);
        if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.permission_rationale_notifications_title)
                    .setMessage(R.string.permission_rationale_notifications_text)
                    .setPositiveButton(R.string.action_allow, (dialog, which) -> {
                        prefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply();
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                                REQUEST_NOTIFICATIONS);
                    })
                    .setNegativeButton(R.string.action_cancel, null)
                    .show();
            return;
        }
        if (prefs.getBoolean(KEY_NOTIFICATION_ASKED, false)) {
            return;
        }
        prefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
    }
}
