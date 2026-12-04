package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.ninamc.core.ChainBreaking;
import com.ninamc.core.Settings;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class TreeFellingTest {
    private final Map<BlockPos, BlockState> blocks = new HashMap<>();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void findsDiagonalBranchesAndLogsOneLeafBeyondTheTrunk() {
        logAt(1, 1, 1);
        BlockPos leaf = new BlockPos(-1, 1, 0);
        blocks.put(leaf, leaves(false));
        logAt(-2, 2, 0);
        logAt(-3, 2, 0);

        assertEquals(4, fell(Settings.MAX_TREE_LIMIT));
        assertEquals(Map.of(leaf, leaves(false)), blocks);
    }

    @Test
    void leavesOtherLogTypesAndOnlyCrossesOneNaturalLeaf() {
        blocks.put(new BlockPos(-1, 0, 0), leaves(false));
        blocks.put(new BlockPos(-2, 0, 0), leaves(false));
        logAt(-3, 0, 0);
        blocks.put(new BlockPos(0, 1, 0), leaves(true));
        logAt(0, 2, 0);
        logAt(0, 0, 2);
        blocks.put(new BlockPos(1, 0, 0), leaves(false));
        blocks.put(new BlockPos(2, 0, 0), Blocks.SPRUCE_LOG.defaultBlockState());
        var before = Map.copyOf(blocks);

        assertEquals(1, fell(Settings.MAX_TREE_LIMIT));
        assertEquals(before, blocks);
    }

    @Test
    void fellsAllLogsOfALargeTreeAtTheDefaultLimit() {
        for (int y = 0; y < 26; y++) {
            logAt(0, y, 0);
            logAt(0, y, 1);
            logAt(1, y, 0);
            logAt(1, y, 1);
        }
        BlockPos leaf = new BlockPos(2, 26, 1);
        blocks.put(leaf, leaves(false));
        logAt(3, 26, 1);
        blocks.remove(BlockPos.ZERO);

        assertEquals(105, fell(Settings.from(Settings.defaults()).treeLimit()));
        assertEquals(Map.of(leaf, leaves(false)), blocks);
    }

    @Test
    void countsTheFirstLogAgainstTheTreeLimit() {
        logAt(0, 1, 0);
        logAt(0, 2, 0);

        assertEquals(2, fell(2));
        assertFalse(blocks.containsKey(new BlockPos(0, 1, 0)));
        assertEquals(Map.of(new BlockPos(0, 2, 0), Blocks.OAK_LOG.defaultBlockState()), blocks);
    }

    private int fell(int limit) {
        return ChainBreaking.breakConnected(BlockPos.ZERO, limit,
            pos -> TreeFelling.neighbors(pos, Blocks.OAK_LOG, this::stateAt),
            () -> true, pos -> stateAt(pos).is(Blocks.OAK_LOG) && blocks.remove(pos) != null);
    }

    private BlockState stateAt(BlockPos pos) {
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }

    private void logAt(int x, int y, int z) {
        blocks.put(new BlockPos(x, y, z), Blocks.OAK_LOG.defaultBlockState());
    }

    private static BlockState leaves(boolean playerPlaced) {
        return Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, playerPlaced);
    }
}
