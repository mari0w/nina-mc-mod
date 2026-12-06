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
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class BabyStrollerRenderer extends EntityRenderer<BabyStroller, BabyStrollerRenderer.State> {
    private static final int COLORS = FurnitureAppearance.Palette.values().length;
    private final ItemModelResolver models;
    private final ItemStack[] appearances = new ItemStack[FurnitureAppearance.Kind.BABY_STROLLER.styles.size() * COLORS];

    static void register() {
        EntityRendererRegistry.register(BabyStroller.TYPE, BabyStrollerRenderer::new);
    }

    private BabyStrollerRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.43F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BabyStroller stroller, State state, float partialTick) {
        super.extractRenderState(stroller, state, partialTick);
        state.yaw = Mth.rotLerp(partialTick, stroller.yRotO, stroller.getYRot());
        var palette = stroller.palette();
        int index = stroller.style() * COLORS + palette.ordinal();
        var model = appearances[index];
        if (model == null) {
            // Item components become available when the client joins a world.
            model = appearances[index] = BabyStroller.appearanceStack(stroller.style(), palette);
        }
        models.updateForNonLiving(state.model, model, ItemDisplayContext.NONE, stroller);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.translate(0, 0.5, 0);
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            state.model.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        super.submit(state, pose, collector, camera);
    }

    static final class State extends EntityRenderState {
        private final ItemStackRenderState model = new ItemStackRenderState();
        private float yaw;
    }
}
