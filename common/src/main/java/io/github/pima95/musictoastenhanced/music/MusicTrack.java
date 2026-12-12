// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.util.Objects;

/** A resolved resource, not just the music event from which vanilla selected it. */
public record MusicTrack(String eventId, String soundId, String resourcePath) {
    public MusicTrack {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(soundId, "soundId");
        Objects.requireNonNull(resourcePath, "resourcePath");
    }
}
