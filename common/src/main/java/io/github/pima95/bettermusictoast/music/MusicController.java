// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import java.util.List;
import java.util.Optional;

/** Read-only observation of vanilla music. All calls belong on the client thread. */
public final class MusicController {
    private static final MusicController INSTANCE = new MusicController(64);
    private final MusicHistory history;
    private Object activeInstance;
    private MusicTrack current;

    MusicController(int historyCapacity) {
        history = new MusicHistory(historyCapacity);
    }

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
        return transition;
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
