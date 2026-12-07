package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import java.util.Map;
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

final class NurseryBedRenderer extends EntityRenderer<NurseryBed, NurseryBedRenderer.State> {
    private static final int COLORS = FurnitureAppearance.Palette.values().length;
    private final ItemModelResolver models;
    private final Map<FurnitureAppearance.Kind, ItemStack[]> stacks = new EnumMap<>(FurnitureAppearance.Kind.class);

    static void register() {
        EntityRendererRegistry.register(NurseryBed.CRIB, NurseryBedRenderer::new);
        EntityRendererRegistry.register(NurseryBed.CRADLE, NurseryBedRenderer::new);
    }

    private NurseryBedRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.48F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(NurseryBed bed, State state, float partialTick) {
        super.extractRenderState(bed, state, partialTick);
        state.yaw = bed.getYRot();
        state.angle = bed.renderedAngle(partialTick);
        var palette = bed.palette();
        var appearances = stacks.computeIfAbsent(bed.kind(), kind -> new ItemStack[kind.styles.size() * COLORS]);
        int index = bed.style() * COLORS + palette.ordinal();
        if (appearances[index] == null) {
            appearances[index] = NurseryBed.appearanceStack(bed.kind(), bed.style(), palette);
        }
        models.updateForNonLiving(state.model, appearances[index], ItemDisplayContext.NONE, bed);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            pose.translate(0, NurseryBed.ROCKER_PIVOT, 0);
            pose.rotateDegrees(Axis.ZP, state.angle);
            pose.translate(0, 0.5 - NurseryBed.ROCKER_PIVOT, 0);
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
