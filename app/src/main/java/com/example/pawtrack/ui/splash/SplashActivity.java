package com.example.pawtrack.ui.splash;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;

import androidx.appcompat.app.AppCompatActivity;

import com.example.pawtrack.R;
import com.example.pawtrack.ui.auth.LoginActivity;
import com.example.pawtrack.ui.main.MainActivity;
import com.example.pawtrack.utils.SessionManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/** Brief branded screen that decides whether to show login or the main app. */
public class SplashActivity extends AppCompatActivity {

    private static final long FADE_IN_MS = 600L;
    private static final long HOLD_MS = 900L;
    private static final long FADE_OUT_MS = 350L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        View content = findViewById(R.id.splash_content);
        content.setAlpha(0f);
        content.animate()
                .alpha(1f)
                .setDuration(FADE_IN_MS)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .start();

        new Handler(Looper.getMainLooper())
                .postDelayed(this::fadeOutSplash, FADE_IN_MS + HOLD_MS);
    }

    private void fadeOutSplash() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        View content = findViewById(R.id.splash_content);
        content.animate()
                .alpha(0f)
                .setDuration(FADE_OUT_MS)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(this::openNextScreen)
                .start();
    }

    private void openNextScreen() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Intent intent = hasVerifiedSession()
                ? new Intent(this, MainActivity.class)
                : new Intent(this, LoginActivity.class);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    /**
     * Demo sessions and verified Firebase users may enter the app. An
     * unverified email/password session is signed out so it cannot bypass the
     * verification requirement that already applies at sign-in.
     */
    private boolean hasVerifiedSession() {
        if (SessionManager.get().isDemoMode()) {
            return true;
        }
        try {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null) {
                return false;
            }
            if (user.isEmailVerified()) {
                return true;
            }
            FirebaseAuth.getInstance().signOut();
            SessionManager.get().clearSession();
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
