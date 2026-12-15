// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.List;
import java.util.Optional;

/** Read-only observation of vanilla music. All calls belong on the client thread. */
public final class MusicController {
    static final int HISTORY_CAPACITY = 16;
    private static final MusicController INSTANCE = new MusicController(HISTORY_CAPACITY);
    private final MusicHistory history;
    private final MusicNavigation navigation;
    private Object replayInstance;
    private MusicNavigation.Target replayTarget;
    private Object activeInstance;
    private MusicTrack current;

    MusicController(int historyCapacity) {
        history = new MusicHistory(historyCapacity);
        navigation = new MusicNavigation(historyCapacity);
    }

    public static int historyCapacity() { return HISTORY_CAPACITY; }

    public static MusicController getInstance() {
        return INSTANCE;
    }

    public enum Transition { NONE, STARTED, CHANGED, ENDED }

    /** Pass null/null when no resolved, engine-active music instance is present. */
    public Transition observe(Object instance, MusicTrack track) {
        if ((instance == null) != (track == null)) {
            throw new IllegalArgumentException("instance and track must both be present or absent");
        }
        if (track == null) {
            if (current == null) return Transition.NONE;
            activeInstance = null;
            current = null;
            return Transition.ENDED;
        }
        if (activeInstance == instance && track.equals(current)) return Transition.NONE;
        Transition transition = current == null ? Transition.STARTED : Transition.CHANGED;
        activeInstance = instance;
        current = track;
        history.record(track);
        if (replayInstance != instance || !navigation.move(replayTarget, track)) {
            navigation.append(track);
        }
        cancelReplay();
        return transition;
    }

    MusicNavigation.Target previousTarget(String event) {
        // Wait for the prior command to be observed rather than navigating stale state.
        if (replayInstance != null) return null;
        return navigation.previous(event, current != null);
    }

    MusicNavigation.Target forwardTarget(String event) {
        return replayInstance == null ? navigation.forward(event) : null;
    }

    MusicNavigation.Target previousTarget(java.util.function.Predicate<MusicTrack> allowed) {
        return replayInstance == null ? navigation.previous(allowed, current != null) : null;
    }

    MusicNavigation.Target forwardTarget(java.util.function.Predicate<MusicTrack> allowed) {
        return replayInstance == null ? navigation.forward(allowed) : null;
    }

    boolean hasPendingReplay() {
        return replayInstance != null;
    }

    public boolean isObserved(Object instance) {
        return instance != null && instance == activeInstance && current != null;
    }

    /** Do not interpret a global audio reset as the natural end of a song. */
    public void audioReset() {
        cancelReplay();
        observe(null, null);
    }

    void expectReplay(Object instance, MusicNavigation.Target target) {
        replayInstance = instance;
        replayTarget = target;
    }

    public void cancelReplay() {
        replayInstance = null;
        replayTarget = null;
    }

    /** Discard a pending replay if the vanilla manager no longer owns its instance. */
    public void reconcileReplay(Object managedInstance) {
        if (replayInstance != null && replayInstance != managedInstance) cancelReplay();
    }

    public PlaybackState state() {
        return current == null ? PlaybackState.IDLE : PlaybackState.ACTIVE;
    }

    public Optional<MusicTrack> currentTrack() {
        return Optional.ofNullable(current);
    }

    /** Immutable chronological snapshot. No live SoundInstance is stored in history. */
    public List<MusicTrack> history() {
        return history.snapshot();
    }
}
