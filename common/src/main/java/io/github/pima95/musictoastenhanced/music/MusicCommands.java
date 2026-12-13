// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.mixin.MusicManagerAccessor;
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

    /** Native pack selection is independent of vanilla volume and frequency preferences. */
    public static boolean minecraftPackEnabled(Minecraft minecraft) {
        return io.github.pima95.musictoastenhanced.gui.ToastPreferences
                .get(minecraft.gameDirectory.toPath()).minecraftPackEnabled();
    }

    private static MusicInfo context(Minecraft minecraft) {
        if (!minecraftPackEnabled(minecraft) && !LocalPlayback.available()) return null;
        if (minecraft.options.getFinalSoundSourceVolume(SoundSource.MUSIC) <= 0.0F) return null;
        MusicInfo info = LocalPlayback.context(minecraft, minecraft.getSituationalMusic(), managed(minecraft.getMusicManager()));
        return info != null && info.music() != null && info.volume() > 0.0F ? info : null;
    }

    private static java.util.function.Predicate<MusicTrack> allowed(Minecraft client, MusicInfo info) {
        String event = event(info).toString();
        boolean nativeEligible = !LocalPlayback.available() ? minecraftPackEnabled(client)
                : LocalPlayback.nativeEligible(client, client.getSituationalMusic());
        return track -> LocalPlayback.HISTORY_EVENT.equals(track.eventId())
                ? LocalPlayback.selected(track.resourcePath())
                : nativeEligible && track.eventId().equals(event);
    }

    private static ResourceLocation event(MusicInfo info) {
        return info.music().event().value().location();
    }

    private static SoundInstance managed(MusicManager manager) {
        return ((MusicManagerAccessor) manager).musictoastenhanced$getCurrentMusic();
    }

    public static void next(Minecraft minecraft) {
        MusicInfo info = context(minecraft);
        if (info == null) return;
        MusicManager manager = minecraft.getMusicManager();
        MusicController controller = MusicController.getInstance();
        controller.reconcileReplay(managed(manager));
        if (controller.hasPendingReplay()) return;
        var target = controller.forwardTarget(allowed(minecraft, info));
        if (target != null) {
            replay(minecraft, info, target, "FORWARD");
            return;
        }
        MusicToastEnhanced.LOGGER.info("Music NEXT requested: new vanilla selection");
        manager.stopPlaying();
        MusicSelection.duringNext(() -> manager.startPlaying(info));
        MusicToastEnhanced.LOGGER.info("Music NEXT dispatched: vanilla startPlaying invoked");
    }

    public static void previous(Minecraft minecraft) {
        MusicInfo info = context(minecraft);
        if (info == null) return;
        MusicController controller = MusicController.getInstance();
        controller.reconcileReplay(managed(minecraft.getMusicManager()));
        var target = controller.previousTarget(allowed(minecraft, info));
        if (target == null) {
            MusicToastEnhanced.LOGGER.info("Music PREVIOUS ignored: no earlier track for {}", event(info));
            return;
        }
        replay(minecraft, info, target, "PREVIOUS");
    }

    /**
     * Called before vanilla's music tick, only for the same previously observed
     * instance after the engine reports it inactive. Context changes and audio
     * resets must not be interpreted as natural completion.
     */
    public static boolean advanceAfterEnd(Minecraft minecraft, SoundInstance ended) {
        MusicController controller = MusicController.getInstance();
        if (!controller.isObserved(ended) || controller.hasPendingReplay()
                || minecraft.getSoundManager().isActive(ended)) return false;
        MusicInfo info = context(minecraft);
        if (info == null || (LocalPlayback.track(ended) == null && !event(info).equals(ended.getLocation()))) return false;
        var target = controller.forwardTarget(allowed(minecraft, info));
        return target != null && replay(minecraft, info, target, "AUTO_FORWARD");
    }

    private static boolean replay(Minecraft minecraft, MusicInfo info, MusicNavigation.Target target, String action) {
        ResourceLocation eventId = event(info);
        Sound sound = MusicSelection.findHistorical(minecraft.getSoundManager(), eventId, target.track());
        if (sound == null) {
            MusicToastEnhanced.LOGGER.info("Music {} ignored: historical resource not resolved: {}", action, target.track().soundId());
            return false;
        }
        MusicManager manager = minecraft.getMusicManager();
        manager.stopPlaying();
        MusicSelection.duringHistorical(eventId.toString(), sound, () -> manager.startPlaying(info));
        SoundInstance instance = managed(manager);
        if (instance != null && instance.getSound() == sound) {
            MusicController.getInstance().expectReplay(instance, target);
            MusicToastEnhanced.LOGGER.info("Music {} dispatched: {}", action, target.track().soundId());
            return true;
        }
        MusicToastEnhanced.LOGGER.warn("Music {} not dispatched: vanilla did not retain the selected resource", action);
        return false;
    }

    public record ControlState(boolean previous, boolean pause, boolean next, boolean paused) {}

    /** Read-only snapshot for the native widgets; no audio operation is dispatched here. */
    public static ControlState controls(Minecraft minecraft) {
        MusicInfo info = context(minecraft);
        MusicController controller = MusicController.getInstance();
        SoundInstance instance = managed(minecraft.getMusicManager());
        boolean pending = controller.hasPendingReplay();
        return new ControlState(info != null && !pending && controller.previousTarget(allowed(minecraft, info)) != null,
                MusicChannelController.available(minecraft, instance),
                info != null && !pending,
                MusicChannelController.paused(minecraft, instance));
    }

    public static void togglePause(Minecraft minecraft) {
        MusicChannelController.toggle(minecraft, managed(minecraft.getMusicManager()));
    }
}
