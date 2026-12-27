package com.example.pawtrack.ui.tutorial;

import android.content.Context;
import android.content.SharedPreferences;

/** Stores whether the interactive walkthrough has been seen and its last step. */
public final class TutorialPrefs {

    private static final String PREFS_NAME = "pawtrack_tutorial";
    private static final String KEY_COMPLETED = "completed";
    private static final String KEY_STEP = "step";

    private TutorialPrefs() {
    }

    public static boolean isCompleted(Context context) {
        return prefs(context).getBoolean(KEY_COMPLETED, false);
    }

    public static int getStep(Context context) {
        return prefs(context).getInt(KEY_STEP, 0);
    }

    public static void setStep(Context context, int step) {
        prefs(context).edit().putInt(KEY_STEP, step).apply();
    }

    public static void markCompleted(Context context) {
        // commit() writes synchronously so the one-time flag survives the app
        // being closed immediately after Finish or Skip.
        prefs(context).edit()
                .putBoolean(KEY_COMPLETED, true)
                .remove(KEY_STEP)
                .commit();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
