// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import java.util.ArrayList;
import java.util.List;
import io.github.pima95.musictoastenhanced.mixin.ContainerBoundsAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;

/** Per-current-screen inventory overlay. Mouse capture is separate from slot/item gestures. */
public final class InventoryToastOverlay {
    private static Screen owner;
    private static MusicToastControls controls;
    private static boolean drawing;
    private static List<MusicToastLayout.Bounds> occupied = List.of();
    private static boolean ownsPress;
    private InventoryToastOverlay() {}

    public static MusicToastControls active(Screen screen) { return drawing && screen == owner ? controls : null; }
    public static List<MusicToastLayout.Bounds> occupied() { return occupied; }

    /** Hide only the ordinary music notification when the persistent panel is actually visible.
     * Recheck the screen and item gesture so hidden/blocked overlays keep vanilla fallback. */
    public static boolean replacesTransientToast(Minecraft client) {
        Screen screen = client.gui.screen();
        if (screen != owner || controls == null || !controls.hasLayout() || !enabled(client, screen)) return false;
        return !itemGesture(client, (AbstractContainerScreen<?>) screen);
    }

    private static boolean enabled(Minecraft client, Screen screen) {
        return !io.github.pima95.musictoastenhanced.MusicToastEnhanced.DISABLE_CUSTOM_TOAST
                && client.gui.screen() == screen && client.player != null && screen instanceof AbstractContainerScreen<?>
                && client.options.musicToast().get().renderInPauseScreen() && client.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) > 0
                && ToastPreferences.get(client.gameDirectory.toPath()).inventory()
                && (!(screen instanceof InventoryToastExclusions extra) || !extra.musictoastenhanced$hideToast());
    }
    private static boolean itemGesture(Minecraft client, AbstractContainerScreen<?> screen) {
        var access = (ContainerBoundsAccessor)screen;
        // 26.2 removed the touchscreen drag fields and option. Normal carried
        // stacks and quick-crafting still own inventory input.
        return !screen.getMenu().getCarried().isEmpty() || access.musictoastenhanced$quickCrafting();
    }
    private static void forget() {
        if (controls != null) controls.cancelCapture();
        controls = null; owner = null; occupied = List.of();
    }
    private static List<MusicToastLayout.Bounds> bounds(Minecraft client, AbstractContainerScreen<?> screen) {
        var access = (ContainerBoundsAccessor)screen;
        int x = access.musictoastenhanced$left(), y = access.musictoastenhanced$top();
        int w = access.musictoastenhanced$width(), h = access.musictoastenhanced$height();
        var result = new ArrayList<MusicToastLayout.Bounds>();
        int tabs = screen instanceof CreativeModeInventoryScreen ? 29 : 0;
        result.add(new MusicToastLayout.Bounds(x - 1, y - tabs - 1, w + 2, h + 2 * tabs + 2));
        for (var slot : screen.getMenu().slots) {
            if (slot.isActive()) {
                int sx = x + slot.x - 1, sy = y + slot.y - 1;
                // The container background already protects every slot inside it.
                if (sx < x - 1 || sy < y - tabs - 1 || sx + 18 > x + w + 1 || sy + 18 > y + h + tabs + 1)
                    result.add(new MusicToastLayout.Bounds(sx, sy, 18, 18));
            }
        }
        for (var child : screen.children()) {
            if (child instanceof RecipeBookComponent<?> book) {
                if (book.isVisible()) {
                    // In 26.4 the book is a native container widget. Its active
                    // children include the tabs and any open recipe overlay.
                    result.add(new MusicToastLayout.Bounds(book.getX() - 32,
                            book.getY() - 2, book.getWidth() + 36, book.getHeight() + 4));
                    for (var entry : book.children()) {
                        if (entry instanceof AbstractWidget childWidget && !childWidget.isVisible()) continue;
                        var r = entry.getRectangle();
                        if (r.width() > 0 && r.height() > 0)
                            result.add(new MusicToastLayout.Bounds(r.left(), r.top(), r.width(), r.height()));
                    }
                }
            } else if (child instanceof AbstractWidget widget) {
                if (widget.isVisible()) result.add(new MusicToastLayout.Bounds(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()));
            } else {
                var r = child.getRectangle();
                if (r.width() > 0 && r.height() > 0)
                    result.add(new MusicToastLayout.Bounds(r.left(), r.top(), r.width(), r.height()));
            }
        }
        if ((screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)
                && client.player != null && !client.player.getActiveEffects().isEmpty()) {
            int effectX = x + w + 2, available = screen.width - effectX;
            if (available >= 32) {
                int count = client.player.getActiveEffects().size();
                int spacing = count > 5 ? 132 / (count - 1) : 33;
                result.add(new MusicToastLayout.Bounds(effectX, y, available >= 120 ? 120 : 32, 32 + (count - 1) * spacing));
            }
        }
        if (screen instanceof InventoryToastExclusions extra) result.addAll(extra.musictoastenhanced$additionalOccupiedBounds());
        return result;
    }

    public static void render(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        Minecraft client = Minecraft.getInstance();
        if (owner != screen) forget();
        if (!enabled(client, screen)) { if (controls != null) controls.suspendInventory(); return; }
        var container = (AbstractContainerScreen<?>)screen;
        if (itemGesture(client, container)) { if (controls != null) controls.suspendInventory(); return; }
        if (controls == null) {
            owner = screen;
            // Do not register as native container children; they would participate in slot focus and dragging.
            controls = new MusicToastControls(client, widget -> {});
        }
        occupied = bounds(client, container);
        controls.beginFrame(mouseX, mouseY);
        NowPlayingToast.tickMusicNotes();
        drawing = true;
        graphics.pose().pushMatrix().identity();
        try { NowPlayingToast.extractToast(graphics, client.font); }
        finally { graphics.pose().popMatrix(); drawing = false; }
    }

    public static boolean click(Screen screen, MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (ownsPress && controls != null) controls.cancelCapture();
        ownsPress = false;
        Minecraft client = Minecraft.getInstance();
        if (screen != owner || controls == null || !enabled(client, screen)
                || itemGesture(client, (AbstractContainerScreen<?>)screen) || !controls.hasLayout()) return false;
        // Recompute bounds in case a recipe book or modded panel moved since the last frame.
        if (!occupied.equals(bounds(client, (AbstractContainerScreen<?>)screen))) return false;
        ownsPress = controls.click(event, doubleClick);
        return ownsPress;
    }
    public static boolean drag(Screen screen, MouseButtonEvent event, double dx, double dy) {
        if (!ownsPress || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (screen == owner && controls != null && enabled(Minecraft.getInstance(), screen)
                && !itemGesture(Minecraft.getInstance(), (AbstractContainerScreen<?>)screen)) {
            controls.drag(event, dx, dy);
        }
        return true;
    }
    public static boolean release(Screen screen, MouseButtonEvent event) {
        if (!ownsPress || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        ownsPress = false;
        if (screen == owner && controls != null) {
            if (enabled(Minecraft.getInstance(), screen)
                    && !itemGesture(Minecraft.getInstance(), (AbstractContainerScreen<?>)screen)
                    && occupied.equals(bounds(Minecraft.getInstance(), (AbstractContainerScreen<?>)screen)))
                controls.release(event);
            else controls.cancelCapture();
        }
        return true;
    }
}
