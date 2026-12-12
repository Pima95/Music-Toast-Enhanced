// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

/** Implemented by the channel mixin; call only on the audio executor. */
public interface MusicPauseChannel {
    void musictoastenhanced$togglePause();
    boolean musictoastenhanced$isManuallyPaused();
    double musictoastenhanced$positionSeconds();
    boolean musictoastenhanced$seekStatic(double seconds);
    boolean musictoastenhanced$replaceStream(PreparedAudioStream replacement);
}
