package com.ninamc;

import com.ninamc.mixin.NinaContainerLockAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;

final class StorageNetwork {
    static final int RADIUS = 20;

    private StorageNetwork() {
    }

    static List<Container> nearby(ServerLevel level, BlockPos origin, ServerPlayer player) {
        List<Chest> chests = new ArrayList<>();
        for (int z = section(origin.getZ() - RADIUS); z <= section(origin.getZ() + RADIUS); z++) {
            for (int x = section(origin.getX() - RADIUS); x <= section(origin.getX() + RADIUS); x++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof ChestBlockEntity chest && accessible(level, origin, player, chest)) {
                        var state = chest.getBlockState();
                        var pos = chest.getBlockPos();
                        var type = state.getValue(ChestBlock.TYPE);
                        if (type == ChestType.LEFT) {
                            continue;
                        }
                        if (type == ChestType.RIGHT && !paired(level, origin, player, chest)) {
                            continue;
                        }
                        var container = ChestBlock.getContainer((ChestBlock) state.getBlock(), state, level, pos, false);
                        int size = type == ChestType.SINGLE ? 27 : 54;
                        if (container != null && container.getContainerSize() == size) {
                            chests.add(new Chest(pos, container));
                        }
                    }
                }
            }
        }
        chests.sort(Comparator.comparingDouble((Chest chest) -> chest.pos().distSqr(origin))
            .thenComparingLong(chest -> chest.pos().asLong()));
        return chests.stream().map(Chest::container).toList();
    }

    private static int section(int block) {
        return SectionPos.blockToSectionCoord(block);
    }

    private static boolean accessible(ServerLevel level, BlockPos origin, ServerPlayer player, ChestBlockEntity chest) {
        var state = chest.getBlockState();
        var pos = chest.getBlockPos();
        return (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST))
            && pos.distSqr(origin) <= RADIUS * RADIUS && !chest.isRemoved() && level.mayInteract(player, pos)
            && chest.getLootTable() == null && LockCode.NO_LOCK.equals(((NinaContainerLockAccessor) chest).ninaLock());
    }

    private static boolean paired(ServerLevel level, BlockPos origin, ServerPlayer player, ChestBlockEntity right) {
        var state = right.getBlockState();
        var other = right.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
        var chunk = level.getChunkSource().getChunkNow(section(other.getX()), section(other.getZ()));
        return chunk != null && chunk.getBlockEntities().get(other) instanceof ChestBlockEntity left
            && accessible(level, origin, player, left)
            && left.getBlockState().is(state.getBlock()) && left.getBlockState().getValue(ChestBlock.TYPE) == ChestType.LEFT
            && left.getBlockState().getValue(ChestBlock.FACING) == state.getValue(ChestBlock.FACING);
    }

    static List<StoragePackets.Entry> catalogue(List<Container> chests) {
        var stacks = new LinkedHashMap<StackKey, Group>();
        for (var chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                var stack = chest.getItem(slot);
                if (!stack.isEmpty()) {
                    stacks.computeIfAbsent(new StackKey(stack), key -> new Group(key.stack().copyWithCount(1)))
                        .count += stack.getCount();
                }
            }
        }
        return stacks.values().stream()
            .sorted(Comparator.comparingInt(group -> BuiltInRegistries.ITEM.getId(group.item.getItem())))
            .map(group -> new StoragePackets.Entry(group.item, group.count)).toList();
    }

    static int deposit(List<Container> chests, ItemStack stack) {
        int remaining = stack.getCount();
        for (var chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize() && remaining > 0; slot++) {
                var existing = chest.getItem(slot);
                if (matches(existing, stack) && chest.canPlaceItem(slot, stack)) {
                    int moved = Math.min(remaining, chest.getMaxStackSize(stack) - existing.getCount());
                    if (moved > 0) {
                        chest.setItem(slot, existing.copyWithCount(existing.getCount() + moved));
                        remaining -= moved;
                    }
                }
            }
            if (remaining == 0) {
                return stack.getCount();
            }
        }

        var category = StorageCategory.of(stack);
        var ordered = new ArrayList<Placement>();
        for (var chest : chests) {
            int matching = 0;
            int other = 0;
            boolean hasSameStack = false;
            boolean hasSpace = false;
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                var existing = chest.getItem(slot);
                if (existing.isEmpty()) {
                    hasSpace |= chest.canPlaceItem(slot, stack);
                } else {
                    hasSameStack |= matches(existing, stack);
                    if (StorageCategory.of(existing) == category) {
                        matching++;
                    } else {
                        other++;
                    }
                }
            }
            if (hasSpace) {
                int priority = hasSameStack ? 0 : other == 0 ? (matching > 0 ? 1 : 2) : 3;
                ordered.add(new Placement(chest, priority, matching));
            }
        }
        ordered.sort(Comparator.comparingInt(Placement::priority)
            .thenComparing(Comparator.comparingInt(Placement::matching).reversed()));
        for (var placement : ordered) {
            var chest = placement.container();
            for (int slot = 0; slot < chest.getContainerSize() && remaining > 0; slot++) {
                if (chest.getItem(slot).isEmpty() && chest.canPlaceItem(slot, stack)) {
                    int moved = Math.min(remaining, chest.getMaxStackSize(stack));
                    chest.setItem(slot, stack.copyWithCount(moved));
                    remaining -= moved;
                }
            }
            if (remaining == 0) {
                break;
            }
        }
        return stack.getCount() - remaining;
    }

    static int available(List<Container> chests, ItemStack item, int limit) {
        int total = 0;
        for (var chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                var stack = chest.getItem(slot);
                if (matches(stack, item)) {
                    total += stack.getCount();
                    if (total >= limit) {
                        return limit;
                    }
                }
            }
        }
        return total;
    }

    static void take(List<Container> chests, ItemStack item, int remaining) {
        for (var chest : chests) {
            for (int slot = 0; slot < chest.getContainerSize() && remaining > 0; slot++) {
                var stack = chest.getItem(slot);
                if (matches(stack, item)) {
                    int removed = Math.min(stack.getCount(), remaining);
                    chest.setItem(slot, stack.copyWithCount(stack.getCount() - removed));
                    remaining -= removed;
                }
            }
            if (remaining == 0) {
                return;
            }
        }
    }

    private static boolean matches(ItemStack first, ItemStack second) {
        return !first.isEmpty() && ItemStack.isSameItemSameComponents(first, second);
    }

    private record Chest(BlockPos pos, Container container) {
    }

    private record Placement(Container container, int priority, int matching) {
    }

    private record StackKey(ItemStack stack) {
        @Override
        public boolean equals(Object object) {
            return object instanceof StackKey other && matches(stack, other.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }
    }

    private static final class Group {
        final ItemStack item;
        int count;

        Group(ItemStack item) {
            this.item = item;
        }
    }
}
