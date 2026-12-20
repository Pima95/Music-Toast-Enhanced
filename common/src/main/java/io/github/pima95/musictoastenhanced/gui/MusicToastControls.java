// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import java.util.ArrayList;
import java.util.function.Consumer;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.music.MusicCommands;
import io.github.pima95.musictoastenhanced.music.MusicProgressTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.PauseScreen;

/** One native widget group per PauseScreen; drawn only when vanilla draws the music panel. */
public final class MusicToastControls {
    private final MusicControlButton[] buttons;
    private final MusicSeekBar seekBar;
    private MusicToastLayout layout;
    private int mouseX, mouseY;
    private float delta;
    private String frameResult;
    private String lastResult;
    private boolean renderingPauseToast;
    private AbstractWidget captured;
    private final MusicToastFold fold = new MusicToastFold();
    private MusicToastFold.Frame foldFrame;
    private MusicToastLayout lastInventoryLayout;
    private java.util.List<MusicToastLayout.Bounds> lastInventoryBounds;
    private ToastPreferences.Values lastInventoryPrefs;
    private int lastInventoryWidth, lastInventoryHeight;
    private MusicToastLayout lastPauseLayout;
    private java.util.List<MusicToastLayout.Bounds> lastPauseBounds;
    private ToastPreferences.Values lastPausePrefs;
    private int lastPauseWidth, lastPauseHeight;
    public ToastPreferences.Size effectiveSize() { return layout.size(); }
    public boolean hasLayout() { return layout != null; }
    public boolean captureActive() { return captured != null; }

    public boolean click(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int button = event.button();
        if (clickFold(x, y, button)) return true;
        if (layout == null || button != InputConstants.MOUSE_BUTTON_LEFT || !layout.contains(x, y)
                || (foldFrame != null && !foldFrame.expanded())) return false;
        if (captured != null) cancelCapture();
        if (seekBar.mouseClicked(event, doubleClick)) captured = seekBar;
        else for (var control : buttons) if (control.mouseClicked(event, doubleClick)) { captured = control; break; }
        if (captured != null) { captured.setFocused(true); return true; }
        return false;
    }
    // In 26.3 the native container dispatches only to its first hovered child.
    // The full-width pause title can therefore mask our independently rendered widgets.
    // Give the toast first refusal, while leaving other clicks and keyboard navigation native.
    public boolean clickPause(PauseScreen screen, MouseButtonEvent event, boolean doubleClick) {
        if (!click(event, doubleClick)) return false;
        screen.setFocused(null);
        screen.setDragging(false);
        if (captured != null) captured.setFocused(true);
        return true;
    }

    public boolean drag(MouseButtonEvent event, double dx, double dy) {
        if (captured == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (captured.visible && captured.active) captured.mouseDragged(event, dx, dy);
        return true;
    }
    public boolean release(MouseButtonEvent event) {
        if (captured == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (captured.visible && captured.active) captured.mouseReleased(event);
        cancelCapture();
        return true;
    }
    public void cancelCapture() {
        if (captured != null) captured.setFocused(false);
        captured = null;
        seekBar.cancelDrag();
    }
    public void suspendInventory() { hide(); cancelCapture(); lastInventoryLayout = null; lastInventoryBounds = null; }
    private String lastTitle;
    private long titleSince;
    private final MusicProgressTracker progress = new MusicProgressTracker();

    public boolean renderingPauseToast() { return renderingPauseToast; }
    public void setRenderingPauseToast(boolean rendering) { renderingPauseToast = rendering; }

    public MusicToastControls(Minecraft client, Consumer<AbstractWidget> register) {
        buttons = new MusicControlButton[] {
            new MusicControlButton(MusicControlButton.Kind.PREVIOUS, () -> MusicCommands.previous(client)),
            new MusicControlButton(MusicControlButton.Kind.PLAY_PAUSE, () -> MusicCommands.togglePause(client)),
            new MusicControlButton(MusicControlButton.Kind.NEXT, () -> MusicCommands.next(client))
        };
        seekBar = new MusicSeekBar(client);
        register.accept(seekBar);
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
        foldFrame = null;
        hideWidgets();
    }

    private void hideWidgets() {
        seekBar.visible = false;
        seekBar.active = false;
        for (var button : buttons) {
            button.visible = false;
            button.active = false;
        }
    }

    public void beginToast() {
        hide();
        frameResult = "no vanilla background sprite intercepted";
    }

    /** Called at the real vanilla sprite draw, not from guessed screen coordinates.
     * Only accept unit-scale translations, keeping hitboxes aligned with the actual GUI.
     */
    public int place(GuiGraphicsExtractor g, PauseScreen screen, ToastPreferences.Values preferences) {
        if (layout != null) return 0;
        // The native pause title spans the full GUI as a widget but paints only
        // centered text. Do not treat its invisible margins as occupied space.
        var occupied = new ArrayList<MusicToastLayout.Bounds>();
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget widget) || !widget.visible
                    || widget instanceof MusicControlButton || widget == seekBar) continue;
            if (widget instanceof StringWidget && widget.getX() == 0
                    && widget.getWidth() == g.guiWidth()
                    && widget.getMessage().equals(screen.getTitle())) {
                occupied.add(MusicToastLayout.Bounds.centeredTitle(widget.getX(), widget.getY(),
                        widget.getWidth(), widget.getHeight(),
                        Minecraft.getInstance().font.width(widget.getMessage())));
            } else {
                // Keep all actual buttons (even disabled ones) and other visible widgets clear.
                occupied.add(new MusicToastLayout.Bounds(widget.getX(), widget.getY(),
                        widget.getWidth(), widget.getHeight()));
            }
        }
        if (!preferences.equals(lastPausePrefs) || !occupied.equals(lastPauseBounds)
                || lastPauseWidth != g.guiWidth() || lastPauseHeight != g.guiHeight()) {
            var preferred = MusicToastLayout.atCorner(preferences, g.guiWidth(), g.guiHeight());
            // Bottom corners prefer a smaller exact-corner panel to jumping up the screen.
            var fit = preferences.corner().bottom()
                    ? MusicToastLayout.adaptive(preferences, occupied, g.guiWidth(), g.guiHeight())
                    : preferred == null ? null : preferred.avoid(occupied, g.guiWidth(), g.guiHeight());
            if (!java.util.Objects.equals(lastPauseLayout, fit)) seekBar.cancelDrag();
            lastPauseLayout = fit;
            lastPauseBounds = java.util.List.copyOf(occupied);
            lastPausePrefs = preferences;
            lastPauseWidth = g.guiWidth();
            lastPauseHeight = g.guiHeight();
        }
        layout = lastPauseLayout;
        if (layout == null) {
            frameResult = "no collision-free location for extended toast: GUI=" + g.guiWidth() + "x" + g.guiHeight();
            return 0;
        }
        frameResult = "controls attached: requested=" + preferences.corner() + "/" + preferences.size()
                + ", GUI=" + g.guiWidth() + "x" + g.guiHeight() + ", toast=("
                + layout.x() + "," + layout.y() + "," + layout.width() + "," + layout.height() + ")";
        return layout.height();
    }

    public int placeInventory(GuiGraphicsExtractor g, ToastPreferences.Values preferences,
            java.util.List<MusicToastLayout.Bounds> occupied) {
        // Inventory renderer supplies an identity matrix. Keep one stable hitbox per frame.
        if (!preferences.equals(lastInventoryPrefs) || !occupied.equals(lastInventoryBounds)
                || lastInventoryWidth != g.guiWidth() || lastInventoryHeight != g.guiHeight()) {
            var next = MusicToastLayout.inventoryPlacement(preferences, occupied, g.guiWidth(), g.guiHeight());
            if (!java.util.Objects.equals(lastInventoryLayout, next)) seekBar.cancelDrag();
            lastInventoryLayout = next;
            lastInventoryBounds = java.util.List.copyOf(occupied);
            lastInventoryPrefs = preferences;
            lastInventoryWidth = g.guiWidth();
            lastInventoryHeight = g.guiHeight();
        }
        layout = lastInventoryLayout;
        if (layout == null) { frameResult = "inventory: no safe space"; return 0; }
        frameResult = "inventory: " + layout.size() + " at " + layout.x() + "," + layout.y();
        return layout.height();
    }

    public int placeCompact(MusicToastLayout compact) {
        layout = compact;
        frameResult = layout == null ? "compact: no safe space" : "compact: " + layout.size()
                + " at " + layout.x() + "," + layout.y();
        return layout == null ? 0 : layout.height();
    }

    public void resetFold() { fold.reset(); foldFrame = null; }
    public MusicToastFold.Frame updateFold(int screenWidth, boolean playing) {
        if (layout == null) return null;
        foldFrame = fold.update(layout, screenWidth, playing, System.nanoTime() / 1_000_000L, mouseX, mouseY);
        if (!foldFrame.expanded()) { cancelCapture(); hideWidgets(); }
        return foldFrame;
    }
    public boolean clickFold(double x, double y, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || foldFrame == null || !foldFrame.toggleAt(x, y)) return false;
        fold.toggle();
        cancelCapture();
        hideWidgets();
        return true;
    }
    public boolean showsTitle() {
        return layout != null && (foldFrame == null ? layout.showsHeader(mouseX, mouseY)
                : !foldFrame.collapsed() && (!foldFrame.expanded() || layout.showsHeader(mouseX, mouseY)));
    }
    public int foldHeaderInset() {
        return foldFrame != null && foldFrame.right() && layout.size() != ToastPreferences.Size.SMALL
                && foldFrame.hovered(mouseX, mouseY) ? 14 : 0;
    }
    public int foldTitleReserve() {
        return foldFrame != null && !foldFrame.right() && layout.size() != ToastPreferences.Size.SMALL
                && foldFrame.hovered(mouseX, mouseY) ? 14 : 0;
    }
    private static final net.minecraft.resources.Identifier[][] FOLD_SPRITES = {
        {foldSprite("small_left"), foldSprite("small_right")},
        {foldSprite("large_left"), foldSprite("large_right")}
    };
    private static net.minecraft.resources.Identifier foldSprite(String name) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath("musictoastenhanced", "toast/fold_" + name);
    }
    public void drawFoldArrow(GuiGraphicsExtractor g) {
        if (foldFrame == null || !foldFrame.arrowFits() || !foldFrame.hovered(mouseX, mouseY)) return;
        var a = foldFrame.arrow();
        int size = layout.size() == ToastPreferences.Size.SMALL ? 0 : 1;
        g.pose().pushMatrix().identity();
        try {
            g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                    FOLD_SPRITES[size][foldFrame.pointsLeft() ? 0 : 1],
                    a.x(), a.y(), a.width(), a.height());
        } finally { g.pose().popMatrix(); } 
    }

    /** Geometry for the shared note/title header in every effective size. */
    public MusicToastLayout headerLayout() { return layout; }

    /** Draw the actual vanilla localized title through a bounded, moving viewport. */
    public void drawTitle(GuiGraphicsExtractor g, Font font, Component title, int x, int y, int width, int color) {
        String key = title.getString();
        long now = System.nanoTime() / 1_000_000L;
        if (!key.equals(lastTitle)) {
            lastTitle = key;
            titleSince = now;
        }
        int textWidth = font.width(title);
        int clipLeft = Math.max(0, x), clipRight = Math.min(g.guiWidth(), x + width);
        int clipTop = Math.max(0, y - 1), clipBottom = Math.min(g.guiHeight(), y + 10);
        // Reject fully concealed text before submitting it.
        if (foldFrame != null && !foldFrame.expanded()) {
            var visible = foldFrame.visible();
            clipLeft = Math.max(clipLeft, visible.x());
            clipRight = Math.min(clipRight, visible.x() + visible.width());
            clipTop = Math.max(clipTop, visible.y());
            clipBottom = Math.min(clipBottom, visible.y() + visible.height());
        }
        if (clipLeft >= clipRight || clipTop >= clipBottom) return;
        int scroll = ScrollingTitle.offset(textWidth + 1, width, now - titleSince);
        int centered = layout != null && layout.size() != ToastPreferences.Size.LARGE && textWidth + 1 <= width
                ? (width - textWidth) / 2 : 0;
        if (textWidth + 1 <= width) {
            g.text(font, title, x + centered, y, color | 0xFF000000);
            return;
        }
        g.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        try {
            g.text(font, title, x + centered - scroll, y, color | 0xFF000000);
        } finally {
            g.disableScissor();
        }
    }

    private void drawProgress(GuiGraphicsExtractor g, Minecraft client, boolean idle) {
        var p = idle ? new MusicProgressTracker.Progress(Double.NaN, Double.NaN, null, null) : progress.sample(client);
        Font font = client.font;
        int x = layout.x() + 8, right = layout.x() + layout.width() - 8;
        int y = layout.y() + layout.vanillaHeight();
        String total = MusicProgressTracker.format(p.duration());
        // Reserve stable space for both clocks. The bar must not shift at 9:59 -> 10:00.
        int clockWidth = Math.max(font.width("--:--"), font.width(total));
        int start = x + clockWidth + 7, end = right - clockWidth - 7;
        seekBar.update(p, start, end, y + 4);
        String elapsed = MusicProgressTracker.format(seekBar.displayTime(mouseX, mouseY));
        g.text(font, elapsed, x, y, 0xFFE5E9E5);
        g.text(font, total, right - font.width(total), y, 0xFFE5E9E5);
        seekBar.extractRenderState(g, mouseX, mouseY, delta);
    }

    public void finishToast(GuiGraphicsExtractor g, Minecraft client, boolean idle) {
        if (frameResult != null && !frameResult.equals(lastResult)) {
            MusicToastEnhanced.LOGGER.info("Music toast UI: {}", frameResult);
            lastResult = frameResult;
        }
        if (layout == null) return;
        if (foldFrame != null && !foldFrame.expanded()) { hideWidgets(); return; }
        // Vanilla is finished; restore the caller's matrix in the mixin before drawing
        // native widgets in absolute GUI coordinates.
        boolean showButtons = layout.showsButtons(mouseX, mouseY);
        var state = showButtons ? MusicCommands.controls(client) : null;
        int accent = ToastPreferences.get(client.gameDirectory.toPath()).accent();
        seekBar.setAccent(accent);
        for (int i = 0; i < buttons.length; i++) {
            var button = buttons[i];
            button.setAccent(accent);
            button.setX(layout.buttonX(i));
            button.setY(layout.buttonY());
            button.updateState(showButtons && switch (i) {
                case 0 -> state.previous();
                case 1 -> !idle && state.pause();
                default -> state.next();
            }, showButtons && i == 1 && !idle && state.paused());
            button.visible = showButtons;
            if (!showButtons) button.active = false;
        }
        g.pose().pushMatrix().identity();
        try {
            if (layout.showsProgress()) drawProgress(g, client, idle);
            else seekBar.cancelDrag();
            if (showButtons) for (var button : buttons) button.extractRenderState(g, mouseX, mouseY, delta);
        } finally {
            g.pose().popMatrix();
        }
    }
}
