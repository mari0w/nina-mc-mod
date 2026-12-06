package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

final class GarlandRenderer implements BlockEntityRenderer<GarlandEndpoint, GarlandRenderer.State> {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    static void register() {
        BlockEntityRendererRegistry.register(NeonGarland.ENDPOINT_TYPE, context -> new GarlandRenderer());
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        // The curve can be visible even if the block entity at its first endpoint is outside the frustum.
        return true;
    }

    @Override
    public void extractRenderState(GarlandEndpoint anchor, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(anchor, state, overlay);
        var block = anchor.getBlockState();
        var span = block.getValue(NeonGarland.PRIMARY) ? anchor.span() : null;
        state.span = span == null ? null : new GarlandSpan(span.start().subtract(Vec3.atLowerCornerOf(anchor.getBlockPos())),
            span.end().subtract(Vec3.atLowerCornerOf(anchor.getBlockPos())));
        state.lit = block.getValue(NeonGarland.LIT);
        state.bulbs = block.getValue(FurnitureAppearance.Kind.NEON_GARLAND.style) == 1;
        state.palette = block.getValue(FurnitureAppearance.COLOR);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var span = state.span;
        if (span == null) {
            return;
        }
        var side = span.end().subtract(span.start()).cross(UP).normalize();
        int rgb = state.palette == FurnitureAppearance.Palette.ORIGINAL ? NeonGarland.NEON_RGB : state.palette.rgb;
        int light = state.lit && !state.bulbs ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
        int cord = state.lit && !state.bulbs ? 0xff000000 | mix(rgb, 0xffffff, 0.42) : 0xff33363e;
        double radius = state.bulbs ? 0.013 : 0.031;
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(Platform.id("textures/entity/garland/white.png")),
            (matrix, buffer) -> curve(buffer, matrix, span, side, radius, cord, light));
        if (state.bulbs) {
            var palette = state.palette;
            boolean lit = state.lit;
            int bulbLight = lit ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(Platform.id("textures/entity/garland/bulb.png")),
                (matrix, buffer) -> bulbs(buffer, matrix, span, side, palette, lit, bulbLight));
        } else if (state.lit) {
            int bloom = 0x88000000 | rgb;
            collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(Platform.id("textures/entity/garland/halo.png")),
                (matrix, buffer) -> curve(buffer, matrix, span, side, 0.118, bloom, LightCoordsUtil.FULL_BRIGHT));
        }
    }

    private static void curve(VertexConsumer buffer, PoseStack.Pose pose, GarlandSpan span, Vec3 side,
                              double radius, int color, int light) {
        var vertical = UP.scale(radius);
        var cross = side.scale(radius);
        int count = span.segments();
        Vec3 start = span.start();
        for (int i = 1; i <= count; i++) {
            var end = span.at((double) i / count);
            ribbon(buffer, pose, start, end, vertical, color, light);
            ribbon(buffer, pose, start, end, cross, color, light);
            start = end;
        }
    }

    private static void bulbs(VertexConsumer buffer, PoseStack.Pose pose, GarlandSpan span, Vec3 side,
                              FurnitureAppearance.Palette palette, boolean lit, int light) {
        var across = new Vec3(side.z, 0, -side.x).scale(0.082);
        var other = side.scale(0.082);
        int count = Math.max(3, (int) Math.ceil(span.start().distanceTo(span.end()) / 0.85));
        for (int i = 1; i < count; i++) {
            int rgb = palette == FurnitureAppearance.Palette.ORIGINAL
                ? NeonGarland.BULB_RGB[(i - 1) % NeonGarland.BULB_RGB.length] : palette.rgb;
            int color = 0xff000000 | (lit ? mix(rgb, 0xffffff, 0.14) : mix(rgb, 0x22252c, 0.70));
            var top = span.at((double) i / count).add(0, 0.01, 0);
            var bottom = top.add(0, -0.18, 0);
            ribbon(buffer, pose, top, bottom, across, color, light);
            ribbon(buffer, pose, top, bottom, other, color, light);
        }
    }

    private static void ribbon(VertexConsumer buffer, PoseStack.Pose pose, Vec3 start, Vec3 end, Vec3 across,
                               int color, int light) {
        var normal = end.subtract(start).cross(across).normalize();
        vertex(buffer, pose, start.subtract(across), 0, 0, color, light, normal);
        vertex(buffer, pose, end.subtract(across), 1, 0, color, light, normal);
        vertex(buffer, pose, end.add(across), 1, 1, color, light, normal);
        vertex(buffer, pose, start.add(across), 0, 1, color, light, normal);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 point, float u, float v,
                               int color, int light, Vec3 normal) {
        buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
            .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
            .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    private static int mix(int first, int second, double ratio) {
        int rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = first >> shift & 255;
            int b = second >> shift & 255;
            rgb |= (int) Math.round(a + (b - a) * ratio) << shift;
        }
        return rgb;
    }

    static final class State extends BlockEntityRenderState {
        private GarlandSpan span;
        private boolean lit;
        private boolean bulbs;
        private FurnitureAppearance.Palette palette;
    }
}
