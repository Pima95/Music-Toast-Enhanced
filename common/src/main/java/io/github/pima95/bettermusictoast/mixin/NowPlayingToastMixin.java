// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.mixin;

import io.github.pima95.bettermusictoast.gui.MusicToastControls;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import io.github.pima95.bettermusictoast.gui.MusicToastHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Expand the static vanilla pause-menu rendering path, never the transient toast in gameplay. */
@Mixin(NowPlayingToast.class)
public abstract class NowPlayingToastMixin {
    @Shadow @Final private static ResourceLocation NOW_PLAYING_BACKGROUND_SPRITE;
    @Shadow private static String currentSong;
    @Unique private static MusicToastControls bettermusictoast$active;
    @Unique private static PauseScreen bettermusictoast$screen;

    @Inject(method = "renderToast", at = @At("HEAD"))
    private static void bettermusictoast$begin(GuiGraphics graphics, Font font, CallbackInfo ci) {
        bettermusictoast$active = null;
        bettermusictoast$screen = null;
        Minecraft client = Minecraft.getInstance();
        // The native pause-screen predicate already covers visibility and music volume.
        // A missing song means vanilla draws no background at all.
        if (currentSong != null && client.screen instanceof PauseScreen screen && screen.rendersNowPlayingToast()) {
            var controls = ((MusicToastHost) screen).bettermusictoast$controls();
            if (controls != null) {
                bettermusictoast$active = controls;
                bettermusictoast$screen = screen;
                controls.beginToast();
                graphics.pose().pushMatrix();
            }
        }
    }

    @Unique private static void bettermusictoast$expand(Args args, GuiGraphics graphics) {
        var controls = bettermusictoast$active;
        ResourceLocation sprite = args.get(1);
        if (controls == null || !NOW_PLAYING_BACKGROUND_SPRITE.equals(sprite)) return;
        int x = args.get(2), y = args.get(3), w = args.get(4), h = args.get(5);
        args.set(5, controls.expand(graphics, bettermusictoast$screen, x, y, w, h));
    }

    @ModifyArgs(method = "renderToast", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"), require = 0)
    private static void bettermusictoast$background(Args args, GuiGraphics graphics, Font font) {
        bettermusictoast$expand(args, graphics);
    }

    @ModifyArgs(method = "renderToast", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIIII)V"), require = 0)
    private static void bettermusictoast$backgroundTinted(Args args, GuiGraphics graphics, Font font) {
        bettermusictoast$expand(args, graphics);
    }

    @ModifyArgs(method = "renderToast", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIIIF)V"), require = 0)
    private static void bettermusictoast$backgroundAlpha(Args args, GuiGraphics graphics, Font font) {
        bettermusictoast$expand(args, graphics);
    }

    @Inject(method = "renderToast", at = @At("RETURN"))
    private static void bettermusictoast$finish(GuiGraphics graphics, Font font, CallbackInfo ci) {
        var controls = bettermusictoast$active;
        bettermusictoast$active = null;
        bettermusictoast$screen = null;
        if (controls == null) return;
        graphics.pose().popMatrix();
        controls.finishToast(graphics, Minecraft.getInstance());
    }
}
