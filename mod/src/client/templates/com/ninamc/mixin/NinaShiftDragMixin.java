package com.ninamc.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.BitSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.${containerClickType};
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
${mouseButtonEventImport}

@Mixin(AbstractContainerScreen.class)
abstract class NinaShiftDragMixin {
    @Unique private final BitSet ninaVisitedSlots = new BitSet();
    @Unique private Container ninaTransferSource;
    @Unique private boolean ninaShiftDragging;

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void ninaBeginShiftDrag(${containerPressParameters}, CallbackInfoReturnable<Boolean> cir) {
        if (${mouseButtonCode} != InputConstants.MOUSE_BUTTON_LEFT) {
            return;
        }
        ninaEndShiftDrag();
        var screen = (AbstractContainerScreen<?>) (Object) this;
        if (!(screen instanceof ContainerScreen || screen instanceof ShulkerBoxScreen)
                || !ninaShiftDown() || !screen.getMenu().getCarried().isEmpty()) {
            return;
        }
        ninaShiftDragging = true;
        var slot = ((NinaContainerScreenAccessor) screen).ninaFindSlot(${mousePosition});
        if (slot != null) {
            ninaTransferSource = slot.container;
            ninaVisitedSlots.set(slot.index);
        }
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void ninaTransferDraggedSlot(${containerDragParameters}, CallbackInfoReturnable<Boolean> cir) {
        if (!ninaShiftDragging || ${mouseButtonCode} != InputConstants.MOUSE_BUTTON_LEFT) {
            return;
        }
        var screen = (AbstractContainerScreen<?>) (Object) this;
        if (!ninaShiftDown() || !screen.getMenu().getCarried().isEmpty()) {
            ninaEndShiftDrag();
            return;
        }
        var access = (NinaContainerScreenAccessor) screen;
        var slot = access.ninaFindSlot(${mousePosition});
        if (slot != null && (ninaTransferSource == null || slot.container == ninaTransferSource)
                && !ninaVisitedSlots.get(slot.index)) {
            ninaTransferSource = slot.container;
            ninaVisitedSlots.set(slot.index);
            if (slot.hasItem()) {
                access.ninaClickSlot(slot, slot.index, InputConstants.MOUSE_BUTTON_LEFT, ${containerClickType}.QUICK_MOVE);
            }
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void ninaFinishShiftDrag(${containerReleaseParameters}, CallbackInfoReturnable<Boolean> cir) {
        if (${mouseButtonCode} == InputConstants.MOUSE_BUTTON_LEFT) {
            ninaEndShiftDrag();
        }
    }

    @Unique
    private void ninaEndShiftDrag() {
        ninaShiftDragging = false;
        ninaTransferSource = null;
        ninaVisitedSlots.clear();
    }

    @Unique
    private static boolean ninaShiftDown() {
        return ninaKeyDown(InputConstants.KEY_LSHIFT) || ninaKeyDown(InputConstants.KEY_RSHIFT);
    }

    @Unique
    private static boolean ninaKeyDown(int keyCode) {
        Minecraft client = Minecraft.getInstance();
        return InputConstants.isKeyDown(${keyDownArguments});
    }
}
