// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RecipeBookComponent.class)
public interface RecipeBookBoundsAccessor {
    @Invoker("getXOrigin") int musictoastenhanced$x();
    @Invoker("getYOrigin") int musictoastenhanced$y();
}
