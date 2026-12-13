// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.CompletableFuture;
import io.github.pima95.musictoastenhanced.music.LocalPlayback;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
    @Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
    private void musictoastenhanced$localStream(ResourceLocation id, boolean loop,
            CallbackInfoReturnable<CompletableFuture<AudioStream>> cir) {
        var track = LocalPlayback.track(id);
        if (track == null) return;
        cir.setReturnValue(CompletableFuture.supplyAsync(() -> {
            try { return track.audio().open(); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        }));
    }
}
