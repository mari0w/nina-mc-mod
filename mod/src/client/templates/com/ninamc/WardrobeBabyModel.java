package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.${wardrobeAvatarState};
import net.minecraft.world.entity.Entity;

public final class WardrobeBabyModel {
    static final float TOP_TUFT_HEIGHT = 1.5f;
    private static final float SCALE = 0.53f;
    private static final float HEAD_WIDTH = 2.00f;
    private static final float HEAD_HEIGHT = 2.05f;
    private static final float HEAD_DEPTH = 1.90f;
    private static final float TORSO_LENGTH = 0.75f;
    private static final float ARM_LENGTH = 0.72f;
    private static final float LEG_LENGTH = 0.68f;
    private static final float LEG_GIRTH = 1.22f;
    private static final float LIMB_LENGTH = 12.0f;
    private static final float HIP_DROP = LIMB_LENGTH * (1 - LEG_LENGTH);
    private static final float SHOULDER_DROP = HIP_DROP + LIMB_LENGTH * (1 - TORSO_LENGTH);
    // The renderer translates the flipped model by 1.501 blocks. Cancel the hip
    // height change in riding poses so the pelvis still rests on the seat.
    private static final float VANILLA_HIP_HEIGHT = 1.501f - LIMB_LENGTH / 16.0f;
    private static final float HIP_HEIGHT_LOSS = VANILLA_HIP_HEIGHT
        - SCALE * (VANILLA_HIP_HEIGHT - HIP_DROP / 16.0f);
    private static final float VEHICLE_SEAT_OFFSET = 0.15f - SCALE * HIP_DROP / 16.0f;
    private static final RenderStateDataKey<Boolean> FURNITURE_SEAT = RenderStateDataKey.create();
    private static final RenderStateDataKey<Boolean> NURSERY_REST = RenderStateDataKey.create();

    private WardrobeBabyModel() {
    }

    public static void extractSeat(Entity player, ${wardrobeAvatarState} state) {
        var vehicle = player.getVehicle();
        boolean furniture = vehicle instanceof DiningSeat || vehicle instanceof ToiletSeat || vehicle instanceof GardenSwing
            || vehicle instanceof RockingChair || vehicle instanceof PlaygroundSlide || vehicle instanceof OfficeChair;
        var data = (FabricRenderState) state;
        data.setData(FURNITURE_SEAT, furniture ? Boolean.TRUE : null);
        data.setData(NURSERY_REST, vehicle instanceof NurseryBed ? Boolean.TRUE : null);
    }

    public static void scale(PoseStack poses, ${wardrobeAvatarState} state) {
        if (state.isPassenger) {
            boolean furniture = Boolean.TRUE.equals(((FabricRenderState) state).getData(FURNITURE_SEAT));
            poses.translate(0, furniture ? -HIP_HEIGHT_LOSS : VEHICLE_SEAT_OFFSET, 0);
        }
        poses.scale(SCALE, SCALE, SCALE);
    }

    public static void apply(HumanoidModel<?> model, ${wardrobeAvatarState} state) {
        model.head.y += SHOULDER_DROP;
        model.head.xScale *= HEAD_WIDTH;
        model.head.yScale *= HEAD_HEIGHT;
        model.head.zScale *= HEAD_DEPTH;
        if (Boolean.TRUE.equals(((FabricRenderState) state).getData(NURSERY_REST))) {
            // Raise the back of the larger head off the mattress in the face-up pose.
            model.head.z -= 3.3f;
        }

        model.body.y += SHOULDER_DROP;
        model.body.yScale *= TORSO_LENGTH;
        model.body.zScale *= 1.16f;

        shapeArm(model.leftArm);
        shapeArm(model.rightArm);
        shapeLeg(model.leftLeg, 0.58f);
        shapeLeg(model.rightLeg, -0.58f);
    }

    private static void shapeArm(ModelPart arm) {
        arm.y += SHOULDER_DROP - 2.0f * (1 - ARM_LENGTH);
        arm.yScale *= ARM_LENGTH;
        arm.zScale *= 1.1f;
    }

    private static void shapeLeg(ModelPart leg, float spacing) {
        leg.x += spacing;
        leg.y += HIP_DROP;
        leg.xScale *= LEG_GIRTH;
        leg.yScale *= LEG_LENGTH;
        leg.zScale *= LEG_GIRTH;
    }
}
