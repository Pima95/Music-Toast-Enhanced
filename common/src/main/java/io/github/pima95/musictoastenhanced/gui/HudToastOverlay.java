// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.sounds.SoundSource;
import java.util.ArrayList;

/** Read-only small panel during normal gameplay, using the existing scoped renderer. */
public final class HudToastOverlay {
    private static MusicToastControls controls;
    private static boolean drawing;
    private HudToastOverlay() {}

    private static boolean enabled(Minecraft client) {
        return !MusicToastEnhanced.DISABLE_CUSTOM_TOAST && client.player != null && client.level != null
                && client.screen == null && !client.options.hideGui
                && !client.gui.getDebugOverlay().showDebugScreen()
                && client.options.showNowPlayingToast().get()
                && client.options.getFinalSoundSourceVolume(SoundSource.MUSIC) > 0;
    }

    public static MusicToastControls active() { return drawing ? controls : null; }

    public static boolean replacesTransientToast(Minecraft client) {
        return enabled(client) && controls != null && controls.hasLayout();
    }

    public static java.util.List<MusicToastLayout.Bounds> occupied(Minecraft client, GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight();
        var bounds = new ArrayList<MusicToastLayout.Bounds>();
        // Reserve central hotbar, offhand and health/experience region.
        bounds.add(new MusicToastLayout.Bounds(Math.max(0, w / 2 - 122), Math.max(0, h - 57),
                Math.min(w, 244), Math.min(h, 57)));
        if (!client.player.getActiveEffects().isEmpty())
            bounds.add(new MusicToastLayout.Bounds(Math.max(0, w - 160), 0, Math.min(w, 160), 54));
        return bounds;
    }

    public static void render(Minecraft client, GuiGraphics g) {
        if (!enabled(client)) {
            if (controls != null) controls.hide();
            return;
        }
        if (controls == null) controls = new MusicToastControls(client, widget -> {});
        controls.beginFrame(-1, -1, 0);
        drawing = true;
        g.pose().pushMatrix().identity();
        try { NowPlayingToast.renderToast(g, client.font); }
        finally { g.pose().popMatrix(); drawing = false; }
    }
}
