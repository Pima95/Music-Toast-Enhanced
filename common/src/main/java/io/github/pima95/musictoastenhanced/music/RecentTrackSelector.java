// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** Bounded recency across event/resource pairs; no Minecraft dependencies. */
final class RecentTrackSelector {
    private record Entry(String event, String sound) {}
    private final int capacity;
    private final List<Entry> entries = new ArrayList<>();

    RecentTrackSelector(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity");
        this.capacity = capacity;
    }

    void record(String event, String sound) {
        Entry entry = new Entry(event, sound);
        entries.remove(entry);
        entries.add(entry);
        if (entries.size() > capacity) entries.removeFirst();
    }

    private int rank(String event, String sound) {
        return entries.indexOf(new Entry(event, sound));
    }

    /** Prefer unseen candidates; otherwise select the least recently chosen candidate.
     * Bounded weighted sampling preserves the underlying event and avoids infinite retry loops. */
    <T> T choose(String event, T initial, Supplier<T> sample,
                 Function<T, String> id, int maxAdditionalSamples) {
        T best = initial;
        int bestRank = rank(event, id.apply(initial));
        for (int i = 0; i < maxAdditionalSamples && bestRank >= 0; i++) {
            T candidate = sample.get();
            if (candidate == null) continue;
            int candidateRank = rank(event, id.apply(candidate));
            if (candidateRank < bestRank) {
                best = candidate;
                bestRank = candidateRank;
            }
        }
        return best;
    }
}
