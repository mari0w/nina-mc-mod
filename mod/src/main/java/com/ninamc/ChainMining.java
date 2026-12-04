package com.ninamc;

import com.ninamc.core.ChainBreaking;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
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
        pending.removeIf(request -> request.player() == player);
    }

    void afterBreak(Level world, Player breaker, BlockPos origin, BlockState root, BlockEntity blockEntity) {
        boolean tree = root.is(BlockTags.LOGS);
        var settings = NinaMod.settings();
        int limit = tree ? settings.treeLimit() : settings.chainLimit();
        if (limit <= 1 || !(world instanceof ServerLevel level) || !(breaker instanceof ServerPlayer player)
            || chaining.contains(player)) {
            return;
        }
        ItemStack tool = player.getMainHandItem();
        if (!canChain(player, root, blockEntity, tool) || !player.hasCorrectToolForDrops(root)) {
            return;
        }
        pending.add(new PendingBreak(player, level, origin.immutable(), root.getBlock(), tool, limit, tree));
    }

    boolean collectsDrops(ServerPlayer player, ServerLevel level, BlockState state, BlockEntity blockEntity,
                          ItemStack tool) {
        return player.level() == level && player.isAlive() && canChain(player, state, blockEntity, tool)
            && Platform.blockDropsEnabled(level);
    }

    private boolean canChain(ServerPlayer player, BlockState state, BlockEntity blockEntity, ItemStack tool) {
        return blockEntity == null && held.contains(player.getUUID())
            && player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
            && ((state.is(BlockTags.LOGS) && tool.is(ItemTags.AXES))
                || (state.is(ORES) && tool.is(ItemTags.PICKAXES)));
    }

    void breakPending() {
        int requests = pending.size();
        for (int index = 0; index < requests; index++) {
            PendingBreak request = pending.remove();
            ServerPlayer player = request.player();
            ServerLevel level = request.level();
            if (!held.contains(player.getUUID()) || player.level() != level || !player.isAlive()
                || player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) {
                continue;
            }
            chaining.add(player);
            try {
                ChainBreaking.breakConnected(request.origin(), request.limit(),
                    pos -> request.tree()
                        ? TreeFelling.neighbors(pos, request.block(), neighbor -> canAccess(level, player, neighbor)
                            ? level.getBlockState(neighbor) : Blocks.AIR.defaultBlockState())
                        : Arrays.stream(SIDES).map(pos::relative).toList(),
                    () -> !request.tool().isEmpty() && player.getMainHandItem() == request.tool(),
                    candidate -> {
                        if (!canAccess(level, player, candidate)) {
                            return false;
                        }
                        BlockState state = level.getBlockState(candidate);
                        return state.is(request.block()) && !state.hasBlockEntity()
                            && state.getDestroySpeed(level, candidate) >= 0 && player.hasCorrectToolForDrops(state)
                            && player.gameMode.destroyBlock(candidate) && !level.getBlockState(candidate).is(request.block());
                    });
            } finally {
                chaining.remove(player);
            }
        }
    }

    private static boolean canAccess(ServerLevel level, ServerPlayer player, BlockPos position) {
        return level.hasChunkAt(position) && level.getWorldBorder().isWithinBounds(position)
            && level.mayInteract(player, position);
    }

    private record PendingBreak(ServerPlayer player, ServerLevel level, BlockPos origin, Block block, ItemStack tool,
                                int limit, boolean tree) {
    }
}
