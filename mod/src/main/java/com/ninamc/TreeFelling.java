package com.ninamc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class TreeFelling {
    private TreeFelling() {
    }

    static List<BlockPos> neighbors(BlockPos origin, Block log, Function<BlockPos, BlockState> getState) {
        List<BlockPos> logs = new ArrayList<>();
        List<BlockPos> leaves = new ArrayList<>();
        Set<BlockPos> checked = new HashSet<>();
        checked.add(origin);

        for (BlockPos position : around(origin)) {
            BlockPos candidate = position.immutable();
            if (checked.add(candidate)) {
                BlockState state = getState.apply(candidate);
                if (state.is(log)) {
                    logs.add(candidate);
                } else if (state.getBlock() instanceof LeavesBlock && !state.getValue(BlockStateProperties.PERSISTENT)) {
                    leaves.add(candidate);
                }
            }
        }

        // A leaf can link two logs. Leaves themselves never extend the search or get broken.
        for (BlockPos leaf : leaves) {
            for (BlockPos position : around(leaf)) {
                BlockPos candidate = position.immutable();
                if (checked.add(candidate) && getState.apply(candidate).is(log)) {
                    logs.add(candidate);
                }
            }
        }
        return logs;
    }

    private static Iterable<BlockPos> around(BlockPos center) {
        return BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1));
    }
}
