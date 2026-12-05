package com.ninamc;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

final class TreeCanopy {
    static final int BREAK_LIMIT = 512;
    private static final int SUPPORT_DISTANCE = 6;
    private static final int SEARCH_LIMIT = 8192;
    private static final Direction[] SIDES = Direction.values();

    private final Function<BlockPos, BlockState> state;
    private final Predicate<BlockState> isLog;

    TreeCanopy(Function<BlockPos, BlockState> state, Predicate<BlockState> isLog) {
        this.state = state;
        this.isLog = isLog;
    }

    List<BlockPos> exclusiveLeaves(Set<BlockPos> ownerLogs) {
        Set<BlockPos> canopy = walkLeaves(ownerLogs, SUPPORT_DISTANCE);
        if (canopy == null) {
            return List.of();
        }
        var naturalLeaves = canopy.stream().filter(pos -> TreeFelling.isNaturalLeaf(state.apply(pos))).toList();
        Set<BlockPos> otherLogs = supportingLogs(naturalLeaves);
        if (otherLogs == null) {
            return List.of();
        }
        otherLogs.removeAll(ownerLogs);
        Set<BlockPos> shared = walkLeaves(otherLogs, SUPPORT_DISTANCE);
        return shared == null ? List.of() : naturalLeaves.stream().filter(pos -> !shared.contains(pos)).toList();
    }

    Set<BlockPos> supportingLogs(Collection<BlockPos> leaves) {
        Set<BlockPos> canopy = walkLeaves(leaves, SUPPORT_DISTANCE - 1);
        if (canopy == null) {
            return null;
        }
        Set<BlockPos> logs = new LinkedHashSet<>();
        for (BlockPos leaf : canopy) {
            for (Direction side : SIDES) {
                BlockPos adjacent = leaf.relative(side);
                if (isLog.test(state.apply(adjacent))) {
                    logs.add(adjacent);
                }
            }
        }
        return logs;
    }

    // Walk through leaves that can pass support, including leaves placed by a player.
    // A search that exceeds its budget has an unknown boundary.
    private Set<BlockPos> walkLeaves(Collection<BlockPos> starts, int maxDistance) {
        Set<BlockPos> visited = new LinkedHashSet<>(starts);
        var pending = new ArrayDeque<>(starts);
        for (int distance = 0; distance < maxDistance && !pending.isEmpty(); distance++) {
            int count = pending.size();
            for (int index = 0; index < count; index++) {
                BlockPos current = pending.remove();
                for (Direction side : SIDES) {
                    BlockPos adjacent = current.relative(side);
                    if (state.apply(adjacent).getBlock() instanceof LeavesBlock && visited.add(adjacent)) {
                        if (visited.size() > SEARCH_LIMIT) {
                            return null;
                        }
                        pending.add(adjacent);
                    }
                }
            }
        }
        return visited;
    }
}
