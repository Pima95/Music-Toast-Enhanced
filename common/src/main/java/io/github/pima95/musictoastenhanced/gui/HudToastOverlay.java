// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.mixin.MusicManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import java.util.ArrayList;
import java.util.List;

/** Shared read-only compact panel for title screen and opt-in gameplay. */
public final class HudToastOverlay {
    private static MusicToastControls controls;
    private static boolean drawing;
    private static Object context;
    private static final CompactToastAnimation ANIMATION = new CompactToastAnimation();
    private static double portion;
    private static Component lastTitle;
    private static MusicToastLayout.Bounds visible;
    private static int frameWidth, frameHeight;
    private static List<MusicToastLayout.Bounds> obstacles = List.of();
    private HudToastOverlay() {}

    private static Object context(Minecraft client) {
        if (MusicToastEnhanced.DISABLE_CUSTOM_TOAST || !client.options.showNowPlayingToast().get()
                || client.options.getFinalSoundSourceVolume(SoundSource.MUSIC) <= 0) return null;
        var prefs = ToastPreferences.get(client.gameDirectory.toPath());
        if (client.screen instanceof TitleScreen title && prefs.titleToast()) return title;
        if (prefs.gameplayToast() && client.player != null && client.level != null && client.screen == null
                && !client.options.hideGui && !client.gui.getDebugOverlay().showDebugScreen()) return client.level;
        return null;
    }
    private static boolean playing(Minecraft client) {
        var music = ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic();
        return music != null && client.getSoundManager().isActive(music);
    }
    private static void reset(Object next) {
        context = next; visible = null; lastTitle = null; portion = 0; ANIMATION.reset();
        if (controls != null) controls.hide();
    }
    public static MusicToastControls active() { return drawing ? controls : null; }
    public static List<MusicToastLayout.Bounds> occupied(Minecraft client, GuiGraphics g) { return obstacles; }
    public static Component title(Component current, boolean idle) {
        if (!idle) lastTitle = current;
        return lastTitle;
    }
    public static int animatedX(MusicToastLayout layout, int width) {
        int distance = layout.x() + layout.width() / 2 >= width / 2
                ? width - layout.x() : -layout.x() - layout.width();
        return layout.x() + (int)Math.round(distance * (1 - portion));
    }
    public static void drawn(int x, int y, int w, int h) {
        int left = Math.max(0, x), right = Math.min(frameWidth, x + w);
        if (right > left) visible = new MusicToastLayout.Bounds(left, y, right - left, h);
    }
    public static boolean replacesTransientToast(Minecraft client) {
        Object current = context(client);
        // Keep vanilla fallback if the active track cannot fit in a compact panel.
        return current != null && current == context && (visible != null || !playing(client));
    }
    /** Shift the entire native right-hand stack by whole slots only while actual
     * compact pixels occupy its upper-right region. Preserve vanilla ordering. */
    public static float nativeToastY(Minecraft client, float original, int width, int slotHeight) {
        Object current = context(client);
        if (current == null || current != context || visible == null || client.screen != null) return original;
        int right = visible.x() + visible.width();
        if (visible.y() >= slotHeight || right <= frameWidth - Math.max(160, width)) return original;
        return original + slotHeight * ((visible.y() + visible.height() + slotHeight - 1) / slotHeight);
    }
    public static void render(Minecraft client, GuiGraphics g) {
        Object next = context(client);
        if (next != context) reset(next);
        visible = null;
        if (next == null) return;
        boolean playing = playing(client);
        portion = ANIMATION.update(playing, System.nanoTime() / 1_000_000L);
        if (portion <= 0 && !playing) { lastTitle = null; return; }
        if (controls == null) controls = new MusicToastControls(client, widget -> {});
        frameWidth = g.guiWidth(); frameHeight = g.guiHeight();
        var bounds = new ArrayList<MusicToastLayout.Bounds>();
        int w = frameWidth, h = frameHeight;
        if (client.screen instanceof TitleScreen title) {
            for (var child : title.children()) if (child instanceof AbstractWidget widget && widget.visible)
                bounds.add(new MusicToastLayout.Bounds(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()));
            // Central logo/splash and bottom version/copyright text.
            bounds.add(new MusicToastLayout.Bounds(Math.max(0, w / 2 - 150), 0, Math.min(w, 300), 76));
            bounds.add(new MusicToastLayout.Bounds(0, Math.max(0, h - 12), w, Math.min(h, 12)));
        } else {
            bounds.add(new MusicToastLayout.Bounds(Math.max(0, w / 2 - 122), Math.max(0, h - 57), Math.min(w, 244), Math.min(h, 57)));
            if (!client.player.getActiveEffects().isEmpty())
                bounds.add(new MusicToastLayout.Bounds(Math.max(0, w - 160), 0, Math.min(w, 160), 54));
            // The compact toast can use the first right-hand slot or a free area
            // outside the normal five-slot stack. Never relocate it into a middle
            // slot, where it could cover a second simultaneous advancement.
            // On short GUI surfaces preserve the entire native stack instead.
            int stackTop = h < 192 ? 0 : 32;
            int stackHeight = Math.max(0, Math.min(h, 160) - stackTop);
            if (stackHeight > 0) bounds.add(new MusicToastLayout.Bounds(Math.max(0, w - 160),
                    stackTop, Math.min(w, 160), stackHeight));
        }
        obstacles = List.copyOf(bounds);
        controls.beginFrame(-1, -1, 0);
        NowPlayingToast.tickMusicNotes();
        drawing = true;
        g.pose().pushMatrix().identity();
        try { NowPlayingToast.renderToast(g, client.font); }
        finally { g.pose().popMatrix(); drawing = false; }
    }
}
