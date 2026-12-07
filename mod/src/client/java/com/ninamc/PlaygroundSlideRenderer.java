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

final class PlaygroundSlideRenderer extends EntityRenderer<PlaygroundSlide, PlaygroundSlideRenderer.State> {
    private static final int COLORS = FurnitureAppearance.Palette.values().length;
    private final ItemModelResolver models;
    private final ItemStack[] stacks = new ItemStack[FurnitureAppearance.Kind.PLAYGROUND_SLIDE.styles.size() * COLORS];

    static void register() {
        EntityRendererRegistry.register(PlaygroundSlide.TYPE, PlaygroundSlideRenderer::new);
    }

    private PlaygroundSlideRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PlaygroundSlide slide, State state, float partialTick) {
        super.extractRenderState(slide, state, partialTick);
        state.yaw = slide.getYRot();
        state.path = slide.path();
        var palette = slide.palette();
        int index = slide.style() * COLORS + palette.ordinal();
        if (stacks[index] == null) {
            stacks[index] = PlaygroundSlide.appearanceStack(slide.style(), palette);
        }
        models.updateForNonLiving(state.model, stacks[index], ItemDisplayContext.NONE, slide);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            pose.scale(1, (float) state.path.heightScale, (float) state.path.depthScale);
            pose.translate(0, 0.5, 0);
            state.model.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        super.submit(state, pose, collector, camera);
    }

    static final class State extends EntityRenderState {
        private final ItemStackRenderState model = new ItemStackRenderState();
        private float yaw;
        private SlidePath path;
    }
}
