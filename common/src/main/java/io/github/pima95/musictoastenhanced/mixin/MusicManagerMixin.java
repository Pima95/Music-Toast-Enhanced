// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.music.MusicController;
import io.github.pima95.musictoastenhanced.music.MusicCommands;
import io.github.pima95.musictoastenhanced.music.MusicTrack;
import io.github.pima95.musictoastenhanced.music.MusicSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.client.sounds.MusicInfo;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe managed music and gate new tracks by the selected music source. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private SoundInstance currentMusic;
    @Unique private boolean musictoastenhanced$tracksDirectoryInitialized;

    // Do not stop a track when deselecting a pack. Block all new manager starts
    // (natural transitions, context changes and explicit calls), not other sounds.
    @Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
    private void musictoastenhanced$respectPackSelection(MusicInfo info, CallbackInfo ci) {
        if (!MusicCommands.minecraftPackEnabled(minecraft)) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void musictoastenhanced$advanceHistory(CallbackInfo ci) {
        if (!musictoastenhanced$tracksDirectoryInitialized) {
            musictoastenhanced$tracksDirectoryInitialized = true;
            try { LocalTrackLibrary.directory(minecraft.gameDirectory.toPath()); }
            catch (java.io.IOException | SecurityException e) {
                MusicToastEnhanced.LOGGER.warn("Could not initialize local tracks directory", e);
            }
        }
        if (currentMusic != null) MusicCommands.advanceAfterEnd(minecraft, currentMusic);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void musictoastenhanced$observeMusic(CallbackInfo ci) {
        MusicController controller = MusicController.getInstance();
        MusicTrack previous = controller.currentTrack().orElse(null);
        SoundInstance instance = currentMusic;
        controller.reconcileReplay(instance);
        MusicTrack observed = null;
        if (instance != null && instance.getSource() == SoundSource.MUSIC
                && minecraft.getSoundManager().isActive(instance)) {
            Sound resolved = instance.getSound();
            if (resolved != null && resolved != SoundManager.EMPTY_SOUND
                    && resolved != SoundManager.INTENTIONALLY_EMPTY_SOUND) {
                observed = new MusicTrack(instance.getLocation().toString(),
                        resolved.getLocation().toString(), resolved.getPath().toString());
            }
        }
        MusicController.Transition transition = controller.observe(observed == null ? null : instance, observed);
        switch (transition) {
            case STARTED, CHANGED -> {
                MusicSelection.record(observed);
                MusicToastEnhanced.LOGGER.info(
                        "Music {}: event={}, sound={}, resource={}, history={}",
                        transition, observed.eventId(), observed.soundId(), observed.resourcePath(),
                        controller.history().size());
            }
            case ENDED -> MusicToastEnhanced.LOGGER.info("Music ENDED: {}", previous.soundId());
            case NONE -> { }
        }
    }
}
