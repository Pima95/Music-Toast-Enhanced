// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.neoforge.compat;

import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Work around the immutable filtered list in NeoForge 21.9.16-beta only. */
@Mixin(value = ModListScreen.class, remap = false)
public abstract class ModListScreenMixin {
    @Shadow private List<ModContainer> mods;

    @Inject(method = "reloadMods()V", at = @At("RETURN"))
    private void musictoastenhanced$mutableFilteredMods(CallbackInfo ci) {
        // The original method retains its filtering and search bookkeeping.
        // Copy only the screen's filtered list before the native sort.
        mods = new ArrayList<>(mods);
    }
}
