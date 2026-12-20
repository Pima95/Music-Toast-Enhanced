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
import net.minecraft.sounds.Music;
import net.minecraft.client.sounds.SoundEngine;
import io.github.pima95.musictoastenhanced.music.LocalPlayback;
import org.spongepowered.asm.mixin.injection.Redirect;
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
    @Shadow private int nextSongDelay;
    @Unique private boolean musictoastenhanced$hadLocal;
    @Unique private boolean musictoastenhanced$wasAudible;
    @Unique private boolean musictoastenhanced$wasPreparing;
    @Unique private net.minecraft.client.multiplayer.ClientLevel musictoastenhanced$lastLevel;
    @Unique private boolean musictoastenhanced$tracksDirectoryInitialized;

    // Do not stop a track when deselecting a pack. Block all new manager starts
    // (natural transitions, context changes and explicit calls), not other sounds.
    @Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
    private void musictoastenhanced$respectPackSelection(Music info, CallbackInfo ci) {
        if (!LocalPlayback.canStart() && (!MusicCommands.minecraftPackEnabled(minecraft)
                || (LocalPlayback.available() && !LocalPlayback.nativeEligible(minecraft, minecraft.getSituationalMusic())))) ci.cancel();
    }

    @Redirect(method = "startPlaying", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundManager;play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;"))
    private SoundEngine.PlayResult musictoastenhanced$playSelected(SoundManager manager, SoundInstance instance, Music info) {
        SoundEngine.PlayResult result;
        if (MusicSelection.forcedHistory()) {
            result = manager.play(instance);
        } else {
            boolean nativeEnabled = MusicCommands.minecraftPackEnabled(minecraft);
            boolean nativeEligible = !LocalPlayback.available() ? nativeEnabled
                    : LocalPlayback.nativeEligible(minecraft, minecraft.getSituationalMusic());
            var local = LocalPlayback.choose(nativeEligible,
                    io.github.pima95.musictoastenhanced.gui.ToastPreferences.get(minecraft.gameDirectory.toPath()).shuffle());
            result = local == null ? manager.play(instance)
                    : MusicSelection.duringLocal(instance.getIdentifier().toString(), local.sound(), () -> manager.play(instance));
        }
        if (result != SoundEngine.PlayResult.NOT_STARTED) LocalPlayback.started(instance, info);
        return result;
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;getSituationalMusic()Lnet/minecraft/sounds/Music;"))
    private Music musictoastenhanced$localContext(Minecraft client) {
        return LocalPlayback.context(client, client.getSituationalMusic(), currentMusic);
    }

    // Since 1.21.11 the environmental gain is queried separately from the
    // Music record. Preserve the native gain for vanilla, but keep selected
    // local tracks audible in otherwise silent biomes.
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;getMusicVolume()F"))
    private float musictoastenhanced$localGain(Minecraft client) {
        if (LocalPlayback.track(currentMusic) != null
                || (currentMusic == null && LocalPlayback.available()
                    && !LocalPlayback.nativeEligible(client, client.getSituationalMusic()))) return 1.0F;
        return client.getMusicVolume();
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
        LocalPlayback.ensure(minecraft);
        boolean local = LocalPlayback.available();
        boolean preparing = LocalPlayback.preparing();
        boolean audible = minecraft.options.getFinalSoundSourceVolume(SoundSource.MUSIC) > 0;
        boolean worldChanged = minecraft.level != null && minecraft.level != musictoastenhanced$lastLevel;
        // A catalog can finish while muted or in the main menu. Re-evaluate the
        // initial wake when entering a world or unmuting, but leave normal gaps alone.
        if (io.github.pima95.musictoastenhanced.music.LocalStartPolicy.wake(local,
                musictoastenhanced$hadLocal, audible, musictoastenhanced$wasAudible, worldChanged,
                currentMusic == null) || (musictoastenhanced$wasPreparing && !preparing && local && audible && currentMusic == null)) {
            nextSongDelay = 0;
            MusicToastEnhanced.LOGGER.debug("Local music scheduler wake: ready={}, audible={}, worldChanged={}",
                    local, audible, worldChanged);
        }
        musictoastenhanced$wasPreparing = preparing;
        musictoastenhanced$hadLocal = local;
        musictoastenhanced$wasAudible = audible;
        musictoastenhanced$lastLevel = minecraft.level;
        if (currentMusic != null) MusicCommands.advanceAfterEnd(minecraft, currentMusic);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void musictoastenhanced$observeMusic(CallbackInfo ci) {
        io.github.pima95.musictoastenhanced.music.MusicDucking.tick(minecraft, currentMusic);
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
                observed = new MusicTrack(LocalPlayback.track(instance) == null
                        ? instance.getIdentifier().toString() : LocalPlayback.HISTORY_EVENT,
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
