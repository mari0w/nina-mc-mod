package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class StrollerPlayerPose {
    private static final RenderStateDataKey<Boolean> HOLDING_HANDLE = RenderStateDataKey.create();

    private static final RenderStateDataKey<Float> SLIDE_CLIMB = RenderStateDataKey.create();
    private static final RenderStateDataKey<Double> SLIDE_SEAT_OFFSET = RenderStateDataKey.create();

    private StrollerPlayerPose() {}

    public static void extract(Entity rider, ${wardrobeAvatarState} state, float partialTick) {
        boolean pushing = BabyStroller.isHoldingHandle(rider);
        ((FabricRenderState) state).setData(HOLDING_HANDLE, pushing ? Boolean.TRUE : null);
        var vehicle = rider.getVehicle();
        var data = (FabricRenderState) state;
        if (vehicle instanceof PlaygroundSlide slide) {
            boolean climbing = !slide.sliding();
            data.setData(SLIDE_CLIMB, climbing ? slide.climbCycle(partialTick) : null);
            data.setData(SLIDE_SEAT_OFFSET, climbing ? null : slide.seatRenderOffset());
            if (climbing) {
                state.isPassenger = false;
            }
        } else {
            data.setData(SLIDE_CLIMB, null);
            data.setData(SLIDE_SEAT_OFFSET, null);
        }
        if (vehicle instanceof BabyStroller || vehicle instanceof GardenSwing || vehicle instanceof RockingChair
            || vehicle instanceof PlaygroundSlide || vehicle instanceof OfficeChair) {
            float headYaw = state.bodyRot + state.yRot;
            state.bodyRot = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
            if (vehicle instanceof OfficeChair chair) {
                state.bodyRot += chair.renderedAngle(partialTick);
            }
            state.yRot = Mth.clamp(Mth.wrapDegrees(headYaw - state.bodyRot), -75.0F, 75.0F);
        } else if (pushing) {
            float headYaw = state.bodyRot + state.yRot;
            state.bodyRot = Mth.rotLerp(partialTick, rider.yRotO, rider.getYRot());
            state.yRot = Mth.wrapDegrees(headYaw - state.bodyRot);
        }
    }

    public static void offsetSlide(PoseStack poses, ${wardrobeAvatarState} state) {
        var offset = ((FabricRenderState) state).getData(SLIDE_SEAT_OFFSET);
        if (offset != null) {
            poses.translate(0, offset, 0);
        }
    }

    public static void positionHands(PlayerModel model, ${wardrobeAvatarState} state) {
        var climb = ((FabricRenderState) state).getData(SLIDE_CLIMB);
        if (climb != null) {
            float swing = 0.42F * Mth.sin(climb);
            model.leftArm.setRotation(-1.95F + swing, 0, 0);
            model.rightArm.setRotation(-1.95F - swing, 0, 0);
            model.leftSleeve.setRotation(-1.95F + swing, 0, 0);
            model.rightSleeve.setRotation(-1.95F - swing, 0, 0);
            model.leftLeg.setRotation(-0.2F - swing, 0, 0);
            model.rightLeg.setRotation(-0.2F + swing, 0, 0);
            model.leftPants.setRotation(-0.2F - swing, 0, 0);
            model.rightPants.setRotation(-0.2F + swing, 0, 0);
        }
        if (!Boolean.TRUE.equals(((FabricRenderState) state).getData(HOLDING_HANDLE))) {
            return;
        }
        model.leftArm.setRotation(-1.06F, -0.08F, -0.02F);
        model.rightArm.setRotation(-1.06F, 0.08F, 0.02F);
        model.leftSleeve.setRotation(-1.06F, -0.08F, -0.02F);
        model.rightSleeve.setRotation(-1.06F, 0.08F, 0.02F);
    }
}
