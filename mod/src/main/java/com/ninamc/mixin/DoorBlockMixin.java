package com.ninamc.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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

        Direction facing = door.getValue(DoorBlock.FACING);
        DoorHingeSide hinge = door.getValue(DoorBlock.HINGE);
        DoubleBlockHalf half = door.getValue(DoorBlock.HALF);
        boolean lower = half == DoubleBlockHalf.LOWER;
        DoorHingeSide pairedHinge = hinge == DoorHingeSide.LEFT ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT;
        Direction towardPair = hinge == DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise();
        DoubleBlockHalf otherHalf = lower ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER;

        BlockPos pairedPos = pos.relative(towardPair);
        BlockPos pairedOtherHalf = lower ? pairedPos.above() : pairedPos.below();
        if (!level.getWorldBorder().isWithinBounds(pairedPos) || !level.hasChunkAt(pairedPos)
            || !level.mayInteract(player, pairedPos) || !level.mayInteract(player, pairedOtherHalf)) {
            return;
        }

        BlockPos doorOtherHalf = lower ? pos.above() : pos.below();
        BlockState pairedDoor = level.getBlockState(pairedPos);
        if (nina$matchesDoorHalf(pairedDoor, door, half, pairedHinge)
            && nina$matchesDoorHalf(level.getBlockState(pairedOtherHalf), door, otherHalf, pairedHinge)
            && nina$matchesDoorHalf(level.getBlockState(doorOtherHalf), door, otherHalf, hinge)) {
            ((DoorBlock) door.getBlock()).setOpen(player, level, pairedDoor, pairedPos, door.getValue(DoorBlock.OPEN));
        }
    }

    @Unique
    private static boolean nina$matchesDoorHalf(BlockState candidate, BlockState door, DoubleBlockHalf half,
                                                DoorHingeSide hinge) {
        return candidate.is(door.getBlock()) && candidate.getValue(DoorBlock.FACING) == door.getValue(DoorBlock.FACING)
            && candidate.getValue(DoorBlock.HALF) == half && candidate.getValue(DoorBlock.HINGE) == hinge;
    }
}
