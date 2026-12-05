package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ninamc.core.ChainBreaking;
import com.ninamc.core.Settings;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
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

    @Test
    void keepsTheOtherTrunkAndSharedLeavesWhenTwoTreesAreConnected() {
        for (int y = 0; y < 5; y++) {
            logAt(0, y, 0);
            logAt(4, y, 0);
        }
        blocks.put(new BlockPos(0, -1, 0), Blocks.DIRT.defaultBlockState());
        blocks.put(new BlockPos(4, -1, 0), Blocks.DIRT.defaultBlockState());
        logAt(1, 4, 0);
        logAt(3, 4, 0);
        BlockPos shared = new BlockPos(2, 4, 0);
        BlockPos own = new BlockPos(-1, 4, 0);
        BlockPos placed = new BlockPos(-2, 4, 0);
        blocks.put(shared, leaves(false));
        blocks.put(own, leaves(false));
        blocks.put(placed, leaves(true));

        var tree = findTree(BlockPos.ZERO);
        assertEquals(6, tree.logs().size());
        assertTrue(tree.logs().contains(new BlockPos(1, 4, 0)));
        assertFalse(tree.logs().contains(new BlockPos(3, 4, 0)));
        var canopy = new TreeCanopy(this::stateAt, state -> state.is(Blocks.OAK_LOG));
        assertEquals(Set.of(new BlockPos(1, 4, 0), new BlockPos(3, 4, 0)), canopy.supportingLogs(Set.of(shared)));
        assertEquals(Set.of(own), Set.copyOf(canopy.exclusiveLeaves(tree.logs())));
    }

    @Test
    void keepsAllFourColumnsOfAThickTrunkAndLeavesTheAdjacentTrunk() {
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 2; z++) {
                rootedColumn(x, z, Blocks.SPRUCE_LOG, 12);
            }
        }
        rootedColumn(2, 0, Blocks.SPRUCE_LOG, 6);

        var tree = TreeFelling.findTree(BlockPos.ZERO, Blocks.SPRUCE_LOG, this::stateAt,
            pos -> stateAt(pos).is(Blocks.DIRT));
        assertEquals(48, tree.logs().size());
        assertTrue(tree.logs().contains(new BlockPos(1, 11, 1)));
        assertFalse(tree.logs().contains(new BlockPos(2, 5, 0)));
    }

    @Test
    void fourOrdinaryOaksNextToEachOtherAreStillSeparateTrees() {
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 2; z++) {
                rootedColumn(x, z, Blocks.OAK_LOG, 6);
            }
        }

        var tree = findTree(BlockPos.ZERO);
        assertEquals(6, tree.logs().size());
        assertTrue(tree.logs().contains(new BlockPos(0, 5, 0)));
        assertFalse(tree.logs().contains(new BlockPos(1, 5, 1)));
    }

    @Test
    void fourShortSprucesDoNotFormOneThickTrunk() {
        for (int x = 0; x < 2; x++) {
            for (int z = 0; z < 2; z++) {
                rootedColumn(x, z, Blocks.SPRUCE_LOG, 6);
            }
        }

        var tree = TreeFelling.findTree(BlockPos.ZERO, Blocks.SPRUCE_LOG, this::stateAt,
            pos -> stateAt(pos).is(Blocks.DIRT));
        assertEquals(6, tree.logs().size());
        assertTrue(tree.logs().contains(new BlockPos(0, 5, 0)));
    }

    @Test
    void keepsALeafSupportedByThePartOfATreeThatIsStillStanding() {
        logAt(0, 0, 0);
        logAt(2, 0, 0);
        BlockPos shared = new BlockPos(1, 0, 0);
        BlockPos own = new BlockPos(-1, 0, 0);
        blocks.put(shared, leaves(false));
        blocks.put(own, leaves(false));

        var canopy = new TreeCanopy(this::stateAt, state -> state.is(Blocks.OAK_LOG));
        assertEquals(Set.of(own), Set.copyOf(canopy.exclusiveLeaves(Set.of(BlockPos.ZERO))));
    }

    private TreeFelling.Tree findTree(BlockPos origin) {
        return TreeFelling.findTree(origin, Blocks.OAK_LOG, this::stateAt, pos -> stateAt(pos).is(Blocks.DIRT));
    }

    private void rootedColumn(int x, int z, Block log, int height) {
        blocks.put(new BlockPos(x, -1, z), Blocks.DIRT.defaultBlockState());
        for (int y = 0; y < height; y++) {
            blocks.put(new BlockPos(x, y, z), log.defaultBlockState());
        }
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
