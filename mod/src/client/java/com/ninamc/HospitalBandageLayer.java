package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;

public final class HospitalBandageLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier HEAD_WRAP = Platform.id("textures/entity/hospital/head_wrap.png");
    private static final ModelPart STRIP = headWrap();
    private final PlayerModel wide;
    private final PlayerModel slim;

    public HospitalBandageLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent,
                                EntityRendererProvider.Context context) {
        super(parent);
        wide = new WrapModel(context.bakeLayer(ModelLayers.PLAYER), false);
        slim = new WrapModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void submit(PoseStack poses, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float headYaw, float headPitch) {
        if (!HospitalClient.bandaged(state) || state.isInvisible || state.isSpectator) {
            return;
        }
        boolean slender = state.skin.model() == PlayerModelType.SLIM;
        var overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
        collector.submitModel(slender ? slim : wide, state, poses,
            RenderTypes.entityCutout(HospitalClient.bandageTexture(slender)), light, overlay, state.outlineColor);
        poses.pushPose();
        getParentModel().root().translateAndRotate(poses);
        getParentModel().head.translateAndRotate(poses);
        collector.submitModelPart(STRIP, poses, RenderTypes.entityCutout(HEAD_WRAP), light, overlay, null, state.outlineColor);
        poses.popPose();
    }

    private static ModelPart headWrap() {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("wrap", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-4.14F, -6.70F, -4.14F, 8.28F, 1.08F, 8.28F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 36, 16).bakeRoot().getChild("wrap");
    }

    private static final class WrapModel extends PlayerModel {
        private WrapModel(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(AvatarRenderState state) {
            super.setupAnim(state);
            HospitalClient.hideClothes(this, false);
            head.skipDraw = true;
            hat.skipDraw = true;
        }
    }
}
