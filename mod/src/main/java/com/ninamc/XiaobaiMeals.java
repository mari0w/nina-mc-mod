package com.ninamc;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class XiaobaiMeals {
    private static final int RANGE = 7;
    private BlockPos bowl;
    private Vec3 approach;
    private Vec3 serving;
    private long nextVisit;
    private long deadline;
    private long finish;
    private boolean drinking;

    boolean active() {
        return bowl != null;
    }

    boolean tick(ServerLevel level, BlockPos around, XiaobaiDog dog, long now) {
        if (bowl == null) {
            if (now < nextVisit || dog.isSniffing() || !dog.getNavigation().isDone()) {
                return false;
            }
            if (!findBowl(level, around, dog, now)) {
                nextVisit = now + 300;
                return false;
            }
        }
        if (now >= deadline || finish != 0 && now >= finish || !level.getBlockState(bowl).is(XiaobaiBowls.BLOCK)) {
            interrupt(dog);
            nextVisit = now + 700 + dog.getRandom().nextInt(600);
            return false;
        }
        if (dog.distanceToSqr(approach) <= 0.15) {
            dog.getNavigation().stop();
            if (finish == 0) {
                dog.startMeal(drinking);
                drinking = !drinking;
                finish = now + 50;
                deadline = finish + 1;
            }
            float yaw = (float) Math.toDegrees(Math.atan2(serving.z - dog.getZ(), serving.x - dog.getX())) - 90.0F;
            dog.setYRot(yaw);
            dog.setYBodyRot(yaw);
            dog.getLookControl().setLookAt(serving.x, serving.y, serving.z, 40, 45);
        } else if (dog.getNavigation().isDone() && finish == 0) {
            if (dog.distanceToSqr(approach) > 2.25) {
                interrupt(dog);
                nextVisit = now + 300;
                return false;
            }
            dog.getMoveControl().setWantedPosition(approach.x, approach.y, approach.z, 0.56);
        }
        return true;
    }

    private boolean findBowl(ServerLevel level, BlockPos around, XiaobaiDog dog, long now) {
        var bowls = new ArrayList<BlockPos>();
        for (var pos : BlockPos.betweenClosed(around.offset(-RANGE, -2, -RANGE), around.offset(RANGE, 2, RANGE))) {
            if (pos.distSqr(around) <= RANGE * RANGE && level.isLoaded(pos) && level.getBlockState(pos).is(XiaobaiBowls.BLOCK)) {
                bowls.add(pos.immutable());
            }
        }
        bowls.sort(Comparator.comparingDouble(pos -> dog.distanceToSqr(Vec3.atBottomCenterOf(pos))));
        for (var candidate : bowls) {
            var state = level.getBlockState(candidate);
            var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            var target = XiaobaiBowls.serving(candidate, state, drinking);
            for (var side : new Direction[] {facing, facing.getClockWise(), facing.getCounterClockWise(), facing.getOpposite()}) {
                var adjacent = candidate.relative(side);
                if (!XiaobaiLanding.isSafe(level, adjacent, dog)) {
                    continue;
                }
                var feet = new Vec3(target.x + side.getStepX() * 0.63, candidate.getY(), target.z + side.getStepZ() * 0.63);
                var bounds = dog.getBoundingBox().move(feet.subtract(dog.position()));
                if (!level.noCollision(dog, bounds)) {
                    continue;
                }
                var path = dog.getNavigation().createPath(adjacent, 0);
                if (path != null && path.canReach() && dog.getNavigation().moveTo(path, 0.85)) {
                    bowl = candidate;
                    approach = feet;
                    serving = target;
                    deadline = now + 220;
                    return true;
                }
            }
        }
        return false;
    }

    void interrupt(XiaobaiDog dog) {
        if (bowl != null && dog != null) {
            dog.getNavigation().stop();
            dog.endMeal();
        }
        bowl = null;
        approach = null;
        serving = null;
        finish = 0;
    }

    void reset() {
        interrupt(null);
        nextVisit = 0;
        drinking = false;
    }
}
