// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Flatten enabled sources in their saved order, keeping the native music slot. */
public final class PlaybackSequence {
    private PlaybackSequence() {}

    public static <T> List<T> ordered(List<String> packs, Map<String, List<T>> tracks,
            String nativePack, T nativeSlot, boolean nativeEnabled) {
        var result = new ArrayList<T>();
        for (String id : packs) {
            if (id.equals(nativePack)) {
                if (nativeEnabled) result.add(nativeSlot);
            } else result.addAll(tracks.getOrDefault(id, List.of()));
        }
        return List.copyOf(result);
    }

    /** Reordering takes effect after the last actual start, without interrupting playback. */
    public static <T> T next(List<T> ordered, T last) {
        if (ordered.isEmpty()) return null;
        int previous = last == null ? -1 : ordered.indexOf(last);
        return ordered.get((previous + 1) % ordered.size());
    }
}
