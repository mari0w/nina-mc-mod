package com.ninamc;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

final class HospitalDoctorRenderer
    extends HumanoidMobRenderer<HospitalDoctor, HospitalDoctorRenderer.State, HumanoidModel<HospitalDoctorRenderer.State>> {
    private static final java.util.List<Identifier> TEXTURES = java.util.Arrays.stream(HospitalDoctor.Style.values())
        .map(style -> Platform.id("textures/entity/hospital/" + style.id + ".png")).toList();

    static void register() {
        EntityRendererRegistry.register(HospitalDoctor.TYPE, HospitalDoctorRenderer::new);
    }

    private HospitalDoctorRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.36F);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HospitalDoctor doctor, State state, float partialTick) {
        super.extractRenderState(doctor, state, partialTick);
        state.style = doctor.style();
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return texture(state.style);
    }

    static Identifier texture(HospitalDoctor.Style style) {
        return TEXTURES.get(style.ordinal());
    }

    static final class State extends HumanoidRenderState {
        private HospitalDoctor.Style style = HospitalDoctor.Style.CLASSIC;
    }
}
