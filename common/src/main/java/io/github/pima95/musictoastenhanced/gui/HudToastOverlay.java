// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.mixin.MusicManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import java.util.ArrayList;
import java.util.List;

/** Interactive compact title panel; read-only opt-in gameplay HUD. */
public final class HudToastOverlay {
    private static MusicToastControls controls;
    private static boolean drawing;
    private static Object context;
    private static final CompactToastAnimation ANIMATION = new CompactToastAnimation();
    private static double portion;
    private static Component lastTitle;
    private static MusicToastLayout.Bounds visible;
    private static int frameWidth, frameHeight;
    private static MusicToastLayout compactLayout;
    private static boolean stacked;
    private static boolean titleInteractive;
    private static Screen pressOwner;
    private HudToastOverlay() {}

    private static Object context(Minecraft client) {
        if (MusicToastEnhanced.DISABLE_CUSTOM_TOAST || !client.options.musicToast().get().renderInPauseScreen()
                || client.options.getFinalSoundSourceVolume(SoundSource.MUSIC) <= 0) return null;
        var prefs = ToastPreferences.get(client.gameDirectory.toPath());
        if (client.gui.screen() instanceof TitleScreen title && prefs.titleToast()
                && !MusicToastEnhanced.DISABLE_TITLE_TOAST) return title;
        if (prefs.gameplayToast() && client.player != null && client.level != null && client.gui.screen() == null
                && !client.gui.hud.isHidden() && !client.getDebugOverlay().showDebugScreen()) return client.level;
        return null;
    }
    private static boolean playing(Minecraft client) {
        var music = ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic();
        return music != null && client.getSoundManager().isActive(music);
    }
    private static void reset(Object next) {
        context = next; visible = null; lastTitle = null; portion = 0; ANIMATION.reset();
        titleInteractive = false;
        if (controls != null) { controls.cancelCapture(); controls.hide(); controls.resetFold(); }
    }
    public static MusicToastControls active() { return drawing ? controls : null; }
    public static boolean interactiveTitle() { return drawing && titleInteractive; }
    public static MusicToastLayout layout() { return compactLayout; }
    public static Component title(Component current, boolean idle) {
        if (!idle) lastTitle = current;
        return titleInteractive && idle ? current : lastTitle;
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
        return current != null && (current instanceof TitleScreen || (current == context && (visible != null || !playing(client))));
    }
    /** Shift the native stack by actual visible panel height, without a gap. */
    public static float nativeToastY(Minecraft client, float original, int width, int slotHeight) {
        Object current = context(client);
        if (current == null || current != context || visible == null || client.gui.screen() != null) return original;
        return original + MusicToastLayout.compactStackOffset(visible, frameWidth, Math.max(160, width), stacked);
    }
    private static boolean acceptsInput(Screen screen) {
        Minecraft client = Minecraft.getInstance();
        return screen instanceof TitleScreen && context(client) == screen && context == screen
                && titleInteractive && controls != null && controls.hasLayout()
                && visible != null && screen.width == frameWidth && screen.height == frameHeight;
    }
    public static boolean click(Screen screen, MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (pressOwner != null && controls != null) controls.cancelCapture();
        pressOwner = null;
        if (!acceptsInput(screen)) return false;
        if (!controls.click(event, doubleClick)) return false;
        pressOwner = screen;
        return true;
    }
    public static boolean drag(Screen screen, MouseButtonEvent event, double dx, double dy) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || pressOwner != screen) return false;
        if (acceptsInput(screen)) controls.drag(event, dx, dy);
        return true;
    }
    public static boolean release(Screen screen, MouseButtonEvent event) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || pressOwner == null) return false;
        boolean owned = pressOwner == screen;
        pressOwner = null;
        if (controls != null) {
            if (owned && acceptsInput(screen)) controls.release(event);
            else controls.cancelCapture();
        }
        return owned;
    }
    public static void render(Minecraft client, GuiGraphicsExtractor g) { render(client, g, -1, -1, 0); }
    public static void render(Minecraft client, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        Object next = context(client);
        if (next != context) reset(next);
        visible = null;
        titleInteractive = false;
        if (next == null) return;
        boolean playing = playing(client);
        boolean title = client.gui.screen() instanceof TitleScreen;
        portion = title ? 1.0 : ANIMATION.update(playing, System.nanoTime() / 1_000_000L);
        if (portion <= 0) {
            if (!playing) lastTitle = null;
            if (controls != null) { controls.cancelCapture(); controls.hide(); }
            return;
        }
        if (controls == null) controls = new MusicToastControls(client, widget -> {});
        frameWidth = g.guiWidth(); frameHeight = g.guiHeight();
        var bounds = new ArrayList<MusicToastLayout.Bounds>();
        int w = frameWidth, h = frameHeight;
        var prefs = ToastPreferences.get(client.gameDirectory.toPath());
        int effectsBottom = 0;
        stacked = !title && prefs.corner() == ToastPreferences.Corner.TOP_RIGHT;
        if (!title) {
            bounds.add(new MusicToastLayout.Bounds(Math.max(0, w / 2 - 122), Math.max(0, h - 57), Math.min(w, 244), Math.min(h, 57)));
            // Vanilla HUD uses two rows of 24px icons with a 26px row pitch.
            for (var effect : client.player.getActiveEffects()) {
                if (effect.showIcon()) effectsBottom = Math.max(effectsBottom,
                        effect.getEffect().value().isBeneficial() ? 25 : 51);
            }
            if (client.isDemo() && effectsBottom > 0) effectsBottom += 15;
            if (effectsBottom > 0)
                bounds.add(new MusicToastLayout.Bounds(Math.max(0, w - 160), 0, Math.min(w, 160), effectsBottom));
            if (!stacked)
                bounds.add(new MusicToastLayout.Bounds(Math.max(0, w - 160), 0, Math.min(w, 160), Math.min(h, 160)));
        }
        compactLayout = MusicToastLayout.compactPlacement(prefs, title, effectsBottom, bounds, w, h);
        if (compactLayout == null) { controls.cancelCapture(); controls.hide(); return; }
        int x = animatedX(compactLayout, w);
        if (x + compactLayout.width() <= 0 || x >= w) {
            controls.cancelCapture(); controls.hide(); return;
        }
        // Fold hitboxes use actual visible geometry.
        titleInteractive = title;
        if (!titleInteractive) controls.cancelCapture();
        controls.beginFrame(titleInteractive ? mouseX : -1, titleInteractive ? mouseY : -1, delta);
        NowPlayingToast.tickMusicNotes();
        drawing = true;
        // The shared renderer already scopes its own identity matrix. Avoid an
        // extra pose-stack layer and fully off-screen draw submissions.
        try { NowPlayingToast.extractToast(g, client.font); }
        finally { drawing = false; }
    }
}
