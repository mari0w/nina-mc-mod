package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class XrayViewerClient implements BlockEntityRenderer<XrayViewer.FilmHolder, XrayViewerClient.State> {
    private final ItemModelResolver models;

    private XrayViewerClient(BlockEntityRendererProvider.Context context) {
        models = context.itemModelResolver();
    }

    static void register() {
        BlockEntityRendererRegistry.register(XrayViewer.TYPE, XrayViewerClient::new);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public int getViewDistance() {
        return 16;
    }

    @Override
    public void extractRenderState(XrayViewer.FilmHolder viewer, State state, float delta, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(viewer, state, overlay);
        var block = viewer.getBlockState();
        state.facing = block.getValue(BlockStateProperties.HORIZONTAL_FACING);
        state.film.clear();
        if (block.getValue(BlockStateProperties.LIT) && !viewer.film().isEmpty()) {
            models.updateForTopItem(state.film, viewer.film(), ItemDisplayContext.NONE, viewer.getLevel(), null, 0);
        }
    }

    @Override
    public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.film.isEmpty()) {
            return;
        }
        poses.pushPose();
        poses.translate(0.5, 0.5, 0.5);
        poses.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
        poses.translate(0, 0, .252);
        poses.scale(.58F, .58F, .58F);
        state.film.submit(poses, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
        poses.popPose();
    }

    static final class State extends BlockEntityRenderState {
        private final ItemStackRenderState film = new ItemStackRenderState();
        private Direction facing;
    }
}
