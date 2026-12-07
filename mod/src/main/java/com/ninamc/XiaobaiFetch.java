package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class XiaobaiFetch {
    private static final int FETCH_RANGE = 24;
    private static final int MAX_DURATION = 400;
    private static final double PICKUP_DISTANCE_SQUARED = 1.21;
    private static final double RETURN_DISTANCE_SQUARED = 2.25;
    private XiaobaiBall ball;
    private ServerPlayer thrower;
    private long deadline;
    private boolean started;

    void offer(ServerPlayer player, XiaobaiBall thrown, long now) {
        if (ball == null) {
            ball = thrown;
            thrower = player;
            deadline = now + MAX_DURATION;
        }
    }

    boolean tick(ServerLevel level, BlockPos home, XiaobaiDog dog, long now) {
        if (ball == null) {
            return false;
        }
        if (now >= deadline || dog == null || dog.getTarget() != null || ball.isRemoved() || ball.isInLava()
            || !thrower.isAlive() || thrower.isRemoved() || thrower.isSpectator() || thrower.level() != level
            || !withinRange(home, thrower.blockPosition()) || !level.isPositionEntityTicking(ball.blockPosition())
            || ball.onGround() && !withinRange(home, ball.blockPosition())) {
            cancel(dog);
            return false;
        }

        if (!started) {
            if (!dog.hasLineOfSight(ball)) {
                return false;
            }
            started = true;
            dog.beginFetch();
        }

        if (ball.carriedBy(dog)) {
            dog.getLookControl().setLookAt(thrower, 35, 35);
            if (dog.distanceToSqr(thrower) <= RETURN_DISTANCE_SQUARED && dog.hasLineOfSight(thrower)) {
                ball.returnToPlayer(dog, thrower);
                cancel(dog);
                return false;
            }
            walkTo(dog, thrower.blockPosition(), 1.27, now);
        } else {
            dog.getLookControl().setLookAt(ball, 45, 55);
            if (ball.onGround() && !ball.isInWater()) {
                if (dog.distanceToSqr(ball) <= PICKUP_DISTANCE_SQUARED && dog.hasLineOfSight(ball)) {
                    ball.carry(dog);
                    dog.getNavigation().stop();
                } else {
                    walkTo(dog, ball.blockPosition(), 1.50, now);
                }
            }
        }
        return true;
    }

    void cancel(XiaobaiDog dog) {
        if (ball != null && ball.isCarried()) {
            ball.release();
        }
        if (started && dog != null) {
            dog.endFetch();
        }
        ball = null;
        thrower = null;
        started = false;
    }

    private static boolean withinRange(BlockPos home, BlockPos pos) {
        int dx = pos.getX() - home.getX();
        int dz = pos.getZ() - home.getZ();
        return Math.abs(pos.getY() - home.getY()) <= 6 && (long) dx * dx + (long) dz * dz <= FETCH_RANGE * FETCH_RANGE;
    }

    private static void walkTo(XiaobaiDog dog, BlockPos target, double speed, long now) {
        var navigation = dog.getNavigation();
        if (now % 10 != 0 || !navigation.isDone() && target.equals(navigation.getTargetPos())) {
            return;
        }
        var path = navigation.createPath(target, 0);
        if (path != null && path.canReach()) {
            navigation.moveTo(path, speed);
        }
    }
}
