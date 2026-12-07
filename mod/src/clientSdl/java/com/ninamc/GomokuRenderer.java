package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

final class GomokuRenderer implements BlockEntityRenderer<GomokuBoard, GomokuRenderer.State> {
    private static final Identifier STONE = Platform.id("textures/block/furniture/gomoku_table/stone.png");

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public int getViewDistance() {
        return 24;
    }

    @Override
    public boolean shouldRender(GomokuBoard board, Vec3 camera) {
        return board.game.moves > 0 && BlockEntityRenderer.super.shouldRender(board, camera);
    }

    @Override
    public void extractRenderState(GomokuBoard board, State state, float tick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(board, state, overlay);
        state.cells = board.game.cells.clone();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var cells = state.cells;
        int light = state.lightCoords;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(STONE), (matrix, vertices) -> {
            for (int i = 0; i < cells.length; i++) {
                if (cells[i] != 0) {
                    float x = GomokuTable.INSET + (i % GomokuGame.SIZE) * GomokuTable.SPACING;
                    float z = GomokuTable.INSET + (i / GomokuGame.SIZE) * GomokuTable.SPACING;
                    stone(vertices, matrix, x, z, cells[i] == GomokuGame.BLACK ? 0xff343641 : 0xfffbf4e7, light);
                }
            }
        });
    }

    private static void stone(VertexConsumer vertices, PoseStack.Pose pose, float x, float z, int color, int light) {
        float radius = GomokuTable.SPACING * 0.46F;
        vertex(vertices, pose, x - radius, z - radius, 0, 0, color, light);
        vertex(vertices, pose, x - radius, z + radius, 0, 1, color, light);
        vertex(vertices, pose, x + radius, z + radius, 1, 1, color, light);
        vertex(vertices, pose, x + radius, z - radius, 1, 0, color, light);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float z, float u, float v,
                               int color, int light) {
        vertices.addVertex(pose, x, GomokuTable.TOP + 0.006F, z).setColor(color).setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }

    static final class State extends BlockEntityRenderState {
        private byte[] cells;
    }
}
