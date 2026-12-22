package com.ninamc;

import java.util.function.Consumer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class WardrobeClothes {
    private static final int FIRST_ARMOR_SLOT = Inventory.INVENTORY_SIZE;
    private static final int ARMOR_SLOT_COUNT = 4;

    private WardrobeClothes() {
    }

    static void dropOnGrowth(String current, String selected, Container inventory, Consumer<ItemStack> drop) {
        if (WardrobeLook.Baby.find(current) == null
            || !(Wardrobe.ORIGINAL.equals(selected) || WardrobeLook.decode(selected) != null)) {
            return;
        }
        // The four armor slots follow the backpack. Leave the offhand and backpack unchanged.
        for (int slot = FIRST_ARMOR_SLOT; slot < FIRST_ARMOR_SLOT + ARMOR_SLOT_COUNT; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                inventory.setItem(slot, ItemStack.EMPTY);
                drop.accept(stack);
            }
        }
    }
}
