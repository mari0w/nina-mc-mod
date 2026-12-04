package com.ninamc;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.shapes.CollisionContext;

final class ChestCarrying {
    private static final AttachmentType<CompoundTag> CARRIED_CHEST = AttachmentRegistry.create(
        Platform.id("carried_chest"), builder -> builder.persistent(CompoundTag.CODEC).copyOnDeath());

    private ChestCarrying() {
    }

    static void register() {
        UseBlockCallback.EVENT.register((user, world, hand, hit) -> {
            if (!(world instanceof ServerLevel level) || !(user instanceof ServerPlayer player)
                || hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) {
                return InteractionResult.PASS;
            }

            BlockPos clicked = hit.getBlockPos();
            CompoundTag carried = player.getAttached(CARRIED_CHEST);
            if (carried != null && !player.isShiftKeyDown()) {
                return place(player, level, clicked.relative(hit.getDirection()), carried);
            }
            if (carried == null && player.isShiftKeyDown()) {
                return pickUp(player, level, clicked);
            }
            return InteractionResult.PASS;
        });
    }

    private static InteractionResult pickUp(ServerPlayer player, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.CHEST) || state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            || !(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)
            || !level.mayInteract(player, pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return InteractionResult.PASS;
        }
        if (!chest.canOpen(player) || ChestBlockEntity.getOpenCount(level, pos) > 0) {
            return InteractionResult.FAIL;
        }

        CompoundTag data = chest.saveWithoutMetadata(level.registryAccess());
        // Suppress inventory drops when the chest moves out of the world.
        if (!level.setBlock(pos, state.getFluidState().createLegacyBlock(),
            Block.UPDATE_ALL | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS)) {
            return InteractionResult.FAIL;
        }
        player.setAttached(CARRIED_CHEST, data);
        showStatus(player, "nina_mc_mod.chest.picked_up");
        return InteractionResult.SUCCESS_SERVER;
    }

    private static InteractionResult place(ServerPlayer player, ServerLevel level, BlockPos pos, CompoundTag data) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)
            || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)) {
            return placementBlocked(player);
        }

        BlockState previous = level.getBlockState(pos);
        boolean waterlogged = previous.is(Blocks.WATER) && previous.getFluidState().isSource();
        BlockState state = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.FACING, player.getDirection().getOpposite())
            .setValue(ChestBlock.WATERLOGGED, waterlogged);
        if ((!previous.isAir() && !waterlogged) || !level.isUnobstructed(state, pos, CollisionContext.empty())
            || !level.setBlock(pos, state, Block.UPDATE_ALL)) {
            return placementBlocked(player);
        }

        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
            if (level.getBlockState(pos) == state) {
                level.setBlock(pos, previous, Block.UPDATE_ALL);
            }
            return placementBlocked(player);
        }
        chest.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        chest.setChanged();
        player.removeAttached(CARRIED_CHEST);
        showStatus(player, "nina_mc_mod.chest.placed");
        return InteractionResult.SUCCESS_SERVER;
    }

    private static InteractionResult placementBlocked(ServerPlayer player) {
        showStatus(player, "nina_mc_mod.chest.place_blocked");
        return InteractionResult.FAIL;
    }

    private static void showStatus(ServerPlayer player, String translationKey) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.translatable(translationKey)));
    }
}
