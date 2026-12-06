package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

record GarlandSpan(Vec3 start, Vec3 end) {
    static final int MAX_LENGTH = 20;

    static GarlandSpan between(BlockPos start, Direction firstFace, BlockPos end, Direction lastFace) {
        return new GarlandSpan(attachment(start, firstFace), attachment(end, lastFace));
    }

    private static Vec3 attachment(BlockPos pos, Direction facing) {
        return Vec3.atCenterOf(pos).subtract(Vec3.atLowerCornerOf(facing.getUnitVec3i()).scale(0.19));
    }

    boolean validLength() {
        return start.subtract(end).horizontalDistanceSqr() >= 2.25 && start.distanceToSqr(end) <= MAX_LENGTH * MAX_LENGTH;
    }

    int segments() {
        return Math.max(8, (int) Math.ceil(start.distanceTo(end) * 2));
    }

    Vec3 at(double fraction) {
        double sag = Math.min(1.35, start.subtract(end).horizontalDistance() * 0.115);
        return start.lerp(end, fraction).add(0, -sag * 4 * fraction * (1 - fraction), 0);
    }
}
