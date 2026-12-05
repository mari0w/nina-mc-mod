package com.ninamc;

import com.ninamc.core.ChainBreaking;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class ChainMining {
    private static final TagKey<Block> ORES =
        TagKey.create(Registries.BLOCK, Platform.id("chain_ores"));
    private static final Direction[] SIDES = Direction.values();
    private final Set<UUID> held = new HashSet<>();
    private final Set<ServerPlayer> chaining = new HashSet<>();
    private final Map<ServerPlayer, PendingBreak> starting = new HashMap<>();
    private final Queue<PendingBreak> pending = new ArrayDeque<>();

    void updateHeld(ServerPlayer player, boolean pressed) {
        if (pressed) {
            held.add(player.getUUID());
        } else {
            held.remove(player.getUUID());
        }
    }

    void disconnect(ServerPlayer player) {
        held.remove(player.getUUID());
        starting.remove(player);
        pending.removeIf(request -> request.player() == player);
    }

    boolean beforeBreak(Level world, Player breaker, BlockPos origin, BlockState state, BlockEntity blockEntity) {
        if (!(world instanceof ServerLevel level) || !(breaker instanceof ServerPlayer player)
            || chaining.contains(player)) {
            return true;
        }
        starting.remove(player);
        ItemStack tool = player.getMainHandItem();
        if (canChain(player, state, blockEntity, tool)) {
            starting.put(player, new PendingBreak(player, level, origin.immutable(), state, tool,
                tool.isEmpty(), player.getInventory().getSelectedSlot()));
        }
        return true;
    }

    void afterBreak(Level world, Player breaker, BlockPos origin, BlockState root, BlockEntity blockEntity) {
        if (!(breaker instanceof ServerPlayer player) || chaining.contains(player)) {
            return;
        }
        PendingBreak request = starting.remove(player);
        if (request != null && request.level() == world && request.origin().equals(origin)) {
            pending.add(request);
        }
    }

    void cancelBreak(Level world, Player breaker, BlockPos origin, BlockState state, BlockEntity blockEntity) {
        if (breaker instanceof ServerPlayer player) {
            starting.remove(player);
        }
    }

    boolean collectsDrops(ServerPlayer player, ServerLevel level, BlockState state, BlockEntity blockEntity,
                          ItemStack tool) {
        return player.level() == level && player.isAlive() && canChain(player, state, blockEntity, tool)
            && Platform.blockDropsEnabled(level);
    }

    private boolean canChain(ServerPlayer player, BlockState state, BlockEntity blockEntity, ItemStack tool) {
        return blockEntity == null && held.contains(player.getUUID())
            && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
            && !state.is(Blocks.GRASS_BLOCK)
            && (state.is(BlockTags.LOGS) || state.is(ORES) || TreeFelling.isNaturalLeaf(state))
            && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state));
    }

    void breakPending() {
        int requests = pending.size();
        for (int index = 0; index < requests; index++) {
            PendingBreak request = pending.remove();
            ServerPlayer player = request.player();
            ServerLevel level = request.level();
            if (!held.contains(player.getUUID()) || player.level() != level || !player.isAlive()
                || player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL || !request.canContinue()) {
                continue;
            }
            chaining.add(player);
            try {
                if (request.state().is(BlockTags.LOGS) || TreeFelling.isNaturalLeaf(request.state())) {
                    breakTree(request);
                } else {
                    ChainBreaking.breakConnected(request.origin(), NinaMod.settings().chainLimit(),
                        pos -> Arrays.stream(SIDES).map(pos::relative).toList(), request::canContinue,
                        pos -> tryBreak(request, pos, state -> state.is(request.state().getBlock())));
                }
            } finally {
                chaining.remove(player);
            }
        }
    }

    private void breakTree(PendingBreak request) {
        ServerLevel level = request.level();
        var snapshot = new HashMap<BlockPos, BlockState>();
        snapshot.put(request.origin(), request.state());
        Function<BlockPos, BlockState> state = pos -> snapshot.computeIfAbsent(pos,
            p -> level.hasChunkAt(p) && level.getWorldBorder().isWithinBounds(p)
                ? level.getBlockState(p) : Blocks.AIR.defaultBlockState());
        Predicate<BlockPos> support = pos -> state.apply(pos).isFaceSturdy(level, pos, Direction.UP);
        var canopy = new TreeCanopy(state, block -> block.is(BlockTags.LOGS));

        if (TreeFelling.isNaturalLeaf(request.state())) {
            Set<BlockPos> supporting = canopy.supportingLogs(List.of(request.origin()));
            if (supporting == null || supporting.isEmpty()) {
                return;
            }
            BlockPos log = supporting.iterator().next();
            var tree = TreeFelling.findTree(log, state.apply(log).getBlock(), state, support);
            if (tree.logs().containsAll(supporting)) {
                breakLeaves(request, canopy.exclusiveLeaves(tree.logs()), 1);
            }
            return;
        }

        int limit = NinaMod.settings().treeLimit();
        if (limit <= 1) {
            return;
        }
        var tree = TreeFelling.findTree(request.origin(), request.state().getBlock(), state, support);
        var removed = new LinkedHashSet<BlockPos>();
        removed.add(request.origin());
        ChainBreaking.breakConnected(request.origin(), limit, tree::neighbors, request::canContinue,
            pos -> tryBreak(request, pos, block -> block.is(request.state().getBlock())) && removed.add(pos));
        if (request.canContinue()) {
            breakLeaves(request, canopy.exclusiveLeaves(removed), 0);
        }
    }

    private void breakLeaves(PendingBreak request, List<BlockPos> leaves, int broken) {
        for (BlockPos pos : leaves) {
            if (broken >= TreeCanopy.BREAK_LIMIT || !request.canContinue()) {
                break;
            }
            if (!pos.equals(request.origin()) && tryBreak(request, pos, TreeFelling::isNaturalLeaf)) {
                broken++;
            }
        }
    }

    private boolean tryBreak(PendingBreak request, BlockPos pos, Predicate<BlockState> matches) {
        ServerLevel level = request.level();
        ServerPlayer player = request.player();
        if (!canAccess(level, player, pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return matches.test(state) && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
            && player.hasCorrectToolForDrops(state) && player.gameMode.destroyBlock(pos)
            && !level.getBlockState(pos).is(state.getBlock());
    }

    private static boolean canAccess(ServerLevel level, ServerPlayer player, BlockPos position) {
        return level.hasChunkAt(position) && level.getWorldBorder().isWithinBounds(position)
            && level.mayInteract(player, position);
    }

    private record PendingBreak(ServerPlayer player, ServerLevel level, BlockPos origin, BlockState state,
                                ItemStack tool, boolean bareHand, int slot) {
        boolean canContinue() {
            // Auto-pickup can fill the selected slot during a bare-handed break.
            return player.getInventory().getSelectedSlot() == slot
                && (bareHand || (!tool.isEmpty() && player.getMainHandItem() == tool));
        }
    }
}
