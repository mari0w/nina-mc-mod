package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class HospitalElevator {
    private static final int MAX_DISTANCE = 48;
    private static final double LANDING_RADIUS = 2;

    private HospitalElevator() {
    }

    static void use(ServerLevel level, BlockPos source, Direction facing, ServerPlayer player, BlockHitResult hit) {
        var center = Vec3.atCenterOf(source);
        var local = hit.getLocation().subtract(center);
        int direction = local.x * facing.getStepX() + local.z * facing.getStepZ() >= 0 ? 1 : -1;
        var target = findLanding(level, source, direction);
        if (target == null) {
            message(player, direction > 0 ? "no_upper" : "no_lower");
            return;
        }
        var vehicle = player.getVehicle();
        var transport = vehicle instanceof HospitalTransport mounted ? mounted : HospitalTransport.pushedBy(player);
        if (vehicle != null && vehicle != transport || !level.mayInteract(player, target)
            || vehicle == null && !onLanding(player, source) || transport != null && !onLanding(transport, source)) {
            message(player, "boarding");
            return;
        }
        int rise = target.getY() - source.getY();
        if (vehicle == null && !canArrive(level, player, player.getBoundingBox(), rise, true)
            || transport != null && !canMoveTransport(level, transport, target, rise)) {
            message(player, "blocked");
            return;
        }
        if (transport != null) {
            move(level, transport, rise);
        }
        if (vehicle == null) {
            move(level, player, rise);
        }
        level.playSound(null, target, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.55F, 1.3F);
    }

    private static BlockPos findLanding(ServerLevel level, BlockPos source, int direction) {
        for (int distance = 3; distance <= MAX_DISTANCE; distance++) {
            var candidate = source.offset(0, distance * direction, 0);
            if (!level.isInWorldBounds(candidate) || !level.isLoaded(candidate)) {
                return null;
            }
            if (level.getBlockState(candidate).is(ShopFixture.block("hospital_elevator"))) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean onLanding(Entity entity, BlockPos floor) {
        double x = floor.getX() + 0.5;
        double z = floor.getZ() + 0.5;
        var bounds = entity instanceof HospitalTransport transport ? transport.elevatorFootprint() : entity.getBoundingBox();
        return bounds.minX >= x - LANDING_RADIUS && bounds.maxX <= x + LANDING_RADIUS
            && bounds.minZ >= z - LANDING_RADIUS && bounds.maxZ <= z + LANDING_RADIUS
            && entity.getY() >= floor.getY() + 0.98 && entity.getY() <= floor.getY() + 2.05;
    }

    private static boolean canMoveTransport(ServerLevel level, HospitalTransport transport, BlockPos target, int rise) {
        if (!transport.isAlive() || !canArrive(level, transport, transport.elevatorFootprint(), rise, true)) {
            return false;
        }
        for (var rider : transport.getPassengers()) {
            if (!(rider instanceof ServerPlayer player) || !player.isAlive() || player.hasDisconnected()
                || !level.mayInteract(player, target)
                || !canArrive(level, player, transport.passengerFootprint(player, transport.position()), rise, false)) {
                return false;
            }
        }
        return true;
    }

    private static boolean canArrive(ServerLevel level, Entity entity, AABB bounds, int rise, boolean needsFloor) {
        var destination = bounds.move(0, rise, 0);
        var base = entity.position().add(0, rise, 0);
        var floor = BlockPos.containing(base.x, base.y - 0.1, base.z);
        var low = BlockPos.containing(destination.minX + 0.001, floor.getY(), destination.minZ + 0.001);
        var high = BlockPos.containing(destination.maxX - 0.001, floor.getY(), destination.maxZ - 0.001);
        if (!level.getWorldBorder().isWithinBounds(destination)
            || !level.isInWorldBounds(BlockPos.containing(destination.maxX, destination.maxY, destination.maxZ))) {
            return false;
        }
        for (var tile : BlockPos.betweenClosed(low, high)) {
            if (!level.isLoaded(tile) || needsFloor
                && !level.getBlockState(tile).isFaceSturdy(level, tile, Direction.UP, SupportType.CENTER)) {
                return false;
            }
        }
        return level.noCollision(entity, destination);
    }

    private static void move(ServerLevel level, Entity entity, int rise) {
        entity.teleport(new TeleportTransition(level, entity.position().add(0, rise, 0), Vec3.ZERO,
            entity.getYRot(), entity.getXRot(), TeleportTransition.DO_NOTHING));
        entity.resetFallDistance();
    }

    private static void message(ServerPlayer player, String key) {
        player.sendOverlayMessage(Component.translatable("nina_mc_mod.hospital_elevator." + key));
    }
}
