// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.gui;

import java.util.function.Consumer;
import io.github.pima95.bettermusictoast.music.MusicCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;

/** One native widget group per PauseScreen; drawn only when vanilla draws the music panel. */
public final class MusicToastControls {
    private final MusicControlButton[] buttons;
    private MusicToastLayout layout;
    private int mouseX, mouseY;
    private float delta;
    private boolean translated;

    public MusicToastControls(Minecraft client, Consumer<AbstractWidget> register) {
        buttons = new MusicControlButton[] {
            new MusicControlButton(MusicControlButton.Kind.PREVIOUS, () -> MusicCommands.previous(client)),
            new MusicControlButton(MusicControlButton.Kind.PLAY_PAUSE, () -> MusicCommands.togglePause(client)),
            new MusicControlButton(MusicControlButton.Kind.NEXT, () -> MusicCommands.next(client))
        };
        for (var button : buttons) register.accept(button);
    }

    public void beginFrame(int x, int y, float delta) {
        mouseX = x;
        mouseY = y;
        this.delta = delta;
        hide();
    }

    public void hide() {
        layout = null;
        for (var button : buttons) {
            button.visible = false;
            button.active = false;
        }
    }

    public void beginToast() {
        hide();
        translated = false;
    }

    /** Called at the real vanilla sprite draw, not from guessed screen coordinates.
     * Only accept unit-scale translations, keeping hitboxes aligned with the actual GUI.
     */
    public int expand(GuiGraphics g, PauseScreen screen, int x, int y, int w, int h) {
        if (layout != null || translated) return h;
        var pose = g.pose();
        if (pose.m00() != 1 || pose.m11() != 1 || pose.m01() != 0 || pose.m10() != 0) return h;
        int tx = Math.round(pose.m20()), ty = Math.round(pose.m21());
        if (Math.abs(tx - pose.m20()) > 0.001f || Math.abs(ty - pose.m21()) > 0.001f) return h;
        MusicToastLayout fit = MusicToastLayout.fit(x + tx, y + ty, w, h, g.guiWidth(), g.guiHeight());
        if (fit == null) return h;
        // Do not cover other native pause-menu buttons at small window sizes.
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget widget) || !widget.visible
                    || widget instanceof MusicControlButton) continue;
            if (fit.x() < widget.getRight() && fit.x() + fit.width() > widget.getX()
                    && fit.y() < widget.getBottom() && fit.y() + fit.height() > widget.getY()) return h;
        }
        layout = fit;
        if (fit.shift() != 0) {
            pose.translate(0, fit.shift());
            translated = true;
        }
        return fit.height();
    }

    public void finishToast(GuiGraphics g, Minecraft client) {
        if (layout == null) return;
        // Vanilla is finished; restore the caller's matrix in the mixin before drawing
        // native widgets in absolute GUI coordinates.
        var state = MusicCommands.controls(client);
        for (int i = 0; i < buttons.length; i++) {
            var button = buttons[i];
            button.setX(layout.buttonX(i));
            button.setY(layout.buttonY());
            button.updateState(switch (i) {
                case 0 -> state.previous();
                case 1 -> state.pause();
                default -> state.next();
            }, i == 1 && state.paused());
            button.visible = true;
        }
        g.pose().pushMatrix().identity();
        try {
            for (var button : buttons) button.render(g, mouseX, mouseY, delta);
        } finally {
            g.pose().popMatrix();
        }
    }
}
