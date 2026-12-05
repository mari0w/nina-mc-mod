package com.ninamc.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.${containerClickType};
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface NinaContainerScreenAccessor {
    @Accessor("hoveredSlot")
    Slot ninaHoveredSlot();

    @Accessor("leftPos")
    int ninaLeftPos();

    @Accessor("topPos")
    int ninaTopPos();

    @Accessor("imageWidth")
    int ninaImageWidth();

    @Accessor("imageHeight")
    int ninaImageHeight();

    @Accessor("skipNextRelease")
    void ninaSkipNextRelease(boolean skip);

    @Invoker("getHoveredSlot")
    Slot ninaFindSlot(double x, double y);

    @Invoker("slotClicked")
    void ninaClickSlot(Slot slot, int slotIndex, int button, ${containerClickType} type);
}
