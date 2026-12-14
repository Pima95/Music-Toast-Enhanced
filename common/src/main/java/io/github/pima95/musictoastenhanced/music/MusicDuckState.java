// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

/** Tick-based envelope, independent of Minecraft and audio hardware. */
public final class MusicDuckState {
    private int noteHold;
    private float gain = 1.0F;
    public float gain() { return gain; }
    public void reset() { noteHold = 0; gain = 1.0F; }
    public float tick(boolean note, boolean record) {
        if (note) noteHold = 30;
        else if (noteHold > 0) noteHold--;
        if (record || noteHold > 0) gain = Math.max(0.20F, gain - 0.20F);
        else gain = Math.min(1.0F, gain + 0.05F);
        return gain;
    }
}
