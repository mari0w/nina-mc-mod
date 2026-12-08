package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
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
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class HospitalTransportRenderer extends EntityRenderer<HospitalTransport, HospitalTransportRenderer.State> {
    private final ItemModelResolver models;
    private final Map<Appearance, ItemStack> appearances = new HashMap<>();

    static void register() {
        EntityRendererRegistry.register(HospitalTransport.TYPE, HospitalTransportRenderer::new);
    }

    private HospitalTransportRenderer(EntityRendererProvider.Context context) {
        super(context);
        models = context.getItemModelResolver();
        shadowRadius = 0.43F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HospitalTransport transport, State state, float partialTick) {
        super.extractRenderState(transport, state, partialTick);
        state.yaw = Mth.rotLerp(partialTick, transport.yRotO, transport.getYRot());
        state.centerHeight = switch (transport.design()) {
            case WHEELCHAIR -> transport.style() == 0 ? 0.4625F : 0.48125F;
            case STRETCHER -> 0.35625F;
            case CART, OVERBED_TABLE -> 0.451875F;
            case WALKER -> 0.4475F;
        };
        var key = new Appearance(transport.design(), transport.style(), transport.palette());
        models.updateForNonLiving(state.model, appearances.computeIfAbsent(key, ignored -> transport.appearanceStack()),
            ItemDisplayContext.NONE, transport);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.isInvisible) {
            pose.pushPose();
            pose.translate(0, state.centerHeight, 0);
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            state.model.submit(pose, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
        super.submit(state, pose, collector, camera);
    }

    private record Appearance(HospitalTransport.Design design, int style, FurnitureAppearance.Palette palette) {}

    static final class State extends EntityRenderState {
        private final ItemStackRenderState model = new ItemStackRenderState();
        private float yaw;
        private float centerHeight;
    }
}
