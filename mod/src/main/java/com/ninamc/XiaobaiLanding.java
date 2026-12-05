package com.ninamc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class XiaobaiLanding {
    private static final List<BlockPos> HOME_OFFSETS = offsets(0, 3);
    private static final List<BlockPos> GUARD_OFFSETS = offsets(2, 4);

    private XiaobaiLanding() {
    }

    static BlockPos nearHome(ServerLevel level, BlockPos home, XiaobaiDog dog) {
        for (BlockPos offset : HOME_OFFSETS) {
            BlockPos position = home.offset(offset);
            if (isSafe(level, position, dog)) {
                return position;
            }
        }
        return null;
    }

    static BlockPos nearPlayer(ServerLevel level, ServerPlayer player, Vec3 threatPosition, XiaobaiDog dog) {
        Vec3 towardThreat = threatPosition.subtract(player.position());
        Vec3 playerCenter = player.position().add(0, 0.65, 0);
        for (BlockPos offset : rescueOffsets(towardThreat, player.getLookAngle())) {
            BlockPos position = player.blockPosition().offset(offset);
            Vec3 feet = Vec3.atBottomCenterOf(position);
            if (feet.distanceToSqr(threatPosition) >= 4.0 && isSafe(level, position, dog)
                && level.clip(new ClipContext(feet.add(0, 0.55, 0), playerCenter,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
                return position;
            }
        }
        return null;
    }

    static List<BlockPos> greetingSpots(ServerLevel level, ServerPlayer player, XiaobaiDog dog, BlockPos home, int range) {
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos offset : HOME_OFFSETS) {
            BlockPos position = player.blockPosition().offset(offset);
            Vec3 feet = Vec3.atBottomCenterOf(position);
            double toPlayer = player.distanceToSqr(feet);
            if (toPlayer >= 1.0 && toPlayer <= 3.24 && position.distSqr(home) <= range * range
                && isSafe(level, position, dog)) {
                spots.add(position);
            }
        }
        spots.sort(Comparator.comparingDouble(position -> dog.distanceToSqr(Vec3.atBottomCenterOf(position))));
        return spots;
    }

    static List<BlockPos> rescueOffsets(Vec3 towardThreat, Vec3 look) {
        Vec3 away = new Vec3(-towardThreat.x, 0, -towardThreat.z).normalize();
        List<BlockPos> offsets = new ArrayList<>(GUARD_OFFSETS);
        offsets.sort(Comparator.comparingDouble(offset -> arrivalScore(offset, away, look)));
        return offsets;
    }

    private static List<BlockPos> offsets(int minRadius, int maxRadius) {
        List<BlockPos> offsets = new ArrayList<>();
        for (int x = -maxRadius; x <= maxRadius; x++) {
            for (int z = -maxRadius; z <= maxRadius; z++) {
                int distanceSquared = x * x + z * z;
                if (distanceSquared >= minRadius * minRadius && distanceSquared <= maxRadius * maxRadius) {
                    for (int y = -1; y <= 1; y++) {
                        offsets.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        offsets.sort(Comparator.comparingDouble(offset -> arrivalScore(offset, Vec3.ZERO, Vec3.ZERO)));
        return List.copyOf(offsets);
    }

    private static double arrivalScore(BlockPos offset, Vec3 away, Vec3 look) {
        Vec3 horizontal = new Vec3(offset.getX(), 0, offset.getZ());
        Vec3 direction = horizontal.normalize();
        return horizontal.length() + 2.0 * Math.abs(offset.getY()) - direction.dot(away) + 0.6 * direction.dot(look);
    }

    static boolean isSafe(ServerLevel level, BlockPos position, XiaobaiDog dog) {
        BlockPos floor = position.below();
        if (!level.isPositionEntityTicking(position) || level.isOutsideBuildHeight(position)
            || level.isOutsideBuildHeight(floor)) {
            return false;
        }
        var box = XiaobaiDog.TYPE.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(position));
        if (!level.getWorldBorder().isWithinBounds(box)) {
            return false;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos adjacent = position.relative(direction);
            if (!level.isLoaded(adjacent) || level.getFluidState(adjacent).is(FluidTags.LAVA)
                || level.getFluidState(adjacent.above()).is(FluidTags.LAVA)) {
                return false;
            }
        }
        BlockState footing = level.getBlockState(floor);
        return footing.isFaceSturdy(level, floor, Direction.UP) && !hazard(footing)
            && !hazard(level.getBlockState(position)) && !hazard(level.getBlockState(position.above()))
            && hasRoom(level, box, dog);
    }

    static boolean cushionIsSafe(ServerLevel level, BlockPos pos, XiaobaiDog dog) {
        if (!level.isPositionEntityTicking(pos) || !level.getBlockState(pos).is(XiaobaiBed.BLOCK)) {
            return false;
        }
        var box = XiaobaiDog.TYPE.getDimensions().makeBoundingBox(XiaobaiBed.cushion(pos));
        return !hazard(level.getBlockState(pos.above()))
            && level.getWorldBorder().isWithinBounds(box) && hasRoom(level, box, dog);
    }

    private static boolean hasRoom(ServerLevel level, AABB box, XiaobaiDog dog) {
        return level.noCollision(dog, box)
            && level.getEntities(dog, box, entity -> entity instanceof LivingEntity && !entity.isSpectator()).isEmpty();
    }

    private static boolean hazard(BlockState state) {
        return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK)
            || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE)
            || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
            || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL);
    }
}
