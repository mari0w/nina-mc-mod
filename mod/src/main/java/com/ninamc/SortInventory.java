package com.ninamc;

import com.ninamc.core.ChestSorting;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;

final class SortInventory {
    private SortInventory() {
    }

    static void run(ServerPlayer player, int containerId, boolean backpack) {
        var menu = player.containerMenu;
        if (player.isSpectator() || menu.containerId != containerId
            || !menu.getCarried().isEmpty() || !menu.stillValid(player)) {
            return;
        }

        if (menu == player.inventoryMenu
            || (backpack && (menu.getClass() == ChestMenu.class || menu.getClass() == CraftingMenu.class))) {
            sortBackpack(player.getInventory());
        } else if (menu instanceof ChestMenu chest && chest.getClass() == ChestMenu.class) {
            var container = chest.getContainer();
            sortSlots(container, 0, container.getContainerSize());
        } else {
            return;
        }
        menu.broadcastChanges();
    }

    static void sortBackpack(Container inventory) {
        if (sortSlots(inventory, Inventory.SELECTION_SIZE, Inventory.INVENTORY_SIZE)) {
            inventory.setChanged();
        }
    }

    private static boolean sortSlots(Container container, int start, int end) {
        List<ItemStack> before = IntStream.range(start, end).mapToObj(container::getItem).toList();
        List<ItemStack> after = ChestSorting.sort(before, new ItemStacks(container.getMaxStackSize()));
        boolean changed = false;
        for (int offset = 0; offset < after.size(); offset++) {
            ItemStack sorted = after.get(offset);
            if (!ItemStack.matches(before.get(offset), sorted)) {
                container.setItem(start + offset, sorted);
                changed = true;
            }
        }
        return changed;
    }

    private record ItemStacks(int inventoryMax) implements ChestSorting.Stacks<ItemStack> {
        @Override
        public boolean isEmpty(ItemStack stack) {
            return stack.isEmpty();
        }

        @Override
        public String itemId(ItemStack stack) {
            return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        }

        @Override
        public boolean sameKind(ItemStack first, ItemStack second) {
            return ItemStack.isSameItemSameComponents(first, second);
        }

        @Override
        public int amount(ItemStack stack) {
            return stack.getCount();
        }

        @Override
        public int maxAmount(ItemStack stack) {
            return Math.min(inventoryMax, stack.getMaxStackSize());
        }

        @Override
        public ItemStack withAmount(ItemStack stack, int amount) {
            return stack.copyWithCount(amount);
        }

        @Override
        public ItemStack empty() {
            return ItemStack.EMPTY;
        }
    }
}
