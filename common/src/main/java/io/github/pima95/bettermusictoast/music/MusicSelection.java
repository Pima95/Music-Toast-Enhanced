// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import io.github.pima95.bettermusictoast.BetterMusicToast;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Client-thread recency tracking; only an explicit Next command changes resolution. */
public final class MusicSelection {
    private static final RecentTrackSelector RECENT = new RecentTrackSelector(64);
    private static final ThreadLocal<Scope> NEXT = new ThreadLocal<>();
    private static final class Scope {
        SoundInstance instance;
        Sound selected;
    }

    private MusicSelection() {}

    public static void record(MusicTrack track) {
        RECENT.record(track.eventId(), track.soundId());
    }

    public static void duringNext(Runnable start) {
        if (NEXT.get() != null) {
            start.run();
            return;
        }
        NEXT.set(new Scope());
        try {
            start.run();
        } finally {
            NEXT.remove();
        }
    }

    private static boolean playable(Sound sound) {
        return sound != null && sound != SoundManager.EMPTY_SOUND
                && sound != SoundManager.INTENTIONALLY_EMPTY_SOUND;
    }

    public static Sound select(SoundInstance instance, WeighedSoundEvents event, Sound original) {
        Scope scope = NEXT.get();
        if (scope == null || instance.getSource() != SoundSource.MUSIC
                || event == null || !playable(original)) return original;
        // Limit the override to the first music instance resolved by this command.
        if (scope.instance != null) return scope.instance == instance ? scope.selected : original;
        String eventId = instance.getLocation().toString();
        RandomSource random = RandomSource.create();
        Sound selected = RECENT.choose(eventId, original, () -> {
            Sound candidate = event.getSound(random);
            return playable(candidate) ? candidate : null;
        }, sound -> sound.getLocation().toString(), 32);
        scope.instance = instance;
        scope.selected = selected;
        RECENT.record(eventId, selected.getLocation().toString());
        BetterMusicToast.LOGGER.info("Music NEXT selected: event={}, sound={}, initial={}",
                eventId, selected.getLocation(), original.getLocation());
        return selected;
    }
}
