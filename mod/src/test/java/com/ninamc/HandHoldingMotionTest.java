package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class HandHoldingMotionTest {
    @Test
    void sideAndTrailRotateWithTheLeader() {
        for (float yaw : new float[] {0, 90, 180, -90, 45}) {
            var left = HandHoldingMotion.destination(Vec3.ZERO, yaw, true, false);
            var right = HandHoldingMotion.destination(Vec3.ZERO, yaw, false, false);
            assertTrue(HandHoldingMotion.onLeft(left, yaw));
            assertFalse(HandHoldingMotion.onLeft(right, yaw));
            assertEquals(HandHoldingMotion.SIDE_DISTANCE, left.dot(HandHoldingMotion.left(yaw)), 1e-6);
            assertEquals(-HandHoldingMotion.SIDE_DISTANCE, right.dot(HandHoldingMotion.left(yaw)), 1e-6);
            assertEquals(-HandHoldingMotion.TRAIL_DISTANCE, left.dot(HandHoldingMotion.forward(yaw)), 1e-6);
            var trail = HandHoldingMotion.destination(Vec3.ZERO, yaw, true, true);
            assertEquals(0, trail.dot(HandHoldingMotion.left(yaw)), 1e-6);
            assertEquals(-0.95, trail.dot(HandHoldingMotion.forward(yaw)), 1e-6);
        }
    }

    @Test
    void movementStopsAtTargetAndNeverExceedsNormalInput() {
        assertEquals(0, HandHoldingMotion.movement(new Vec3(0.1, 2, 0), 0).lengthSquared(), 1e-6);
        var slow = HandHoldingMotion.movement(new Vec3(0, 0, 0.3), 0);
        assertTrue(slow.y > 0 && slow.y < 1);
        var fast = HandHoldingMotion.movement(new Vec3(8, 0, 8), 0);
        assertEquals(1, fast.lengthSquared(), 1e-6);
        var backwards = HandHoldingMotion.movement(new Vec3(0, 0, 2), 180);
        assertEquals(0, backwards.x, 1e-6);
        assertEquals(-1, backwards.y, 1e-6);
    }
}
