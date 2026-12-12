// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import io.github.pima95.bettermusictoast.mixin.MusicManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.MusicManager;

/** Client-thread commands shared by both loaders and future toast controls. */
public final class MusicCommands {
    private MusicCommands() {}

    /**
     * Stop only vanilla background music and remove the ordinary scheduling delay.
     * Vanilla selects the next track on its own tick, using the current context.
     * A random selection may select the same resource again.
     */
    public static void next(Minecraft minecraft) {
        MusicManager manager = minecraft.getMusicManager();
        manager.stopPlaying();
        ((MusicManagerAccessor) manager).bettermusictoast$setNextSongDelay(0);
        BetterMusicToast.LOGGER.info("Music NEXT requested: vanilla selection on next eligible tick");
    }
}
