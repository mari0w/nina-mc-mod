package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.Mth;

public final class NurseryPlayerPose {
    private static final RenderStateDataKey<RestPose> REST = RenderStateDataKey.create();

    private static final RenderStateDataKey<CtFilm.Gesture> CT_GESTURE = RenderStateDataKey.create();

    private NurseryPlayerPose() {}

    public static void extract(Entity rider, ${wardrobeAvatarState} state, float partialTick) {
        var data = (FabricRenderState) state;
        data.setData(CT_GESTURE, null);
        if (rider.getVehicle() instanceof CtSeat seat) {
            data.setData(REST, new RestPose(0, 0.12, -0.83));
            data.setData(CT_GESTURE, seat.gesture());
            state.bodyRot = seat.getYRot();
        } else if (rider.getVehicle() instanceof NurseryBed bed) {
            data.setData(REST, new RestPose(bed.renderedAngle(partialTick), 0.135, -0.46));
            state.bodyRot = bed.getYRot();
        } else if (rider.getVehicle() instanceof HospitalTransport transport) {
            state.bodyRot = Mth.rotLerp(partialTick, transport.yRotO, transport.getYRot());
            if (!transport.isStretcher()) {
                data.setData(REST, null);
                state.yRot = Mth.clamp(Mth.wrapDegrees(rider.getYHeadRot() - state.bodyRot), -65, 65);
                return;
            }
            data.setData(REST, new RestPose(0, 0.12, -0.83));
        } else if (rider.getVehicle() instanceof DiningSeat seat
            && DiningStool.isCompanionChair(seat.level().getBlockState(seat.blockPosition()))) {
            data.setData(REST, null);
            state.bodyRot = seat.getYRot();
            state.yRot = Mth.clamp(Mth.wrapDegrees(rider.getYHeadRot() - state.bodyRot), -65, 65);
            return;
        } else if (rider instanceof LivingEntity living && living.isSleeping() && living.getSleepingPos()
            .filter(pos -> living.level().getBlockState(pos).is(CribSleepBlock.BLOCK)).isPresent()
            && state.bedOrientation != null) {
            // Vanilla positions the sleeper at the head block, one half block from center and 1/8 block above the mattress.
            data.setData(REST, new RestPose(0, 0.135 - 0.125, -0.46 - 0.5));
            state.bodyRot = state.bedOrientation.getOpposite().toYRot();
            state.bedOrientation = null;
        } else {
            data.setData(REST, null);
            return;
        }
        state.yRot = 0;
        state.xRot = 0;
        state.walkAnimationSpeed = 0;
        state.isPassenger = false;
        state.isCrouching = false;
    }

    public static void applyCtArms(HumanoidModel<?> model, ${wardrobeAvatarState} state) {
        var gesture = ((FabricRenderState) state).getData(CT_GESTURE);
        if (gesture == null || gesture == CtFilm.Gesture.REST) {
            return;
        }
        model.rightArm.xRot = 0;
        model.rightArm.zRot = gesture == CtFilm.Gesture.WAVE ? 2.22F : 2.81F;
        if (gesture == CtFilm.Gesture.RAISE) {
            model.leftArm.xRot = 0;
            model.leftArm.zRot = -2.81F;
        }
    }

    static boolean isResting(${wardrobeAvatarState} state) {
        return ((FabricRenderState) state).getData(REST) != null;
    }

    public static boolean rotate(PoseStack poses, ${wardrobeAvatarState} state) {
        var rest = ((FabricRenderState) state).getData(REST);
        if (rest == null) {
            return false;
        }
        poses.rotateDegrees(Axis.YP, 180 - state.bodyRot);
        poses.rotateDegrees(Axis.ZP, rest.angle());
        // Center the laid-out baby on the mattress, with the face turned upward.
        poses.translate(0, rest.height(), rest.forward());
        poses.rotateDegrees(Axis.XP, 90);
        return true;
    }

    private record RestPose(float angle, double height, double forward) {}
}
