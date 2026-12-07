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
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class GardenSwingRenderer extends EntityRenderer<GardenSwing, GardenSwingRenderer.State> {
    private static final int COLORS = FurnitureAppearance.Palette.values().length;
    private final ItemModelResolver models;
    private final ItemStack[] frames = new ItemStack[FurnitureAppearance.Kind.GARDEN_SWING.styles.size() * COLORS];
    private final ItemStack[] seats = new ItemStack[frames.length];
    private final ItemStack[] ropes = new ItemStack[frames.length];

    static void register() {
        EntityRendererRegistry.register(GardenSwing.TYPE, GardenSwingRenderer::new);
    }

    private GardenSwingRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.6F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(GardenSwing swing, State state, float partialTick) {
        super.extractRenderState(swing, state, partialTick);
        state.yaw = swing.getYRot();
        state.angle = swing.renderedAngle(partialTick);
        state.layout = swing.layout();
        var palette = swing.palette();
        int index = swing.style() * COLORS + palette.ordinal();
        if (frames[index] == null) {
            frames[index] = GardenSwing.appearanceStack(swing.style(), palette);
            frames[index].set(DataComponents.ITEM_MODEL, Platform.id("garden_swing_frame"));
            seats[index] = GardenSwing.appearanceStack(swing.style(), palette);
            seats[index].set(DataComponents.ITEM_MODEL, Platform.id("garden_swing_seat"));
            ropes[index] = GardenSwing.appearanceStack(swing.style(), palette);
            ropes[index].set(DataComponents.ITEM_MODEL, Platform.id("garden_swing_ropes"));
        }
        models.updateForNonLiving(state.frame, frames[index], ItemDisplayContext.NONE, swing);
        models.updateForNonLiving(state.seat, seats[index], ItemDisplayContext.NONE, swing);
        models.updateForNonLiving(state.ropes, ropes[index], ItemDisplayContext.NONE, swing);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            pose.scale((float) state.layout.widthScale(), 1, 1);
            double height = state.layout.height();
            pose.pushPose();
            pose.scale(1, (float) (height / GardenSwing.BASE_PIVOT_HEIGHT), 1);
            pose.translate(0, 0.5, 0);
            state.frame.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();

            pose.translate(0, height, 0);
            pose.rotateDegrees(Axis.XP, state.angle);
            pose.pushPose();
            pose.scale(1, (float) (state.layout.ropeLength() / GardenSwing.DEFAULT_LAYOUT.ropeLength()), 1);
            pose.translate(0, 0.5 - GardenSwing.BASE_PIVOT_HEIGHT, 0);
            state.ropes.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
            pose.translate(0, 0.5 - height, 0);
            state.seat.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        super.submit(state, pose, collector, camera);
    }

    static final class State extends EntityRenderState {
        private final ItemStackRenderState frame = new ItemStackRenderState();
        private final ItemStackRenderState seat = new ItemStackRenderState();
        private final ItemStackRenderState ropes = new ItemStackRenderState();
        private GardenSwing.Layout layout;
        private float yaw;
        private float angle;
    }
}
