// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface ContainerBoundsAccessor {
    @Accessor("leftPos") int musictoastenhanced$left();
    @Accessor("topPos") int musictoastenhanced$top();
    @Accessor("imageWidth") int musictoastenhanced$width();
    @Accessor("imageHeight") int musictoastenhanced$height();
    @Accessor("draggingItem") ItemStack musictoastenhanced$draggingItem();
    @Accessor("clickedSlot") Slot musictoastenhanced$clickedSlot();
    @Accessor("isQuickCrafting") boolean musictoastenhanced$quickCrafting();
}
