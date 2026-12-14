// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

/** Sound-thread-only temporary gain, independent of the vanilla saved volume. */
public interface MusicDuckChannel {
    void musictoastenhanced$duck(float factor);
}
