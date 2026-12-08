package com.ninamc;

import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

final class TownNpcRenderer extends HumanoidMobRenderer<TownNpc, TownNpcRenderer.State, HumanoidModel<TownNpcRenderer.State>> {
    private static final List<Identifier> TEXTURES = Arrays.stream(TownOutfit.values())
        .map(outfit -> Platform.id("textures/entity/town/" + outfit.textureName() + ".png")).toList();

    static void register() {
        EntityRendererRegistry.register(TownNpc.TYPE, TownNpcRenderer::new);
    }

    private TownNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), .34F);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TownNpc actor, State state, float partialTick) {
        super.extractRenderState(actor, state, partialTick);
        state.look = actor.lookVariant();
        state.isPassenger = actor.seated();
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return TEXTURES.get(state.look >= 0 && state.look < TEXTURES.size() ? state.look : TownOutfit.STREET_COAT.ordinal());
    }

    static final class State extends HumanoidRenderState {
        private int look;
    }
}
