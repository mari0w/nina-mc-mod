package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.world.entity.Entity;

public final class NurseryPlayerPose {
    private static final RenderStateDataKey<Float> CRADLE_ANGLE = RenderStateDataKey.create();

    private NurseryPlayerPose() {}

    public static void extract(Entity rider, ${wardrobeAvatarState} state, float partialTick) {
        var data = (FabricRenderState) state;
        if (!(rider.getVehicle() instanceof NurseryBed bed)) {
            data.setData(CRADLE_ANGLE, null);
            return;
        }
        data.setData(CRADLE_ANGLE, bed.renderedAngle(partialTick));
        state.bodyRot = bed.getYRot();
        state.yRot = 0;
        state.xRot = 0;
        state.walkAnimationSpeed = 0;
        state.isPassenger = false;
        state.isCrouching = false;
    }

    public static boolean rotate(PoseStack poses, ${wardrobeAvatarState} state) {
        var angle = ((FabricRenderState) state).getData(CRADLE_ANGLE);
        if (angle == null) {
            return false;
        }
        poses.rotateDegrees(Axis.YP, 180 - state.bodyRot);
        poses.rotateDegrees(Axis.ZP, angle);
        // Center the laid-out baby on the mattress, with the face turned upward.
        poses.translate(0, 0.135, -0.46);
        poses.rotateDegrees(Axis.XP, 90);
        return true;
    }
}
