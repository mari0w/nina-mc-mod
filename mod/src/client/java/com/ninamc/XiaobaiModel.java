package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.MeshTransformer;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.util.Mth;

final class XiaobaiModel extends EntityModel<XiaobaiModel.State> {
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart tail;
    private final ModelPart frontLeft;
    private final ModelPart frontRight;
    private final ModelPart rearLeft;
    private final ModelPart rearRight;

    XiaobaiModel(ModelPart root) {
        super(root);
        head = root.getChild("head");
        body = root.getChild("body");
        tail = root.getChild("tail");
        frontLeft = root.getChild("front_left");
        frontRight = root.getChild("front_right");
        rearLeft = root.getChild("rear_left");
        rearRight = root.getChild("rear_right");
    }

    static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 24).addBox(-4, -4, -5, 8, 7, 10)
            .texOffs(38, 24).addBox(-4, -3, -7, 8, 6, 4), PartPose.offset(0, 16, 1));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-4, -5, -4, 8, 8, 7)
            .texOffs(44, 41).addBox(-2.5F, -6, -3, 5, 2, 5)
            .texOffs(0, 16).addBox(-2, 0, -6, 4, 3, 3), PartPose.offset(0, 14, -4));
        head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(32, 0)
            .addBox(0, -1, -2.5F, 2, 6, 5), PartPose.offsetAndRotation(3.3F, -2, 0, 0, 0, -0.13F));
        head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(46, 0)
            .addBox(-2, -1, -2.5F, 2, 6, 5), PartPose.offsetAndRotation(-3.3F, -2, 0, 0, 0, 0.13F));
        PartDefinition tail = root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(14, 43)
            .addBox(-1.5F, -2, -1, 3, 3, 4), PartPose.offsetAndRotation(0, 14, 5, 0.95F, 0, 0));
        tail.addOrReplaceChild("plume", CubeListBuilder.create().texOffs(28, 43)
            .addBox(-2, -2, -1, 4, 3, 3), PartPose.offsetAndRotation(0, -0.6F, 2.6F, 1.32F, 0, 0));
        leg(root, "front_left", 2.5F, -3.5F);
        leg(root, "front_right", -2.5F, -3.5F);
        leg(root, "rear_left", 2.5F, 4.5F);
        leg(root, "rear_right", -2.5F, 4.5F);
        return LayerDefinition.create(mesh, 64, 64).apply(MeshTransformer.scaling(0.86F));
    }

    private static void leg(PartDefinition root, String name, float x, float z) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 44)
            .addBox(-1, 0, -1.5F, 2, 5, 3), PartPose.offset(x, 19, z));
    }

    @Override
    public void setupAnim(State state) {
        super.setupAnim(state);
        if (state.resting) {
            head.x -= 0.45F;
            head.y += 6.7F;
            head.z += 2.05F;
            head.xRot = 0.09F;
            head.yRot = -0.28F;
            head.zRot = 0.16F;
            body.y += 4.85F + Mth.sin(state.ageInTicks * 0.10F) * 0.13F;
            body.z += 0.60F;
            body.yScale *= 0.85F;
            body.zScale *= 0.78F;
            frontLeft.y = frontRight.y = 21.6F;
            frontLeft.z += 1.7F;
            frontRight.z += 2.0F;
            frontLeft.xRot = -1.22F;
            frontRight.xRot = -1.01F;
            rearLeft.y = rearRight.y = 21.0F;
            rearLeft.xRot = rearRight.xRot = -1.24F;
            tail.y += 4.0F;
            tail.z -= 1.10F;
            tail.xRot = 0.25F;
            tail.yRot = 0.70F;
            return;
        }
        head.xRot = state.xRot * Mth.DEG_TO_RAD;
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        if (state.eating) {
            head.xRot = 0.94F + Mth.sin(state.ageInTicks * 0.63F) * 0.105F;
            head.yRot *= 0.45F;
            head.y += 1.70F;
        } else if (state.sniffing) {
            head.xRot = 0.65F + Mth.sin(state.ageInTicks * 0.44F) * 0.08F;
            head.y += 1.1F;
        }
        if (!state.eating && state.wagging && state.walkAnimationSpeed < 0.15F) {
            head.zRot = 0.10F + Mth.sin(state.ageInTicks * 0.13F) * 0.025F;
        }
        float step = Mth.cos(state.walkAnimationPos * 0.78F) * 1.22F * state.walkAnimationSpeed;
        frontLeft.xRot = rearRight.xRot = step;
        frontRight.xRot = rearLeft.xRot = -step;
        tail.yRot = state.wagging ? Mth.sin(state.ageInTicks * 0.82F) * 0.70F
            : Mth.sin(state.ageInTicks * 0.42F) * (0.12F + 0.25F * state.walkAnimationSpeed);
    }

    void translateToMouth(PoseStack poses) {
        root().translateAndRotate(poses);
        head.translateAndRotate(poses);
        poses.translate(0, 3.55F / 16.0F, -7.0F / 16.0F);
    }

    static final class State extends LivingEntityRenderState {
        final ItemStackRenderState mouthItem = new ItemStackRenderState();
        boolean resting;
        boolean wagging;
        boolean sniffing;
        boolean eating;
    }
}
