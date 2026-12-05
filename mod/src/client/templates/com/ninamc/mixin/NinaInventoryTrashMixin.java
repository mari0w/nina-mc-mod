package com.ninamc.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.InventoryTrash.DiscardStack;
import com.ninamc.InventoryTrashTarget;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
${mouseButtonEventImport}
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractRecipeBookScreen.class)
abstract class NinaInventoryTrashMixin implements InventoryTrashTarget {
    @Shadow @Final private RecipeBookComponent<?> recipeBookComponent;
    @Shadow private boolean widthTooNarrow;

    @Override
    public Area ninaTrashArea() {
        if (!((Object) this instanceof InventoryScreen inventory)
            || (widthTooNarrow && recipeBookComponent.isVisible())
            || !ClientPlayNetworking.canSend(DiscardStack.TYPE)) {
            return null;
        }

        var screen = (NinaContainerScreenAccessor) inventory;
        return new Area(screen.ninaLeftPos() + (screen.ninaImageWidth() - Area.WIDTH) / 2,
            screen.ninaTopPos() + screen.ninaImageHeight() - 1);
    }

    @Inject(method = "${containerRender}", at = @At("TAIL"))
    private void ninaDrawTrash(${hudGraphics} graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        var area = ninaTrashArea();
        if (area == null) {
            return;
        }

        int x = area.x();
        int y = area.y();
        int right = x + Area.WIDTH;
        int bottom = y + Area.HEIGHT;
        boolean hovered = area.contains(mouseX, mouseY);
        graphics.fill(x, y, right, bottom, 0xff151515);
        graphics.fill(x + 1, y, right - 1, bottom - 1, 0xffc6c6c6);
        graphics.fill(x + 3, y + 1, right - 3, bottom - 3, 0xff555555);
        int slot = hovered ? 0xffa47777 : 0xff8b8b8b;
        graphics.fill(x + 4, y + 2, right - 4, bottom - 4, slot);
        int icon = hovered ? 0xff502828 : 0xff494949;
        graphics.fill(x + 10, y + 4, x + 14, y + 6, icon);
        graphics.fill(x + 7, y + 6, x + 17, y + 8, icon);
        graphics.fill(x + 8, y + 9, x + 16, y + 15, icon);
        graphics.fill(x + 10, y + 10, x + 11, y + 14, slot);
        graphics.fill(x + 13, y + 10, x + 14, y + 14, slot);
        if (hovered) {
            graphics.setTooltipForNextFrame(Component.translatable("nina_mc_mod.inventory.trash"), mouseX, mouseY);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void ninaClickTrash(${containerPressParameters}, CallbackInfoReturnable<Boolean> cir) {
        var area = ninaTrashArea();
        if (area == null || !area.contains(${mousePosition})) {
            return;
        }

        var inventory = (InventoryScreen) (Object) this;
        ((NinaContainerScreenAccessor) inventory).ninaSkipNextRelease(true);
        var carried = inventory.getMenu().getCarried();
        if (${mouseButtonCode} == InputConstants.MOUSE_BUTTON_LEFT && !carried.isEmpty()) {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
                ClientPlayNetworking.send(new DiscardStack(HashedStack.create(carried, connection.decoratedHashOpsGenenerator())));
            }
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "hasClickedOutside", at = @At("HEAD"), cancellable = true)
    private void ninaKeepTrashInsideScreen(${outsideClickParameters}, CallbackInfoReturnable<Boolean> cir) {
        var area = ninaTrashArea();
        if (area != null && area.contains(x, y)) {
            cir.setReturnValue(false);
        }
    }
}
