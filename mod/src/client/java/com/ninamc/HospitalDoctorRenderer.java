package com.ninamc;

import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Pose;

final class HospitalDoctorRenderer
    extends HumanoidMobRenderer<HospitalDoctor, HospitalDoctorRenderer.State, HumanoidModel<HospitalDoctorRenderer.State>> {
    private static final List<List<Identifier>> TEXTURES = FurnitureAppearance.Kind.HOSPITAL_DOCTOR.styles.stream()
        .map(style -> Arrays.stream(FurnitureAppearance.Palette.values()).map(color -> Platform.id(
            "textures/entity/hospital/" + style + (color == FurnitureAppearance.Palette.ORIGINAL ? "" : "/" + color.id)
                + ".png")).toList()).toList();

    static void register() {
        EntityRendererRegistry.register(HospitalDoctor.TYPE, HospitalDoctorRenderer::new);
    }

    private HospitalDoctorRenderer(EntityRendererProvider.Context context) {
        super(context, new DoctorModel(context.bakeLayer(ModelLayers.PLAYER)), 0.36F);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(HospitalDoctor doctor, State state, float partialTick) {
        super.extractRenderState(doctor, state, partialTick);
        state.style = doctor.style();
        state.palette = doctor.palette();
        state.celebrationAge = doctor.celebrationAge(partialTick);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return TEXTURES.get(state.style).get(state.palette.ordinal());
    }

    static State preview(int style, FurnitureAppearance.Palette color) {
        var state = new State();
        state.entityType = HospitalDoctor.TYPE;
        state.pose = Pose.STANDING;
        state.scale = 1;
        state.ageScale = 1;
        state.boundingBoxWidth = 0.6f;
        state.boundingBoxHeight = 1.86f;
        state.bodyRot = 164;
        state.style = style;
        state.palette = color;
        return state;
    }

    static final class State extends HumanoidRenderState {
        private int style;
        private FurnitureAppearance.Palette palette = FurnitureAppearance.Palette.ORIGINAL;
        private float celebrationAge = HospitalDoctor.CELEBRATION_TICKS;
    }

    private static final class DoctorModel extends HumanoidModel<State> {
        private DoctorModel(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            float age = state.celebrationAge;
            if (age >= HospitalDoctor.CELEBRATION_TICKS) {
                return;
            }
            float blend = Math.min(1, Math.min(age / 5, (HospitalDoctor.CELEBRATION_TICKS - age) / 7));
            float sway = (float) Math.sin(age * 0.34f);
            root().yRot += 0.32f * sway * blend;
            root().zRot += 0.09f * sway * blend;
            root().y -= (1 - (float) Math.cos(age * 0.68f)) * 1.1f * blend;
            head.zRot -= 0.12f * sway * blend;
            rightArm.xRot -= (2f + 0.32f * sway) * blend;
            leftArm.xRot -= (2f - 0.32f * sway) * blend;
            rightArm.zRot += 0.3f * blend;
            leftArm.zRot -= 0.3f * blend;
        }
    }
}
