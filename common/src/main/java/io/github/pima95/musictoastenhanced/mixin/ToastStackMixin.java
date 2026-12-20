// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;
import io.github.pima95.musictoastenhanced.gui.HudToastOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")
public abstract class ToastStackMixin {
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/Toast;yPos(I)F"))
    private float musictoastenhanced$reserveMusicSlot(Toast toast, int slot) {
        float original = toast.yPos(slot);
        if (toast instanceof NowPlayingToast) return original;
        return HudToastOverlay.nativeToastY(Minecraft.getInstance(), original, toast.width(), Toast.SLOT_HEIGHT);
    }
}
