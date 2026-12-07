package com.ninamc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class XiaobaiFetch {
    private static final int FETCH_RANGE = 24;
    private static final int MAX_DURATION = 400;
    private static final double PICKUP_DISTANCE_SQUARED = 1.21;
    private static final double RETURN_DISTANCE_SQUARED = 2.25;
    private XiaobaiBall ball;
    private ServerPlayer thrower;
    private BlockPos pathGoal;
    private long deadline;
    private boolean started;

    boolean isActive() {
        return ball != null;
    }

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
                var player = thrower;
                ball.returnToPlayer(dog, player);
                cancel(dog);
                dog.waitForThrowFrom(player);
                return true;
            }
            walkTo(level, dog, thrower, RETURN_DISTANCE_SQUARED, 1.27, now);
        } else {
            dog.getLookControl().setLookAt(ball, 45, 55);
            if (ball.onGround() && !ball.isInWater()) {
                if (dog.distanceToSqr(ball) <= PICKUP_DISTANCE_SQUARED && dog.hasLineOfSight(ball)) {
                    ball.carry(dog);
                    dog.getNavigation().stop();
                } else {
                    walkTo(level, dog, ball, PICKUP_DISTANCE_SQUARED, 1.50, now);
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
        pathGoal = null;
        started = false;
    }

    private static boolean withinRange(BlockPos home, BlockPos pos) {
        int dx = pos.getX() - home.getX();
        int dz = pos.getZ() - home.getZ();
        return Math.abs(pos.getY() - home.getY()) <= 6 && (long) dx * dx + (long) dz * dz <= FETCH_RANGE * FETCH_RANGE;
    }

    private void walkTo(ServerLevel level, XiaobaiDog dog, Entity goal, double reachSquared, double speed, long now) {
        var navigation = dog.getNavigation();
        BlockPos target = goal.blockPosition();
        if (now % 10 != 0 || !navigation.isDone() && target.equals(pathGoal)) {
            return;
        }
        var path = navigation.createPath(target, 0);
        if (path == null || !path.canReach()
            || !canReachFrom(level, dog, path.getEndNode().asBlockPos(), goal, reachSquared)) {
            // A ball beside a fence can share the fence's block position.
            var nearby = BlockPos.betweenClosedStream(target.offset(-1, -1, -1), target.offset(1, 1, 1))
                .filter(pos -> canReachFrom(level, dog, pos, goal, reachSquared)
                    && XiaobaiLanding.isSafe(level, pos, dog))
                .map(BlockPos::immutable);
            path = navigation.createPath(nearby, 0);
        }
        if (path != null && path.canReach() && navigation.moveTo(path, speed)) {
            pathGoal = target;
        }
    }

    private static boolean canReachFrom(ServerLevel level, XiaobaiDog dog, BlockPos pos, Entity goal, double reachSquared) {
        Vec3 feet = Vec3.atBottomCenterOf(pos);
        return feet.distanceToSqr(goal.position()) <= reachSquared
            && level.clip(new ClipContext(feet.add(0, dog.getEyeHeight(), 0), goal.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, dog)).getType() == HitResult.Type.MISS;
    }
}
