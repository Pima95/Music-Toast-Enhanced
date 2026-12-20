// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.gui.MusicToastControls;
import io.github.pima95.musictoastenhanced.gui.MusicToastHost;
import io.github.pima95.musictoastenhanced.gui.ToastPreferences;
import io.github.pima95.musictoastenhanced.gui.InventoryToastOverlay;
import io.github.pima95.musictoastenhanced.gui.HudToastOverlay;
import io.github.pima95.musictoastenhanced.music.TrackTitle;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.locale.Language;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Enhanced static panels, with a separate guard against duplicate inventory notifications. */
@Mixin(NowPlayingToast.class)
public abstract class NowPlayingToastMixin {
    @Shadow @Final private static Identifier NOW_PLAYING_BACKGROUND_SPRITE;
    @Shadow @Final private static Identifier MUSIC_NOTES_SPRITE;
    @Shadow @Final private static int TEXT_COLOR;
    @Shadow private static int musicNoteColor;
    @Shadow private static Component getNowPlayingString(String key) { throw new AssertionError(); }

    // The instance render belongs to the temporary vanilla notification. The
    // persistent inventory panel calls the static extractToast directly.
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void musictoastenhanced$hideDuplicateInventoryToast(GuiGraphicsExtractor graphics, Font font, long time, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (!client.options.musicToast().get().renderToast() || !musictoastenhanced$visible(client)) { ci.cancel(); return; }
        if (io.github.pima95.musictoastenhanced.MusicToastEnhanced.DISABLE_CUSTOM_TOAST) return;
        if (InventoryToastOverlay.replacesTransientToast(client)
                || HudToastOverlay.replacesTransientToast(client)) ci.cancel();
    }

    @Unique private static boolean musictoastenhanced$visible(Minecraft client) {
        return client.options.musicToast().get().renderInPauseScreen()
                && client.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) > 0;
    }

    @Unique private static String musictoastenhanced$lastKey;
    @Unique private static Component musictoastenhanced$lastTitle;

    // Vanilla uses this helper for both notification text and its width.
    // Resolve only the matching song, never reinterpret an unrelated key.
    @Inject(method = "getNowPlayingString", at = @At("HEAD"), cancellable = true)
    private static void musictoastenhanced$resolveNotificationTitle(String key, CallbackInfoReturnable<Component> cir) {
        if (key == null || io.github.pima95.musictoastenhanced.MusicToastEnhanced.DISABLE_CUSTOM_TOAST) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null) return;
        if (key.equals(client.getMusicManager().getCurrentMusicTranslationKey())) {
            Component resolved = musictoastenhanced$resolvedTitle(client);
            if (resolved != null) {
                musictoastenhanced$lastKey = key;
                musictoastenhanced$lastTitle = resolved;
                cir.setReturnValue(resolved);
                return;
            }
        }
        // Keep the correct title for an outgoing toast even after the track stops.
        if (key.equals(musictoastenhanced$lastKey) && musictoastenhanced$lastTitle != null)
            cir.setReturnValue(musictoastenhanced$lastTitle);
    }

    @Inject(method = "extractToast", at = @At("HEAD"), cancellable = true)
    private static void musictoastenhanced$renderFixed(GuiGraphicsExtractor graphics, Font font, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        // Cancel the vanilla fallback too, not just the custom renderer.
        if (!musictoastenhanced$visible(client)) {
            ci.cancel();
            return;
        }
        if (io.github.pima95.musictoastenhanced.MusicToastEnhanced.DISABLE_CUSTOM_TOAST) return;
        MusicToastControls inventory = InventoryToastOverlay.active(client.gui.screen());
        boolean inInventory = inventory != null;
        MusicToastControls hud = HudToastOverlay.active();
        boolean inHud = hud != null;
        PauseScreen screen = client.gui.screen() instanceof PauseScreen pause ? pause : null;
        MusicToastControls controls;
        if (inHud) controls = hud;
        else if (inInventory) controls = inventory;
        else {
            if (screen == null || !screen.showsPauseMenu()) return;
            controls = ((MusicToastHost) screen).musictoastenhanced$controls();
            if (controls == null || !controls.renderingPauseToast()) return;
        }

        String currentSong = client.getMusicManager().getCurrentMusicTranslationKey();
        var instance = ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic();
        boolean idle = instance == null || !client.getSoundManager().isActive(instance);
        Component title = idle ? Component.translatable("gui.musictoastenhanced.idle")
                : musictoastenhanced$title(client, currentSong);
        if (inHud) {
            title = HudToastOverlay.title(title, idle);
            if (title == null) { ci.cancel(); return; }
        }
        var preferences = ToastPreferences.get(client.gameDirectory.toPath());
        if (inHud) preferences = preferences.withSize(ToastPreferences.Size.SMALL);
        controls.beginToast();
        graphics.pose().pushMatrix().identity();
        boolean drawn = false;
        try {
            int height = inHud ? controls.placeCompact(HudToastOverlay.layout())
                    : inInventory ? controls.placeInventory(graphics, preferences, InventoryToastOverlay.occupied())
                    : controls.place(graphics, screen, preferences);
            if (height > 0) {
                var size = controls.effectiveSize();
                int width = size.width();
                var panel = controls.headerLayout();
                boolean interactive = !inHud || HudToastOverlay.interactiveTitle();
                var fold = interactive ? controls.updateFold(graphics.guiWidth(), !idle) : null;
                int x = fold != null ? fold.drawX() : inHud ? HudToastOverlay.animatedX(panel, graphics.guiWidth()) : panel.x();
                var clip = fold == null ? null : fold.visible();
                boolean clipped = fold != null && !fold.expanded();
                if (clipped) graphics.enableScissor(clip.x(), clip.y(), clip.x() + clip.width(), clip.y() + clip.height());
                try {
                    graphics.blitSprite(RenderPipelines.GUI_TEXTURED, NOW_PLAYING_BACKGROUND_SPRITE, x, panel.y(), width, height);
                    if (inHud) {
                        if (clip == null) HudToastOverlay.drawn(x, panel.y(), width, height);
                        else HudToastOverlay.drawn(clip.x(), clip.y(), clip.width(), clip.height());
                    }
                    if (controls.showsTitle()) {
                        var header = controls.headerLayout();
                        int inset = controls.foldHeaderInset(), reserve = controls.foldTitleReserve();
                        int noteX = x + header.noteX() + inset, noteY = panel.y() + header.noteY();
                        if (!clipped || (noteX < clip.x() + clip.width() && noteX + 16 > clip.x()
                                && noteY < clip.y() + clip.height() && noteY + 16 > clip.y()))
                            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, MUSIC_NOTES_SPRITE,
                                    noteX, noteY, 16, 16, idle && interactive ? 0xFF909090 : musicNoteColor);
                        controls.drawTitle(graphics, font, title, x + header.titleX() + inset, panel.y() + header.titleY(),
                                header.titleWidth() - inset - reserve, TEXT_COLOR);
                    }
                } finally { if (clipped) graphics.disableScissor(); }
                drawn = true;
            }
        } finally {
            graphics.pose().popMatrix();
        }
        if (!inHud || HudToastOverlay.interactiveTitle()) {
            controls.finishToast(graphics, client, idle);
            controls.drawFoldArrow(graphics);
        }
        if (drawn || inHud || inInventory || idle || currentSong == null) ci.cancel();
    }

    @Unique
    private static Component musictoastenhanced$title(Minecraft client, String vanillaKey) {
        Component title = musictoastenhanced$resolvedTitle(client);
        if (title != null) return title;
        return vanillaKey == null ? Component.translatable("gui.musictoastenhanced.idle") : getNowPlayingString(vanillaKey);
    }

    @Unique
    private static Component musictoastenhanced$resolvedTitle(Minecraft client) {
        var instance = ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic();
        if (instance == null || instance.getSound() == null
                || instance.getSound() == SoundManager.EMPTY_SOUND
                || instance.getSound() == SoundManager.INTENTIONALLY_EMPTY_SOUND) {
            return null;
        }
        var local = io.github.pima95.musictoastenhanced.music.LocalPlayback.track(instance);
        if (local != null) return Component.literal(local.title());
        // Use the actually resolved resource ID, not the event or an assumed Minecraft namespace.
        var id = instance.getSound().getLocation();
        String key = id.toShortLanguageKey().replace('/', '.');
        String custom = TrackTitle.overrideKey(id.getNamespace(), id.getPath());
        Language language = Language.getInstance();
        if (language.has(custom)) return Component.translatable(custom);
        if (language.has(key)) return Component.translatable(key);
        return Component.literal(TrackTitle.readable(id.getNamespace(), id.getPath()));
    }
}
