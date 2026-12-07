package com.ninamc;

import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

final class NightmareGuardRenderer
    extends HumanoidMobRenderer<NightmareGuard, NightmareGuardRenderer.State, HumanoidModel<NightmareGuardRenderer.State>> {
    private static final List<Identifier> TEXTURES = List.of(
        Platform.id("textures/entity/nightmare/ruby.png"),
        Platform.id("textures/entity/nightmare/amber.png"),
        Platform.id("textures/entity/nightmare/azure.png"));

    static void register() {
        EntityRendererRegistry.register(NightmareGuard.TYPE, NightmareGuardRenderer::new);
    }

    private NightmareGuardRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.42F);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(NightmareGuard guard, State state, float tickDelta) {
        super.extractRenderState(guard, state, tickDelta);
        state.style = guard.style();
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return TEXTURES.get(state.style);
    }

    static final class State extends HumanoidRenderState {
        private int style;
    }
}
