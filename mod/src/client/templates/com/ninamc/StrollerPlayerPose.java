package com.ninamc;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class StrollerPlayerPose {
    private static final RenderStateDataKey<Boolean> HOLDING_HANDLE = RenderStateDataKey.create();

    private StrollerPlayerPose() {}

    public static void extract(Entity rider, ${wardrobeAvatarState} state, float partialTick) {
        boolean pushing = BabyStroller.isHoldingHandle(rider);
        ((FabricRenderState) state).setData(HOLDING_HANDLE, pushing ? Boolean.TRUE : null);
        var vehicle = rider.getVehicle();
        if (vehicle instanceof BabyStroller || vehicle instanceof GardenSwing || vehicle instanceof RockingChair) {
            float headYaw = state.bodyRot + state.yRot;
            state.bodyRot = Mth.rotLerp(partialTick, vehicle.yRotO, vehicle.getYRot());
            state.yRot = Mth.clamp(Mth.wrapDegrees(headYaw - state.bodyRot), -75.0F, 75.0F);
        } else if (pushing) {
            float headYaw = state.bodyRot + state.yRot;
            state.bodyRot = Mth.rotLerp(partialTick, rider.yRotO, rider.getYRot());
            state.yRot = Mth.wrapDegrees(headYaw - state.bodyRot);
        }
    }

    public static void positionHands(PlayerModel model, ${wardrobeAvatarState} state) {
        if (!Boolean.TRUE.equals(((FabricRenderState) state).getData(HOLDING_HANDLE))) {
            return;
        }
        model.leftArm.setRotation(-1.06F, -0.08F, -0.02F);
        model.rightArm.setRotation(-1.06F, 0.08F, 0.02F);
        model.leftSleeve.setRotation(-1.06F, -0.08F, -0.02F);
        model.rightSleeve.setRotation(-1.06F, 0.08F, 0.02F);
    }
}
