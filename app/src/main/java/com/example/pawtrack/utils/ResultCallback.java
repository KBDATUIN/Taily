package com.example.pawtrack.utils;

/** Tiny callback used by repositories to report success or a friendly error. */
public interface ResultCallback {

    void onSuccess();

    void onError(String message);
}
