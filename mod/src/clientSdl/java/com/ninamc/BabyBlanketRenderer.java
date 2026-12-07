package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

final class BabyBlanketRenderer implements BlockEntityRenderer<BabyBlanket.Pile, BabyBlanketRenderer.State> {
    private static final int COLUMNS = 8;
    private static final int ROWS = 12;
    private static final double BABY_FOOT_Y = 1.501;
    private static final double DRAG_HEIGHT = BABY_FOOT_Y - .024;
    private static final Vec3[][] PILE = makePile();

    static void register() {
        BlockEntityRendererRegistry.register(BabyBlanket.TYPE, context -> new BabyBlanketRenderer());
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                helper.register(new HeldBlanket(avatar));
            }
        });
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BabyBlanket.Pile blanket, State state, float partialTick,
                                   Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(blanket, state, overlay);
        state.rotation = blanket.getBlockState().getValue(BabyBlanket.FACING).toYRot();
    }

    @Override
    public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        poses.pushPose();
        poses.translate(.5, 0, .5);
        poses.rotateDegrees(Axis.YP, state.rotation);
        cloth(poses, collector, PILE, state.lightCoords);
        poses.popPose();
    }

    private static Vec3[][] makePile() {
        Vec3[][] points = new Vec3[ROWS + 1][COLUMNS + 1];
        for (int row = 0; row <= ROWS; row++) {
            double v = (double) row / ROWS;
            for (int column = 0; column <= COLUMNS; column++) {
                double u = (double) column / COLUMNS;
                double edge = Math.abs(u - .5) * 2;
                double width = .88 - .13 * Math.pow(Math.abs(v - .5) * 2, 4);
                double x = (u - .5) * width + .028 * Math.sin(v * 5);
                double z = (v - .5) * (.91 - .09 * Math.pow(edge, 5)) + .025 * Math.cos(u * 6 + v * 7);
                double crease = .046 * Math.pow((1 + Math.cos(u * 13 + v * 4)) / 2, 3);
                double foldedCorner = .074 * Math.pow(1 - v, 4) * Math.pow(u, 3);
                double y = .022 + crease * Math.sin(Math.PI * v) + foldedCorner + .012 * Math.cos(edge * 8);
                points[row][column] = new Vec3(x, y, z);
            }
        }
        return points;
    }

    private static Vec3[][] drape(Vec3 hand, HumanoidArm arm, AvatarRenderState state) {
        Vec3[][] points = new Vec3[ROWS + 1][COLUMNS + 1];
        double outside = arm == HumanoidArm.RIGHT ? -1 : 1;
        double sway = Math.sin(state.walkAnimationPos * .65) * Math.min(.15, state.walkAnimationSpeed * .22);
        for (int row = 0; row <= ROWS; row++) {
            double v = (double) row / ROWS;
            double width = .12 + 1.40 * Math.sin(v * Math.PI * .50);
            double height = hand.y + (DRAG_HEIGHT - hand.y) * Math.min(1, v / .68);
            for (int column = 0; column <= COLUMNS; column++) {
                double u = (double) column / COLUMNS;
                double across = u - .5;
                double fold = Math.sin(u * 12 + v * 3) * Math.sin(v * Math.PI);
                double x = hand.x + outside * (width * across + v * (.86 + sway));
                double y = Math.min(DRAG_HEIGHT, height - .032 * fold - .036 * v * Math.abs(across));
                double z = hand.z - .29 * Math.sin(Math.PI * v) + v * v * (.28 + sway)
                    + width * across * .22 + .045 * fold;
                points[row][column] = new Vec3(x, y, z);
            }
        }
        return points;
    }

    private static void cloth(PoseStack poses, SubmitNodeCollector collector, Vec3[][] points, int light) {
        collector.submitCustomGeometry(poses, RenderTypes.entityCutout(Platform.id("textures/block/baby_blanket.png")),
            (pose, buffer) -> mesh(points, pose, buffer, light));
        collector.submitCustomGeometry(poses, RenderTypes.entityTranslucentEmissive(
            Platform.id("textures/entity/baby_blanket_stars.png")),
            (pose, buffer) -> mesh(points, pose, buffer, LightCoordsUtil.FULL_BRIGHT));
    }

    private static void mesh(Vec3[][] points, PoseStack.Pose pose, VertexConsumer buffer, int light) {
        for (int row = 0; row < ROWS; row++) {
            float v0 = (float) row / ROWS;
            float v1 = (float) (row + 1) / ROWS;
            for (int col = 0; col < COLUMNS; col++) {
                float u0 = (float) col / COLUMNS;
                float u1 = (float) (col + 1) / COLUMNS;
                Vec3 upperLeft = points[row][col];
                Vec3 upperRight = points[row][col + 1];
                Vec3 lowerLeft = points[row + 1][col];
                Vec3 lowerRight = points[row + 1][col + 1];
                Vec3 normal = lowerLeft.subtract(upperLeft).cross(upperRight.subtract(upperLeft)).normalize();
                vertex(pose, buffer, upperLeft, u0, v0, light, normal);
                vertex(pose, buffer, lowerLeft, u0, v1, light, normal);
                vertex(pose, buffer, lowerRight, u1, v1, light, normal);
                vertex(pose, buffer, upperRight, u1, v0, light, normal);
            }
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 pos, float u, float v,
                               int light, Vec3 normal) {
        buffer.addVertex(pose, (float) pos.x, (float) pos.y, (float) pos.z).setColor(0xffffffff)
            .setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
            .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    static final class State extends BlockEntityRenderState {
        private float rotation;
    }

    private static final class HeldBlanket extends RenderLayer<AvatarRenderState, PlayerModel> {
        HeldBlanket(AvatarRenderer<?> avatar) {
            super(avatar);
        }

        @Override
        public void submit(PoseStack poses, SubmitNodeCollector collector, int light, AvatarRenderState state,
                           float headYaw, float headPitch) {
            if (state.isInvisible || !WardrobeClientSkin.isBaby(state.skin)) {
                return;
            }
            if (state.rightHandItemStack.is(BabyBlanket.ITEM)) {
                drawHand(poses, collector, light, state, HumanoidArm.RIGHT);
            }
            if (state.leftHandItemStack.is(BabyBlanket.ITEM)) {
                drawHand(poses, collector, light, state, HumanoidArm.LEFT);
            }
        }

        private void drawHand(PoseStack poses, SubmitNodeCollector collector, int light,
                              AvatarRenderState state, HumanoidArm arm) {
            var handPose = new PoseStack();
            getParentModel().translateToHand(state, arm, handPose);
            var grip = handPose.last().pose().transformPosition(0, .54f, -.035f, new org.joml.Vector3f());
            if (state.isPassenger || (state.pose != Pose.STANDING && state.pose != Pose.CROUCHING)) {
                // In a vehicle or sideways pose, keep the cloth folded close to the hand.
                poses.pushPose();
                getParentModel().translateToHand(state, arm, poses);
                poses.translate(0, .63, -.09);
                poses.scale(.34f, .34f, .34f);
                cloth(poses, collector, PILE, light);
                poses.popPose();
                return;
            }
            cloth(poses, collector, drape(new Vec3(grip.x, grip.y, grip.z), arm, state), light);
        }
    }
}
