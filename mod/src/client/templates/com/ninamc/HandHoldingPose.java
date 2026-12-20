package com.ninamc;

import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import ${wardrobePlayerModelPackage}.PlayerModel;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Aim the nearer arm and its sleeve at the partner without changing the walking animation. */
public final class HandHoldingPose {
    private static final RenderStateDataKey<ArmPose> HAND = RenderStateDataKey.create();

    private HandHoldingPose() {}

    public static void extract(Entity entity, ${wardrobeAvatarState} state, float partialTick) {
        var data = (FabricRenderState) state;
        data.setData(HAND, null);
        var link = PlayerHandHolding.link(entity);
        var partner = PlayerHandHolding.partner(entity);
        if (link == null || partner == null || !partner.isAlive() || state.isPassenger || state.deathTime > 0) {
            return;
        }
        Vec3 offset = partner.getPosition(partialTick).subtract(entity.getPosition(partialTick));
        double side = offset.dot(HandHoldingMotion.left(state.bodyRot));
        double forward = offset.dot(HandHoldingMotion.forward(state.bodyRot));
        boolean left = Math.abs(side) > 0.12 ? side > 0 : link.leading() == link.leftSide();
        double scale = WardrobeClientSkin.isBaby(state.skin) ? 0.53 : 1.0;
        double shoulder = (left ? 0.31 : -0.31) * scale;
        double reachSide = side * 0.5 - shoulder;
        double reachForward = forward * 0.5;
        // Keep the arm angled down toward the other hand, also when the players turn.
        float pitch = (float) Math.atan2(-reachForward, 0.45 * scale);
        float roll = (float) Math.atan2(-reachSide, Math.hypot(0.45 * scale, reachForward));
        data.setData(HAND, new ArmPose(left, pitch, roll));
    }

    public static void apply(PlayerModel model, ${wardrobeAvatarState} state) {
        var pose = ((FabricRenderState) state).getData(HAND);
        if (pose == null) {
            return;
        }
        var arm = pose.left() ? model.leftArm : model.rightArm;
        var sleeve = pose.left() ? model.leftSleeve : model.rightSleeve;
        arm.setRotation(pose.pitch(), 0, pose.roll());
        sleeve.setRotation(pose.pitch(), 0, pose.roll());
    }

    private record ArmPose(boolean left, float pitch, float roll) {}
}
