package com.ninamc;

import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

final class CropHarvesting {
    private CropHarvesting() {
    }

    static void register() {
        UseBlockCallback.EVENT.register((user, world, hand, hit) -> {
            if (!(world instanceof ServerLevel level) || !(user instanceof ServerPlayer player)
                || hand != InteractionHand.MAIN_HAND || !player.isAlive()
                || player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL
                || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
                return InteractionResult.PASS;
            }
            return harvest(player, level, hit.getBlockPos());
        });
    }

    private static InteractionResult harvest(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock crop)
            || !(state.is(Blocks.WHEAT) || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES)
                || state.is(Blocks.BEETROOTS))
            || !crop.isMaxAge(state) || !level.mayInteract(player, pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return InteractionResult.PASS;
        }

        BlockState seedling = crop.getStateForAge(0);
        if (!seedling.canSurvive(level, pos)) {
            return InteractionResult.PASS;
        }

        Item plantingItem = state.getCloneItemStack(level, pos, false).getItem();
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, ItemStack.EMPTY);
        if (!level.setBlock(pos, seedling, Block.UPDATE_ALL)) {
            return InteractionResult.PASS;
        }

        // Keep one seed or crop from the harvest for the plant that was just replanted.
        drops.stream().filter(stack -> stack.is(plantingItem)).findFirst().ifPresent(stack -> stack.shrink(1));
        for (ItemStack drop : drops) {
            Block.popResource(level, pos, drop);
        }
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        return InteractionResult.SUCCESS_SERVER;
    }
}
