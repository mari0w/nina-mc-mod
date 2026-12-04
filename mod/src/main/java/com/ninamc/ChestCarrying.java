package com.ninamc;

import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
    private static final int MOVE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
        | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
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
        if (!canAccess(player, level, pos) || !level.getBlockState(pos).is(Blocks.CHEST)) {
            return InteractionResult.PASS;
        }
        ChestPart first = readPart(player, level, pos);
        if (first == null) {
            return InteractionResult.FAIL;
        }
        ChestType type = first.chest().getValue(ChestBlock.TYPE);
        List<ChestPart> parts = List.of(first);
        if (type != ChestType.SINGLE) {
            BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(first.chest()));
            ChestPart other = readPart(player, level, otherPos);
            if (other == null || other.chest().getValue(ChestBlock.TYPE) != type.getOpposite()
                || other.chest().getValue(ChestBlock.FACING) != first.chest().getValue(ChestBlock.FACING)) {
                return InteractionResult.FAIL;
            }
            parts = type == ChestType.LEFT ? List.of(first, other) : List.of(other, first);
        }
        if (!moveBlocks(level, parts, false)) {
            return InteractionResult.FAIL;
        }
        player.setAttached(CARRIED_CHEST, Contents.pack(parts.stream().map(ChestPart::contents).toList()));
        notifyNeighbors(level, parts, false);
        showStatus(player, "nina_mc_mod.chest.picked_up");
        return InteractionResult.SUCCESS_SERVER;
    }

    private static ChestPart readPart(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!canAccess(player, level, pos)) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.CHEST) || !(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)
            || !chest.canOpen(player) || ChestBlockEntity.getOpenCount(level, pos) > 0) {
            return null;
        }
        return new ChestPart(pos, state, state.getFluidState().createLegacyBlock(),
            chest.saveWithoutMetadata(level.registryAccess()));
    }

    private static InteractionResult place(ServerPlayer player, ServerLevel level, BlockPos pos, CompoundTag data) {
        List<CompoundTag> contents = Contents.unpack(data);
        if (contents.isEmpty()) {
            return placementBlocked(player);
        }
        boolean large = contents.size() == 2;
        BlockState state = Blocks.CHEST.defaultBlockState()
            .setValue(ChestBlock.FACING, player.getDirection().getOpposite())
            .setValue(ChestBlock.TYPE, large ? ChestType.LEFT : ChestType.SINGLE);
        ChestPart first = preparePart(player, level, pos, state, contents.getFirst());
        if (first == null) {
            return placementBlocked(player);
        }
        List<ChestPart> parts = List.of(first);
        if (large) {
            BlockPos rightPos = pos.relative(ChestBlock.getConnectedDirection(state));
            ChestPart right = preparePart(player, level, rightPos, state.setValue(ChestBlock.TYPE, ChestType.RIGHT),
                contents.getLast());
            if (right == null) {
                return placementBlocked(player);
            }
            parts = List.of(first, right);
        }
        if (!moveBlocks(level, parts, true)) {
            return placementBlocked(player);
        }
        player.removeAttached(CARRIED_CHEST);
        notifyNeighbors(level, parts, true);
        showStatus(player, "nina_mc_mod.chest.placed");
        return InteractionResult.SUCCESS_SERVER;
    }

    private static ChestPart preparePart(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state,
                                         CompoundTag contents) {
        if (!canAccess(player, level, pos)) {
            return null;
        }
        BlockState previous = level.getBlockState(pos);
        boolean waterlogged = previous.is(Blocks.WATER) && previous.getFluidState().isSource();
        BlockState chest = state.setValue(ChestBlock.WATERLOGGED, waterlogged);
        if ((!previous.isAir() && !waterlogged) || !level.isUnobstructed(chest, pos, CollisionContext.empty())) {
            return null;
        }
        return new ChestPart(pos, chest, previous, contents);
    }

    private static boolean canAccess(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos)
            && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos);
    }

    private static boolean moveBlocks(ServerLevel level, List<ChestPart> parts, boolean placing) {
        int applied = 0;
        for (ChestPart part : parts) {
            if (!level.setBlock(part.pos(), part.state(placing), MOVE_FLAGS)) {
                restoreBlocks(level, parts.subList(0, applied), !placing);
                return false;
            }
            applied++;
        }
        if (placing) {
            if (parts.stream().anyMatch(part -> !(level.getBlockEntity(part.pos()) instanceof ChestBlockEntity))) {
                restoreBlocks(level, parts, false);
                return false;
            }
            loadContents(level, parts);
        }
        return true;
    }

    private static void restoreBlocks(ServerLevel level, List<ChestPart> parts, boolean containsChests) {
        for (ChestPart part : parts) {
            level.setBlock(part.pos(), part.state(containsChests), MOVE_FLAGS);
        }
        if (containsChests) {
            loadContents(level, parts);
        }
    }

    private static void loadContents(ServerLevel level, List<ChestPart> parts) {
        for (ChestPart part : parts) {
            var chest = (ChestBlockEntity) level.getBlockEntity(part.pos());
            chest.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(),
                part.contents()));
        }
    }

    private static void notifyNeighbors(ServerLevel level, List<ChestPart> parts, boolean placing) {
        for (ChestPart part : parts) {
            BlockPos pos = part.pos();
            BlockState previous = part.state(!placing);
            BlockState next = level.getBlockState(pos);
            level.updateNeighborsAt(pos, previous.getBlock());
            level.updateNeighbourForOutputSignal(pos, Blocks.CHEST);
            previous.updateIndirectNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
            next.updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
            next.updateIndirectNeighbourShapes(level, pos, Block.UPDATE_CLIENTS);
        }
        if (placing) {
            for (ChestPart part : parts) {
                if (level.getBlockEntity(part.pos()) instanceof ChestBlockEntity chest) {
                    chest.setChanged();
                }
            }
        }
    }

    private static InteractionResult placementBlocked(ServerPlayer player) {
        showStatus(player, "nina_mc_mod.chest.place_blocked");
        return InteractionResult.FAIL;
    }

    private static void showStatus(ServerPlayer player, String translationKey) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.translatable(translationKey)));
    }

    private record ChestPart(BlockPos pos, BlockState chest, BlockState space, CompoundTag contents) {
        BlockState state(boolean containsChest) {
            return containsChest ? chest : space;
        }
    }

    static final class Contents {
        private static final String DOUBLE_CONTENTS = "NinaDoubleContents";

        private Contents() {
        }

        static CompoundTag pack(List<CompoundTag> contents) {
            if (contents.size() == 1) {
                return contents.getFirst();
            }
            var halves = new ListTag();
            halves.addAll(contents);
            var data = new CompoundTag();
            data.put(DOUBLE_CONTENTS, halves);
            return data;
        }

        static List<CompoundTag> unpack(CompoundTag data) {
            if (!data.contains(DOUBLE_CONTENTS)) {
                return List.of(data);
            }
            var halves = data.getListOrEmpty(DOUBLE_CONTENTS);
            if (halves.size() != 2) {
                return List.of();
            }
            var left = halves.getCompound(0);
            var right = halves.getCompound(1);
            return left.isEmpty() || right.isEmpty() ? List.of() : List.of(left.get(), right.get());
        }
    }
}
