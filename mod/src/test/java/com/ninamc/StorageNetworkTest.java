package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class StorageNetworkTest {
    @BeforeAll
    static void initializeRegistries() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (Boolean.getBoolean("nina.externalItemComponents")) {
            var bind = Holder.Reference.class.getMethod("bindComponents", DataComponentMap.class);
            var maxStackSize = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
            for (var item : List.of(Items.APPLE, Items.COBBLESTONE, Items.OAK_PLANKS)) {
                bind.invoke(item.builtInRegistryHolder(), maxStackSize);
            }
        }
    }

    @Test
    void topsOffMatchingStacksThenUsesTheSameCategoryBeforeEmptyStorage() {
        var mixed = new SimpleContainer(stack(Items.COBBLESTONE, 62), stack(Items.APPLE, 8));
        var empty = new SimpleContainer(2);
        var building = new SimpleContainer(stack(Items.OAK_PLANKS, 7), ItemStack.EMPTY);
        var carried = stack(Items.COBBLESTONE, 32);

        assertEquals(32, StorageNetwork.deposit(List.of(mixed, empty, building), carried));

        assertEquals(64, mixed.getItem(0).getCount());
        assertEquals(30, building.getItem(1).getCount());
        assertTrue(building.getItem(1).is(Items.COBBLESTONE));
        assertTrue(empty.isEmpty());
        assertEquals(32, carried.getCount());
    }

    @Test
    void reportsTheAmountThatFitsWhenTheNetworkIsAlmostFull() {
        List<Container> chests = List.of(new SimpleContainer(stack(Items.COBBLESTONE, 63), stack(Items.APPLE, 64)));
        var incoming = stack(Items.COBBLESTONE, 17);

        assertEquals(1, StorageNetwork.deposit(chests, incoming));

        assertEquals(64, chests.getFirst().getItem(0).getCount());
        assertEquals(64, chests.getFirst().getItem(1).getCount());
        assertEquals(17, incoming.getCount());
    }

    @Test
    void usesAnEmptySlotBesideAnExistingFullStackBeforeAnotherChest() {
        var planks = new SimpleContainer(stack(Items.OAK_PLANKS, 32), stack(Items.OAK_PLANKS, 14), ItemStack.EMPTY);
        var stone = new SimpleContainer(stack(Items.COBBLESTONE, 64), ItemStack.EMPTY);

        assertEquals(11, StorageNetwork.deposit(List.of(planks, stone), stack(Items.COBBLESTONE, 11)));

        assertTrue(planks.getItem(2).isEmpty());
        assertEquals(11, stone.getItem(1).getCount());
    }

    @Test
    void aggregatesAcrossChestsWithoutMixingDifferentComponents() {
        var named = stack(Items.COBBLESTONE, 13);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Family supplies"));
        var near = new SimpleContainer(stack(Items.COBBLESTONE, 34), named);
        var far = new SimpleContainer(stack(Items.COBBLESTONE, 52));
        List<Container> chests = List.of(near, far);

        var catalogue = StorageNetwork.catalogue(chests);

        assertEquals(2, catalogue.size());
        assertEquals(86, catalogue.get(0).count());
        assertEquals(13, catalogue.get(1).count());
        assertEquals(64, StorageNetwork.available(chests, catalogue.get(0).item(), 64));
        StorageNetwork.take(chests, catalogue.get(0).item(), 64);
        assertTrue(near.getItem(0).isEmpty());
        assertEquals(13, near.getItem(1).getCount());
        assertEquals(22, far.getItem(0).getCount());
    }

    private static ItemStack stack(Item item, int count) {
        var stack = new ItemStack(item, count);
        stack.set(DataComponents.MAX_STACK_SIZE, 64);
        return stack;
    }
}
