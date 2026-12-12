// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;

/** Bounded session history, oldest first; repeated plays are separate entries. */
final class MusicHistory {
    private final int capacity;
    private final ArrayDeque<MusicTrack> entries = new ArrayDeque<>();

    MusicHistory(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be positive");
        this.capacity = capacity;
    }

    void record(MusicTrack track) {
        entries.addLast(Objects.requireNonNull(track));
        if (entries.size() > capacity) entries.removeFirst();
    }

    List<MusicTrack> snapshot() {
        return List.copyOf(entries);
    }
}
