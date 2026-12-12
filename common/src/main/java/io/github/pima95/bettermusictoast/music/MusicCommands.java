// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.MusicInfo;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.SoundSource;

/** Client-thread commands shared by both loaders and future toast controls. */
public final class MusicCommands {
    private MusicCommands() {}

    /**
     * Ask the vanilla manager to stop and start background music immediately.
     * Preserve the situational music pool and volume restrictions.
     * Prefer less recently selected tracks within the same vanilla event.
     */
    public static void next(Minecraft minecraft) {
        if (minecraft.options.getFinalSoundSourceVolume(SoundSource.MUSIC) <= 0.0F) {
            BetterMusicToast.LOGGER.info("Music NEXT ignored: music or master volume is zero");
            return;
        }
        MusicInfo context = minecraft.getSituationalMusic();
        if (context == null || context.music() == null || context.volume() <= 0.0F) {
            BetterMusicToast.LOGGER.info("Music NEXT ignored: no playable situational music");
            return;
        }
        MusicManager manager = minecraft.getMusicManager();
        String previous = MusicController.getInstance().currentTrack()
                .map(MusicTrack::soundId).orElse("<idle>");
        BetterMusicToast.LOGGER.info("Music NEXT requested: previous={}", previous);
        manager.stopPlaying();
        // Do not wait for MusicManager.tick, which may be delayed while the game is paused.
        MusicSelection.duringNext(() -> manager.startPlaying(context));
        BetterMusicToast.LOGGER.info("Music NEXT dispatched: vanilla startPlaying invoked");
    }
}
