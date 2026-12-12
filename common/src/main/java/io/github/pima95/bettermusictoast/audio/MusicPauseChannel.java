// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.audio;

/** Implemented by the channel mixin; call only on the audio executor. */
public interface MusicPauseChannel {
    void bettermusictoast$togglePause();
    boolean bettermusictoast$isManuallyPaused();
    double bettermusictoast$positionSeconds();
    boolean bettermusictoast$seekStatic(double seconds);
    boolean bettermusictoast$replaceStream(PreparedAudioStream replacement);
}
