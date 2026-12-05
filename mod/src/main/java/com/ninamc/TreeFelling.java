package com.ninamc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class TreeFelling {
    private static final int MAX_LOG_SEARCH = 1024;

    private TreeFelling() {
    }

    static Tree findTree(BlockPos origin, Block log, Function<BlockPos, BlockState> getState,
                         Predicate<BlockPos> solidSupport) {
        Map<BlockPos, List<BlockPos>> connected = new LinkedHashMap<>();
        var pending = new ArrayDeque<BlockPos>();
        var visited = new HashSet<BlockPos>();
        pending.add(origin);
        visited.add(origin);
        while (!pending.isEmpty()) {
            BlockPos position = pending.remove();
            List<BlockPos> neighbors = neighbors(position, log, getState);
            connected.put(position, neighbors);
            for (BlockPos neighbor : neighbors) {
                if (visited.add(neighbor)) {
                    if (visited.size() > MAX_LOG_SEARCH) {
                        return Tree.single(origin);
                    }
                    pending.add(neighbor);
                }
            }
        }

        Map<BlockPos, List<BlockPos>> columns = new LinkedHashMap<>();
        for (BlockPos position : connected.keySet()) {
            if (!connected.containsKey(position.below()) && solidSupport.test(position.below())) {
                List<BlockPos> column = new ArrayList<>();
                for (BlockPos logPos = position; connected.containsKey(logPos); logPos = logPos.above()) {
                    column.add(logPos);
                }
                columns.put(position, column);
            }
        }
        int minimumSquareHeight = minimumSquareHeight(log);
        List<Set<BlockPos>> trunks = minimumSquareHeight > 0
            ? groupThickTrunks(columns, minimumSquareHeight) : columns.values().stream().map(Set::copyOf).toList();
        if (trunks.size() <= 1) {
            return new Tree(connected);
        }

        Map<BlockPos, Integer> fromOrigin = distances(connected, Set.of(origin));
        int nearest = Integer.MAX_VALUE;
        Set<BlockPos> owner = Set.of();
        for (Set<BlockPos> trunk : trunks) {
            int distance = trunk.stream().mapToInt(fromOrigin::get).min().orElseThrow();
            if (distance == nearest) {
                owner = Set.of();
            } else if (distance < nearest) {
                nearest = distance;
                owner = trunk;
            }
        }
        if (owner.isEmpty()) {
            return Tree.single(origin);
        }

        Set<BlockPos> otherLogs = new HashSet<>();
        for (Set<BlockPos> trunk : trunks) {
            if (trunk != owner) {
                otherLogs.addAll(trunk);
            }
        }
        var ownerDistance = distances(connected, owner);
        var otherDistance = distances(connected, otherLogs);
        connected.keySet().removeIf(pos -> ownerDistance.get(pos) >= otherDistance.get(pos));
        connected.replaceAll((pos, neighbors) -> neighbors.stream().filter(connected::containsKey).toList());
        connected.keySet().retainAll(distances(connected, Set.of(origin)).keySet());
        return new Tree(connected);
    }

    private static int minimumSquareHeight(Block log) {
        // Vanilla mega spruce and jungle trunks keep four columns up to one block below the top.
        if (log == Blocks.SPRUCE_LOG) {
            return 12;
        }
        if (log == Blocks.JUNGLE_LOG) {
            return 9;
        }
        // Dark and pale oak can bend above the first three levels.
        return log == Blocks.DARK_OAK_LOG || log == Blocks.PALE_OAK_LOG ? 3 : 0;
    }

    private static List<Set<BlockPos>> groupThickTrunks(Map<BlockPos, List<BlockPos>> columns, int minimumSquareHeight) {
        Map<BlockPos, List<BlockPos>> squares = new HashMap<>();
        var memberships = new HashMap<BlockPos, Integer>();
        for (BlockPos base : columns.keySet()) {
            var square = List.of(base, base.east(), base.south(), base.east().south());
            if (square.stream().allMatch(pos -> columns.getOrDefault(pos, List.of()).size() >= minimumSquareHeight)) {
                squares.put(base, square);
                square.forEach(pos -> memberships.merge(pos, 1, Integer::sum));
            }
        }

        List<Set<BlockPos>> trunks = new ArrayList<>();
        var grouped = new HashSet<BlockPos>();
        for (List<BlockPos> square : squares.values()) {
            if (square.stream().allMatch(pos -> memberships.get(pos) == 1)) {
                var trunk = new HashSet<BlockPos>();
                square.forEach(pos -> trunk.addAll(columns.get(pos)));
                trunks.add(trunk);
                grouped.addAll(square);
            }
        }
        columns.forEach((base, column) -> {
            if (!grouped.contains(base)) {
                trunks.add(Set.copyOf(column));
            }
        });
        return trunks;
    }

    private static Map<BlockPos, Integer> distances(Map<BlockPos, List<BlockPos>> graph, Set<BlockPos> starts) {
        var pending = new ArrayDeque<>(starts);
        var distances = new HashMap<BlockPos, Integer>();
        starts.forEach(pos -> distances.put(pos, 0));
        while (!pending.isEmpty()) {
            BlockPos position = pending.remove();
            int distance = distances.get(position) + 1;
            for (BlockPos neighbor : graph.get(position)) {
                if (distances.putIfAbsent(neighbor, distance) == null) {
                    pending.add(neighbor);
                }
            }
        }
        return distances;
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
                } else if (isNaturalLeaf(state)) {
                    leaves.add(candidate);
                }
            }
        }

        // Cross one leaf to reach a branch whose logs do not touch the trunk.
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

    static boolean isNaturalLeaf(BlockState state) {
        return state.getBlock() instanceof LeavesBlock && !state.getValue(BlockStateProperties.PERSISTENT);
    }

    private static Iterable<BlockPos> around(BlockPos center) {
        return BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1));
    }

    record Tree(Map<BlockPos, List<BlockPos>> graph) {
        static Tree single(BlockPos origin) {
            return new Tree(Map.of(origin, List.of()));
        }

        Set<BlockPos> logs() {
            return graph.keySet();
        }

        List<BlockPos> neighbors(BlockPos pos) {
            return graph.get(pos);
        }
    }
}
