// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import io.github.pima95.bettermusictoast.mixin.MusicManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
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
        MusicController.getInstance().cancelReplay();
        manager.stopPlaying();
        // Do not wait for MusicManager.tick, which may be delayed while the game is paused.
        MusicSelection.duringNext(() -> manager.startPlaying(context));
        BetterMusicToast.LOGGER.info("Music NEXT dispatched: vanilla startPlaying invoked");
    }

    /** Replay the exact previously observed resource, only in the current vanilla event. */
    public static void previous(Minecraft minecraft) {
        if (minecraft.options.getFinalSoundSourceVolume(SoundSource.MUSIC) <= 0.0F) return;
        MusicInfo context = minecraft.getSituationalMusic();
        if (context == null || context.music() == null || context.volume() <= 0.0F) return;
        ResourceLocation eventId = context.music().event().value().location();
        MusicController controller = MusicController.getInstance();
        MusicManager manager = minecraft.getMusicManager();
        MusicManagerAccessor accessor = (MusicManagerAccessor) manager;
        controller.reconcileReplay(accessor.bettermusictoast$getCurrentMusic());
        MusicNavigation.Target target = controller.previousTarget(eventId.toString());
        if (target == null) {
            BetterMusicToast.LOGGER.info("Music PREVIOUS ignored: no earlier track for {}", eventId);
            return;
        }
        Sound sound = MusicSelection.findPrevious(minecraft.getSoundManager(), eventId, target.track());
        if (sound == null) {
            BetterMusicToast.LOGGER.info("Music PREVIOUS ignored: historical resource not resolved: {}", target.track().soundId());
            return;
        }
        manager.stopPlaying();
        MusicSelection.duringPrevious(eventId.toString(), sound, () -> manager.startPlaying(context));
        SoundInstance instance = accessor.bettermusictoast$getCurrentMusic();
        if (instance != null && instance.getSound() == sound) {
            controller.expectReplay(instance, target);
            BetterMusicToast.LOGGER.info("Music PREVIOUS dispatched: {}", target.track().soundId());
        } else {
            BetterMusicToast.LOGGER.warn("Music PREVIOUS not dispatched: vanilla did not retain the selected resource");
        }
    }
}
