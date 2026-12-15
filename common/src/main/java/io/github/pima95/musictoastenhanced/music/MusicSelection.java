// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** Client-thread recency tracking; only explicit music commands change resolution. */
public final class MusicSelection {
    private static final RecentTrackSelector RECENT = new RecentTrackSelector(MusicController.HISTORY_CAPACITY);
    private static final ThreadLocal<Scope> NEXT = new ThreadLocal<>();
    private static final class Scope {
        SoundInstance instance;
        Sound selected;
        String forcedEvent;
        Sound forcedSound;
    }

    private MusicSelection() {}

    public static boolean forcedHistory() {
        Scope scope = NEXT.get();
        return scope != null && scope.forcedSound != null;
    }

    public static <T> T duringLocal(String event, Sound sound, java.util.function.Supplier<T> start) {
        Scope previous = NEXT.get();
        Scope scope = new Scope();
        scope.forcedEvent = event;
        scope.forcedSound = sound;
        NEXT.set(scope);
        try { return start.get(); }
        finally { if (previous == null) NEXT.remove(); else NEXT.set(previous); }
    }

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

    /** Resolve an exact historical resource against the current event before stopping music.
     * Bounded sampling handles weighted and nested events without caching stale sound objects.
     */
    static Sound findHistorical(SoundManager manager, ResourceLocation eventId, MusicTrack target) {
        if (LocalPlayback.HISTORY_EVENT.equals(target.eventId())) return LocalPlayback.historical(target);
        WeighedSoundEvents event = manager.getSoundEvent(eventId);
        if (event == null || event.getWeight() <= 0) return null;
        RandomSource random = RandomSource.create();
        for (int i = 0; i < 256; i++) {
            Sound candidate = event.getSound(random);
            if (playable(candidate) && candidate.getLocation().toString().equals(target.soundId())
                    && candidate.getPath().toString().equals(target.resourcePath())) return candidate;
        }
        return null;
    }

    static void duringHistorical(String event, Sound sound, Runnable start) {
        if (NEXT.get() != null) throw new IllegalStateException("Nested music command");
        Scope scope = new Scope();
        scope.forcedEvent = event;
        scope.forcedSound = sound;
        NEXT.set(scope);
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
                || event == null) return original;
        // Limit the override to the first music instance resolved by this command.
        if (scope.instance != null) return scope.instance == instance ? scope.selected : original;
        String eventId = instance.getLocation().toString();
        if (scope.forcedSound != null) {
            if (!eventId.equals(scope.forcedEvent)) return original;
            scope.instance = instance;
            scope.selected = scope.forcedSound;
            MusicToastEnhanced.LOGGER.info("Music HISTORY selected: event={}, sound={}",
                    eventId, scope.selected.getLocation());
            return scope.selected;
        }
        if (!playable(original)) return original;
        RandomSource random = RandomSource.create();
        Sound selected = RECENT.choose(eventId, original, () -> {
            Sound candidate = event.getSound(random);
            return playable(candidate) ? candidate : null;
        }, sound -> sound.getLocation().toString(), 32);
        scope.instance = instance;
        scope.selected = selected;
        RECENT.record(eventId, selected.getLocation().toString());
        MusicToastEnhanced.LOGGER.info("Music NEXT selected: event={}, sound={}, initial={}",
                eventId, selected.getLocation(), original.getLocation());
        return selected;
    }
}
