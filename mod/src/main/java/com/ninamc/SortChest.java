package com.ninamc;

import com.ninamc.core.ChestSorting;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

final class SortChest {
    private SortChest() {
    }

    static void run(ServerPlayer player, int containerId) {
        if (player.isSpectator() || !(player.containerMenu instanceof ChestMenu chest)
            || chest.getClass() != ChestMenu.class || chest.containerId != containerId
            || !chest.getCarried().isEmpty() || !chest.stillValid(player)) {
            return;
        }

        var inventory = chest.getContainer();
        List<ItemStack> before = IntStream.range(0, inventory.getContainerSize())
            .mapToObj(inventory::getItem).toList();
        List<ItemStack> after = ChestSorting.sort(before, new ChestStacks(inventory.getMaxStackSize()));
        for (int slot = 0; slot < after.size(); slot++) {
            ItemStack sorted = after.get(slot);
            if (!ItemStack.matches(before.get(slot), sorted)) {
                inventory.setItem(slot, sorted);
            }
        }
        chest.broadcastChanges();
    }

    private record ChestStacks(int inventoryMax) implements ChestSorting.Stacks<ItemStack> {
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
