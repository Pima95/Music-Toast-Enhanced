// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.ArrayList;
import java.util.List;

/** A bounded navigation timeline, independent of the chronological observation log. */
final class MusicNavigation {
    record Target(int index, MusicTrack track) {}
    private final int capacity;
    private final List<MusicTrack> entries = new ArrayList<>();
    private int cursor = -1;

    MusicNavigation(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity");
        this.capacity = capacity;
    }

    void append(MusicTrack track) {
        entries.subList(cursor + 1, entries.size()).clear();
        entries.add(track);
        if (entries.size() > capacity) entries.removeFirst();
        cursor = entries.size() - 1;
    }

    Target previous(String event, boolean active) { return previous(t -> t.eventId().equals(event), active); }
    Target previous(java.util.function.Predicate<MusicTrack> allowed, boolean active) {
        for (int i = active ? cursor - 1 : cursor; i >= 0; i--) {
            MusicTrack track = entries.get(i);
            if (allowed.test(track)) return new Target(i, track);
        }
        return null;
    }

    Target forward(String event) { return forward(t -> t.eventId().equals(event)); }
    Target forward(java.util.function.Predicate<MusicTrack> allowed) {
        for (int i = cursor + 1; i < entries.size(); i++) {
            MusicTrack track = entries.get(i);
            if (allowed.test(track)) return new Target(i, track);
        }
        return null;
    }

    boolean move(Target target, MusicTrack observed) {
        if (target == null || target.index() < 0 || target.index() >= entries.size()
                || !entries.get(target.index()).equals(target.track())
                || !target.track().equals(observed)) return false;
        cursor = target.index();
        return true;
    }
}
