// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.audio.MusicDuckChannel;
import io.github.pima95.musictoastenhanced.mixin.SoundEngineAccessor;
import io.github.pima95.musictoastenhanced.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundSource;

/** Observe only sounds already playing on this client; no world scan or packets. */
public final class MusicDucking {
    private static final MusicDuckState ENVELOPE = new MusicDuckState();
    private static ClientLevel level;
    private static ChannelAccess.ChannelHandle previous;
    private static float applied = 1.0F;
    private MusicDucking() {}

    public static void tick(Minecraft client, SoundInstance music) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).musictoastenhanced$getSoundEngine();
        var channels = ((SoundEngineAccessor) engine).musictoastenhanced$getChannels();
        boolean note = false, record = false;
        if (level != client.level) {
            level = client.level;
            ENVELOPE.reset();
        }
        // No scan in menus, muted audio or without a managed music channel.
        if (music != null && channels.containsKey(music) && client.level != null && client.player != null && !client.isPaused()
                && client.options.getFinalSoundSourceVolume(SoundSource.MUSIC) > 0
                && client.options.getFinalSoundSourceVolume(SoundSource.RECORDS) > 0) {
            for (var entry : channels.entrySet()) {
                var sound = entry.getKey();
                if (sound.getSource() != SoundSource.RECORDS || entry.getValue().isStopped()
                        || sound.getVolume() <= 0) continue;
                boolean isNote = sound.getIdentifier().getPath().startsWith("block.note_block.");
                double dx = sound.getX() - client.player.getX(), dy = sound.getY() - client.player.getY(),
                        dz = sound.getZ() - client.player.getZ();
                double range = isNote ? 32.0 : 64.0;
                if (dx * dx + dy * dy + dz * dz > range * range) continue;
                if (isNote) note = true; else record = true;
                if (note && record) break;
            }
        }
        if (client.level == null || client.player == null || client.isPaused()
                || client.options.getFinalSoundSourceVolume(SoundSource.RECORDS) <= 0) ENVELOPE.reset();
        float gain = ENVELOPE.tick(note, record);
        var handle = music == null || music.getSource() != SoundSource.MUSIC ? null : channels.get(music);
        if (handle != null && handle.isStopped()) handle = null;
        if (handle != previous) {
            if (previous != null && !previous.isStopped())
                previous.execute(channel -> ((MusicDuckChannel) channel).musictoastenhanced$duck(1.0F));
            previous = handle;
            applied = 1.0F;
        }
        if (handle != null && gain != applied) {
            handle.execute(channel -> ((MusicDuckChannel) channel).musictoastenhanced$duck(gain));
            applied = gain;
        }
    }
}
