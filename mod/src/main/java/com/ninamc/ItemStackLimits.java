package com.ninamc;

import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;

public final class ItemStackLimits {
    private static final Set<Item> INCREASED_LIMITS = new HashSet<>();

    private ItemStackLimits() {
    }

    static void register() {
        DefaultItemComponentEvents.MODIFY.register(context -> context.modify(
            ItemStackLimits::canIncreaseLimit, (components, item) -> {
                components.set(DataComponents.MAX_STACK_SIZE, 64);
                INCREASED_LIMITS.add(item);
            }));
    }

    public static void preserveDurableItemLimit(ItemStack stack, DataComponentPatch patch) {
        // An existing stack can add durability while inheriting its original limit of one.
        if (stack.has(DataComponents.MAX_DAMAGE)
            && stack.getMaxStackSize() > 1
            && INCREASED_LIMITS.contains(stack.getItem())
            && !patch.split().added().has(DataComponents.MAX_STACK_SIZE)) {
            stack.set(DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    private static boolean canIncreaseLimit(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        if (!id.getNamespace().equals("minecraft") || item.components().has(DataComponents.MAX_DAMAGE)
            || item.components().getOrDefault(DataComponents.MAX_STACK_SIZE, 64) != 1) {
            return false;
        }
        if (item == Items.MINECART || item == Items.BAMBOO_RAFT) {
            return true;
        }
        if (item instanceof BlockItem blockItem && blockItem.getBlock() instanceof BedBlock) {
            return true;
        }
        String path = id.getPath();
        return item instanceof BoatItem && path.endsWith("_boat") && !path.endsWith("_chest_boat");
    }
}
