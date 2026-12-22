package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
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

final class WardrobeClothesTest {
    @BeforeAll
    static void initializeRegistries() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (Boolean.getBoolean("nina.externalItemComponents")) {
            var bindComponents = Holder.Reference.class.getMethod("bindComponents", DataComponentMap.class);
            var sizes = Map.of(Items.LEATHER_HELMET, 1, Items.LEATHER_CHESTPLATE, 1,
                Items.LEATHER_LEGGINGS, 1, Items.LEATHER_BOOTS, 1, Items.SHIELD, 1, Items.APPLE, 64);
            for (var entry : sizes.entrySet()) {
                var components = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, entry.getValue()).build();
                bindComponents.invoke(entry.getKey().builtInRegistryHolder(), components);
            }
        }
    }

    @Test
    void growingUpDropsOnlyTheFourEquippedStacksOnce() {
        var inventory = new SimpleContainer(41);
        var clothes = List.of(new ItemStack(Items.LEATHER_BOOTS), new ItemStack(Items.LEATHER_LEGGINGS),
            new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.LEATHER_HELMET));
        clothes.get(2).set(DataComponents.CUSTOM_NAME, Component.literal("Baby coat"));
        var held = new ItemStack(Items.APPLE, 2);
        var spare = new ItemStack(Items.LEATHER_HELMET);
        var shield = new ItemStack(Items.SHIELD);
        inventory.setItem(0, held);
        inventory.setItem(12, spare);
        inventory.setItem(40, shield);
        for (int i = 0; i < clothes.size(); i++) {
            inventory.setItem(36 + i, clothes.get(i));
        }
        var drops = new ArrayList<ItemStack>();

        WardrobeClothes.dropOnGrowth("baby_tufts", WardrobeLook.DEFAULT.id(), inventory, drops::add);
        assertEquals(4, drops.size());
        for (int i = 0; i < clothes.size(); i++) {
            assertTrue(inventory.getItem(36 + i).isEmpty());
            assertSame(clothes.get(i), drops.get(i));
        }
        assertSame(held, inventory.getItem(0));
        assertSame(spare, inventory.getItem(12));
        assertSame(shield, inventory.getItem(40));

        WardrobeClothes.dropOnGrowth("baby_tufts", WardrobeLook.DEFAULT.id(), inventory, drops::add);
        assertEquals(4, drops.size());
    }

    @Test
    void allBabyPresetsDropEquipmentWhenRestoringOriginalOrChoosingAnAdult() {
        for (var baby : WardrobeLook.Baby.ALL) {
            for (String adult : List.of(Wardrobe.ORIGINAL, WardrobeLook.DEFAULT.id(), "olive_female")) {
                var inventory = new SimpleContainer(41);
                var helmet = new ItemStack(Items.LEATHER_HELMET);
                inventory.setItem(39, helmet);
                var drops = new ArrayList<ItemStack>();

                WardrobeClothes.dropOnGrowth(baby.id(), adult, inventory, drops::add);
                assertTrue(inventory.getItem(39).isEmpty());
                assertEquals(1, drops.size());
                assertSame(helmet, drops.getFirst());
            }
        }
    }

    @Test
    void otherLookChangesDoNotDropEquipment() {
        var inventory = new SimpleContainer(41);
        var helmet = new ItemStack(Items.LEATHER_HELMET);
        inventory.setItem(39, helmet);
        var drops = new ArrayList<ItemStack>();
        WardrobeClothes.dropOnGrowth("baby", "baby_blond", inventory, drops::add);
        WardrobeClothes.dropOnGrowth("baby", "baby", inventory, drops::add);
        WardrobeClothes.dropOnGrowth(Wardrobe.ORIGINAL, "baby", inventory, drops::add);
        WardrobeClothes.dropOnGrowth("olive", WardrobeLook.DEFAULT.id(), inventory, drops::add);
        WardrobeClothes.dropOnGrowth("baby", "invalid", inventory, drops::add);
        assertTrue(drops.isEmpty());
        assertSame(helmet, inventory.getItem(39));
    }
}
