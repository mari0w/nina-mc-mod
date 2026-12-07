package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class RockingChairRenderer extends EntityRenderer<RockingChair, RockingChairRenderer.State> {
    private static final int COLORS = FurnitureAppearance.Palette.values().length;
    private final ItemModelResolver models;
    private final ItemStack[] stacks = new ItemStack[FurnitureAppearance.Kind.ROCKING_CHAIR.styles.size() * COLORS];

    static void register() {
        EntityRendererRegistry.register(RockingChair.TYPE, RockingChairRenderer::new);
    }

    private RockingChairRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.35F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(RockingChair chair, State state, float partialTick) {
        super.extractRenderState(chair, state, partialTick);
        state.yaw = chair.getYRot();
        state.angle = chair.renderedAngle(partialTick);
        var palette = chair.palette();
        int index = chair.style() * COLORS + palette.ordinal();
        if (stacks[index] == null) {
            stacks[index] = RockingChair.appearanceStack(chair.style(), palette);
        }
        models.updateForNonLiving(state.model, stacks[index], ItemDisplayContext.NONE, chair);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            pose.translate(0, RockingChair.PIVOT, 0);
            pose.rotateDegrees(Axis.XP, state.angle);
            pose.translate(0, 0.5 - RockingChair.PIVOT, 0);
            state.model.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        super.submit(state, pose, collector, camera);
    }

    static final class State extends EntityRenderState {
        private final ItemStackRenderState model = new ItemStackRenderState();
        private float yaw;
        private float angle;
    }
}
