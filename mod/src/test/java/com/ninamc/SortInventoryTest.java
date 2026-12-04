package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class SortInventoryTest {
    @BeforeAll
    static void initializeRegistries() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (Boolean.getBoolean("nina.externalItemComponents")) {
            var bindComponents = Holder.Reference.class.getMethod("bindComponents", DataComponentMap.class);
            var stackSizes = Map.of(Items.APPLE, 64, Items.COBBLESTONE, 64, Items.LEATHER_HELMET, 1, Items.SHIELD, 1);
            for (var entry : stackSizes.entrySet()) {
                var components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, entry.getValue()).build();
                bindComponents.invoke(entry.getKey().builtInRegistryHolder(), components);
            }
        }
    }

    @Test
    void distinguishesChestAndBackpackRequestsForTheSameOpenMenu() {
        var chest = new NinaMod.SortItemsPayload(17);
        var backpack = new NinaMod.SortItemsPayload(NinaMod.SortItemsPayload.backpackIn(17));

        assertEquals(17, chest.containerId());
        assertEquals(17, chest.request());
        assertEquals(17, backpack.containerId());
        assertTrue(backpack.sortsBackpack());
    }

    @Test
    void sortsAndMergesOnlyTheBackpackSlots() {
        var inventory = new SimpleContainer(41);
        var hotbar = new ItemStack(Items.APPLE, 7);
        var helmet = new ItemStack(Items.LEATHER_HELMET);
        var offhand = new ItemStack(Items.SHIELD);
        var namedApple = new ItemStack(Items.APPLE);
        namedApple.set(DataComponents.CUSTOM_NAME, Component.literal("Keep this apple separate"));
        inventory.setItem(8, hotbar);
        inventory.setItem(9, new ItemStack(Items.COBBLESTONE, 17));
        inventory.setItem(10, new ItemStack(Items.APPLE, 40));
        inventory.setItem(22, namedApple);
        inventory.setItem(35, new ItemStack(Items.APPLE, 30));
        inventory.setItem(36, helmet);
        inventory.setItem(40, offhand);

        SortInventory.sortBackpack(inventory);

        assertSame(hotbar, inventory.getItem(8));
        assertSame(helmet, inventory.getItem(36));
        assertSame(offhand, inventory.getItem(40));
        assertTrue(ItemStack.matches(new ItemStack(Items.APPLE, 64), inventory.getItem(9)));
        assertTrue(ItemStack.matches(new ItemStack(Items.APPLE, 6), inventory.getItem(10)));
        assertTrue(ItemStack.matches(namedApple, inventory.getItem(11)));
        assertTrue(ItemStack.matches(new ItemStack(Items.COBBLESTONE, 17), inventory.getItem(12)));
        for (int slot = 13; slot < 36; slot++) {
            assertTrue(inventory.getItem(slot).isEmpty(), "slot " + slot);
        }
        assertEquals(7, hotbar.getCount());
    }
}
