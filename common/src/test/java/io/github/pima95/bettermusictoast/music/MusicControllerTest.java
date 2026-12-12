// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.music;

import java.util.List;

/** Dependency-free regression checks, run by the musicHistoryTest Gradle task. */
public final class MusicControllerTest {
    private static final MusicTrack A = new MusicTrack("minecraft:music.game", "minecraft:music/a", "minecraft:sounds/music/a.ogg");
    private static final MusicTrack B = new MusicTrack("minecraft:music.game", "minecraft:music/b", "minecraft:sounds/music/b.ogg");

    public static void main(String[] args) {
        var c = new MusicController(3);
        var first = new Object();
        var second = new Object();
        check(c.state() == PlaybackState.IDLE && c.history().isEmpty(), "initial state");
        check(c.observe(null, null) == MusicController.Transition.NONE, "idle tick");
        check(c.observe(first, A) == MusicController.Transition.STARTED, "first track");
        check(c.state() == PlaybackState.ACTIVE && c.currentTrack().orElseThrow().equals(A), "active track");
        for (int i = 0; i < 100; i++) check(c.observe(first, A) == MusicController.Transition.NONE, "duplicate tick");
        check(c.history().equals(List.of(A)), "deduplicated history");
        check(c.observe(second, B) == MusicController.Transition.CHANGED, "same event, different resolved track");
        check(c.observe(new Object(), B) == MusicController.Transition.CHANGED, "repeat of same resource");
        check(c.history().equals(List.of(A, B, B)), "repeat recorded");
        var snapshot = c.history();
        check(c.observe(null, null) == MusicController.Transition.ENDED, "track ended");
        check(c.currentTrack().isEmpty() && c.state() == PlaybackState.IDLE, "cleared current track");
        check(c.observe(null, null) == MusicController.Transition.NONE, "no duplicate ending");
        check(c.observe(new Object(), A) == MusicController.Transition.STARTED, "restart");
        check(c.history().equals(List.of(B, B, A)), "capacity and eviction");
        check(snapshot.equals(List.of(A, B, B)), "stable snapshot");
        try { snapshot.clear(); throw new AssertionError("mutable snapshot"); }
        catch (UnsupportedOperationException expected) { }
        try { c.observe(null, B); throw new AssertionError("invalid observation accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("MusicController regression checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
