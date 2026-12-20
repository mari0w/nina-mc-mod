package com.ninamc;

import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Horizontal walking geometry shared by the link setup, movement and arm pose. */
final class HandHoldingMotion {
    static final double SIDE_DISTANCE = 0.88;
    static final double TRAIL_DISTANCE = 0.45;
    static final double MAX_DISTANCE = 6.0;
    private static final double DEAD_ZONE = 0.16;

    private HandHoldingMotion() {}

    static Vec3 forward(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vec3(-Math.sin(angle), 0, Math.cos(angle));
    }

    static Vec3 left(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    static boolean onLeft(Vec3 offset, float yaw) {
        return offset.dot(left(yaw)) >= 0;
    }

    static Vec3 destination(Vec3 leader, float yaw, boolean leftSide, boolean narrow) {
        if (narrow) {
            return leader.subtract(forward(yaw).scale(0.95));
        }
        return leader.add(left(yaw).scale(leftSide ? SIDE_DISTANCE : -SIDE_DISTANCE))
            .subtract(forward(yaw).scale(TRAIL_DISTANCE));
    }

    static Vec2 movement(Vec3 offset, float yaw) {
        double length = Math.hypot(offset.x, offset.z);
        if (length <= DEAD_ZONE) {
            return Vec2.ZERO;
        }
        // Slow down near the target, so players do not oscillate around it.
        double scale = Math.min(1.0, (length - DEAD_ZONE) * 2.0) / length;
        return new Vec2((float) (offset.dot(left(yaw)) * scale),
            (float) (offset.dot(forward(yaw)) * scale));
    }
}
