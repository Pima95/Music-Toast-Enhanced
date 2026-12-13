// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Session-local shuffle without replacement. Only a successful start consumes a track. */
public final class ShuffleCycle<T> {
    private final RandomGenerator random;
    private final Set<T> played = new HashSet<>();
    private T last;

    public ShuffleCycle(RandomGenerator random) {
        this.random = Objects.requireNonNull(random);
    }

    /** Retain progress for unchanged tracks when the selected catalog is refreshed. */
    public void retain(List<T> available) {
        played.retainAll(new HashSet<>(available));
    }

    public T choose(List<T> available) {
        retain(available);
        if (available.isEmpty()) return null;
        var remaining = new ArrayList<T>();
        for (T track : available) if (!played.contains(track)) remaining.add(track);
        if (remaining.isEmpty()) {
            played.clear();
            remaining.addAll(available);
        }
        // At a cycle boundary, do not immediately repeat the last actual track.
        if (remaining.size() > 1) remaining.removeIf(track -> Objects.equals(track, last));
        return remaining.get(random.nextInt(remaining.size()));
    }

    /** Record actual playback, including explicit history replay, not speculative selections. */
    public void started(T track) {
        last = Objects.requireNonNull(track);
        played.add(track);
    }
}
