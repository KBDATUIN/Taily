package com.example.pawtrack.ui.tutorial;

/**
 * One page of the first-run walkthrough.
 *
 * Each candidate is a view that may be used as the highlight for this page.
 * The first visible candidate wins, which lets the same tour stay accurate
 * whether or not the account already has a paired pet.
 */
public final class TutorialStep {

    /** Pseudo screen value for the settings fragment (not a bottom nav item). */
    public static final int SCREEN_SETTINGS = -1;

    public static final class Candidate {
        public final int viewId;
        public final int titleRes;
        public final int bodyRes;

        public Candidate(int viewId, int titleRes, int bodyRes) {
            this.viewId = viewId;
            this.titleRes = titleRes;
            this.bodyRes = bodyRes;
        }

        /** Uses the step's default title and body. */
        public Candidate(int viewId) {
            this(viewId, 0, 0);
        }
    }

    public final int screen;
    public final int titleRes;
    public final int bodyRes;
    public final Candidate[] candidates;

    public TutorialStep(int screen, int titleRes, int bodyRes, Candidate... candidates) {
        this.screen = screen;
        this.titleRes = titleRes;
        this.bodyRes = bodyRes;
        this.candidates = candidates;
    }
}
