package com.ninamc;

import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class TrashCanScreen extends AbstractContainerScreen<TrashCanMenu> {
    private static final int HEIGHT = 154;
    private static final Component DISCARD = Component.translatable("nina_mc_mod.trash_can.discard");

    TrashCanScreen(TrashCanMenu menu, Inventory inventory, Component title) {
        ${trashCanScreenInit}
        inventoryLabelY = 60;
    }

    @Override
    ${storageBackgroundMethod}(${storageBackgroundArguments}) {
        ${storageSuperBackground}
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xff202020);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xff575757);
        graphics.fill(x + 2, y + 2, x + imageWidth - 3, y + imageHeight - 3, 0xffc6c6c6);
        graphics.fill(x + 2, y + 2, x + imageWidth - 3, y + 3, 0xfff7f7f7);
        graphics.fill(x + 2, y + 3, x + 3, y + imageHeight - 3, 0xfff7f7f7);

        for (var slot : menu.slots) {
            int sx = x + slot.x;
            int sy = y + slot.y;
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xfff7f7f7);
            graphics.fill(sx - 1, sy - 1, sx + 16, sy + 16, 0xff373737);
            graphics.fill(sx, sy, sx + 16, sy + 16, slot.index == TrashCanMenu.DISPOSAL_SLOT ? 0xff80514b : 0xff8b8b8b);
        }

        int textX = x + (imageWidth - font.width(DISCARD)) / 2;
        graphics.${hudText}(font, DISCARD, textX, y + 47, 0xff732c24, false);
    }
}
