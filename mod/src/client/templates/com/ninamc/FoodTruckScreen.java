package com.ninamc;

import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class FoodTruckScreen extends AbstractContainerScreen<FoodTruckMenu> {
    private static final int HEIGHT = 80;

    FoodTruckScreen(FoodTruckMenu menu, Inventory inventory, Component title) {
        ${trashCanScreenInit}
    }

    @Override
    protected void init() {
        super.init();
        addServing(FoodTruckMenu.BURGER_BUTTON, 24);
        addServing(FoodTruckMenu.ICE_CREAM_BUTTON, 49);
    }

    private void addServing(int choice, int y) {
        addRenderableWidget(Button.builder(FoodTruckMenu.serving(choice).getHoverName(),
            button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, choice))
            .bounds(leftPos + 34, topPos + y, imageWidth - 46, 20).build());
    }

    @Override
    ${storageBackgroundMethod}(${storageBackgroundArguments}) {
        ${storageSuperBackground}
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xff292929);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xffc6c6c6);
        graphics.fill(x + 1, y + 1, x + imageWidth - 2, y + 2, 0xfff7f7f7);
        graphics.fill(x + 1, y + 1, x + 2, y + imageHeight - 2, 0xfff7f7f7);
        graphics.${hudText}(font, title, x + 10, y + 9, 0xff404040, false);
        graphics.${storageItem}(FoodTruckMenu.serving(FoodTruckMenu.BURGER_BUTTON), x + 12, y + 26);
        graphics.${storageItem}(FoodTruckMenu.serving(FoodTruckMenu.ICE_CREAM_BUTTON), x + 12, y + 51);
    }

    @Override
    protected void ${storageLabels}(${hudGraphics} graphics, int mouseX, int mouseY) {
    }
}
