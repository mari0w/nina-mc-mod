package com.ninamc.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DoorBlock.class)
abstract class DoorBlockMixin {
    @Inject(method = "useWithoutItem", at = @At("RETURN"))
    private void nina$syncPairedDoor(BlockState state, Level world, BlockPos pos, Player user, BlockHitResult hit,
                                    CallbackInfoReturnable<InteractionResult> result) {
        if (!(world instanceof ServerLevel level) || !(user instanceof ServerPlayer player)
            || !result.getReturnValue().consumesAction()) {
            return;
        }

        BlockState door = level.getBlockState(pos);
        if (door.getBlock() != state.getBlock()) {
            return;
        }

        BlockPos pairedPos = nina$findPairedDoor(level, pos, door);
        if (pairedPos == null || !level.mayInteract(player, pairedPos)
            || !level.mayInteract(player, nina$otherHalfPos(pairedPos, door.getValue(DoorBlock.HALF)))) {
            return;
        }

        ((DoorBlock) door.getBlock()).setOpen(player, level, level.getBlockState(pairedPos), pairedPos,
            door.getValue(DoorBlock.OPEN));
    }

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void nina$syncIronDoorPower(BlockState door, Level world, BlockPos pos, Block source,
                                        Orientation orientation, boolean movedByPiston, CallbackInfo callback) {
        if (!(world instanceof ServerLevel level) || !door.is(Blocks.IRON_DOOR)) {
            return;
        }

        DoubleBlockHalf half = door.getValue(DoorBlock.HALF);
        BlockPos pairedPos = nina$findPairedDoor(level, pos, door);
        if (pairedPos == null) {
            if (source == Blocks.IRON_DOOR && door.getValue(DoorBlock.POWERED)
                && !nina$hasDoorSignal(level, pos, half)) {
                nina$setIronDoorPower(level, pos, door, false);
            }
            return;
        }

        boolean powered = nina$hasDoorSignal(level, pos, half) || nina$hasDoorSignal(level, pairedPos, half);
        nina$setIronDoorPower(level, pos, door, powered);
        nina$setIronDoorPower(level, pairedPos, level.getBlockState(pairedPos), powered);
        callback.cancel();
    }

    @Unique
    private static BlockPos nina$findPairedDoor(ServerLevel level, BlockPos pos, BlockState door) {
        Direction facing = door.getValue(DoorBlock.FACING);
        DoorHingeSide hinge = door.getValue(DoorBlock.HINGE);
        DoubleBlockHalf half = door.getValue(DoorBlock.HALF);
        DoorHingeSide pairedHinge = hinge == DoorHingeSide.LEFT ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT;
        Direction towardPair = hinge == DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise();

        BlockPos pairedPos = pos.relative(towardPair);
        if (!level.getWorldBorder().isWithinBounds(pairedPos) || !level.hasChunkAt(pairedPos)) {
            return null;
        }

        DoubleBlockHalf otherHalf = half == DoubleBlockHalf.LOWER ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER;
        if (nina$matchesDoorHalf(level.getBlockState(pairedPos), door, half, pairedHinge)
            && nina$matchesDoorHalf(level.getBlockState(nina$otherHalfPos(pairedPos, half)), door, otherHalf, pairedHinge)
            && nina$matchesDoorHalf(level.getBlockState(nina$otherHalfPos(pos, half)), door, otherHalf, hinge)) {
            return pairedPos;
        }
        return null;
    }

    @Unique
    private static BlockPos nina$otherHalfPos(BlockPos pos, DoubleBlockHalf half) {
        return half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
    }

    @Unique
    private static boolean nina$hasDoorSignal(ServerLevel level, BlockPos pos, DoubleBlockHalf half) {
        return level.hasNeighborSignal(pos) || level.hasNeighborSignal(nina$otherHalfPos(pos, half));
    }

    @Unique
    private static void nina$setIronDoorPower(ServerLevel level, BlockPos pos, BlockState door, boolean powered) {
        BlockState poweredDoor = door.setValue(DoorBlock.POWERED, powered);
        if (door.getValue(DoorBlock.OPEN) != powered) {
            ((DoorBlock) door.getBlock()).setOpen(null, level, poweredDoor, pos, powered);
        } else if (poweredDoor != door) {
            level.setBlock(pos, poweredDoor, Block.UPDATE_CLIENTS);
        }
    }

    @Unique
    private static boolean nina$matchesDoorHalf(BlockState candidate, BlockState door, DoubleBlockHalf half,
                                                DoorHingeSide hinge) {
        return candidate.is(door.getBlock()) && candidate.getValue(DoorBlock.FACING) == door.getValue(DoorBlock.FACING)
            && candidate.getValue(DoorBlock.HALF) == half && candidate.getValue(DoorBlock.HINGE) == hinge;
    }
}
