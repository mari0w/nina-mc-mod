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

final class OfficeChairRenderer extends EntityRenderer<OfficeChair, OfficeChairRenderer.State> {
    private static final int COLORS = FurnitureAppearance.Palette.values().length;
    private final ItemModelResolver models;
    private final ItemStack[] seats = new ItemStack[FurnitureAppearance.Kind.OFFICE_CHAIR.styles.size() * COLORS];
    private ItemStack base;

    static void register() {
        EntityRendererRegistry.register(OfficeChair.TYPE, OfficeChairRenderer::new);
    }

    private OfficeChairRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.35F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(OfficeChair chair, State state, float tick) {
        super.extractRenderState(chair, state, tick);
        state.yaw = chair.getYRot();
        state.swivel = chair.renderedAngle(tick);
        if (base == null) {
            base = OfficeChair.appearanceStack(0, FurnitureAppearance.Palette.ORIGINAL);
            base.set(DataComponents.ITEM_MODEL, Platform.id("office_chair_base"));
        }
        var palette = chair.palette();
        int index = chair.style() * COLORS + palette.ordinal();
        if (seats[index] == null) {
            var item = OfficeChair.appearanceStack(chair.style(), palette);
            item.set(DataComponents.ITEM_MODEL, Platform.id("office_chair_seat"));
            seats[index] = item;
        }
        models.updateForNonLiving(state.base, base, ItemDisplayContext.NONE, chair);
        models.updateForNonLiving(state.seat, seats[index], ItemDisplayContext.NONE, chair);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.translate(0, 0.5, 0);
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            state.base.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.rotateDegrees(Axis.YP, -state.swivel);
            state.seat.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        super.submit(state, pose, collector, camera);
    }

    static final class State extends EntityRenderState {
        private final ItemStackRenderState base = new ItemStackRenderState();
        private final ItemStackRenderState seat = new ItemStackRenderState();
        private float yaw;
        private float swivel;
    }
}
