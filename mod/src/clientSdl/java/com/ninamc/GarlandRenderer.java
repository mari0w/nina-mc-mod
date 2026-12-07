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
        state.mode = NeonGarland.mode(block);
        state.tick = anchor.getLevel() == null ? 0 : anchor.getLevel().getGameTime() + (double) partialTick;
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
        if (state.bulbs) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(Platform.id("textures/entity/garland/white.png")),
                (matrix, buffer) -> curve(buffer, matrix, span, side, 0.014, state, false));
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(Platform.id("textures/entity/garland/bulb.png")),
                (matrix, buffer) -> bulbs(buffer, matrix, span, side, state, false));
            if (state.mode != GarlandMode.OFF) {
                collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(
                    Platform.id("textures/entity/garland/bulb_halo.png")),
                    (matrix, buffer) -> bulbs(buffer, matrix, span, side, state, true));
            }
        } else {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(Platform.id("textures/entity/garland/white.png")),
                (matrix, buffer) -> curve(buffer, matrix, span, side, 0.034, state, false));
            if (state.mode != GarlandMode.OFF) {
                collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(
                    Platform.id("textures/entity/garland/halo.png")),
                    (matrix, buffer) -> curve(buffer, matrix, span, side, 0.148, state, true));
            }
        }
    }

    private static void curve(VertexConsumer buffer, PoseStack.Pose pose, GarlandSpan span, Vec3 side,
                              double radius, State state, boolean halo) {
        var vertical = UP.scale(radius);
        var cross = side.scale(radius);
        int count = span.segments();
        double length = span.start().distanceTo(span.end());
        int rainbowRepeats = Math.max(1, (int) Math.round(length / 6));
        boolean multicolor = !state.bulbs && state.multicolor();
        Vec3 start = span.start();
        int startRgb = multicolor ? rainbow(0) : state.palette.rgb;
        for (int i = 1; i <= count; i++) {
            var end = span.at((double) i / count);
            int endRgb = multicolor ? rainbow((double) i / count * rainbowRepeats) : startRgb;
            double distance = (i - 0.5) * length / count;
            double strength = state.bulbs ? 0 : strength(state.mode, state.tick, distance, i / 3);
            int light = halo || strength > 0.12 ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
            if (!halo || strength > 0.03) {
                double white = multicolor ? 0.18 : 0.46;
                int startColor = tint(startRgb, strength, halo, white);
                int endColor = tint(endRgb, strength, halo, white);
                ribbon(buffer, pose, start, end, vertical, startColor, endColor, light);
                ribbon(buffer, pose, start, end, cross, startColor, endColor, light);
            }
            start = end;
            startRgb = endRgb;
        }
    }

    private static int rainbow(double cycles) {
        var colors = NeonGarland.RAINBOW_RGB;
        double hue = cycles * colors.length;
        int index = (int) hue;
        return mix(colors[index % colors.length], colors[(index + 1) % colors.length], hue - index);
    }

    private static void bulbs(VertexConsumer buffer, PoseStack.Pose pose, GarlandSpan span, Vec3 side,
                              State state, boolean halo) {
        double radius = halo ? 0.205 : 0.082;
        var across = new Vec3(side.z, 0, -side.x).scale(radius);
        var other = side.scale(radius);
        double length = span.start().distanceTo(span.end());
        boolean multicolor = state.multicolor();
        int count = Math.max(multicolor ? 6 : 4, (int) Math.ceil(length / 0.42));
        var colors = NeonGarland.RAINBOW_RGB;
        for (int i = 1; i < count; i++) {
            int hue = (i - 1) * colors.length / Math.min(colors.length, count - 1);
            int rgb = multicolor ? colors[hue % colors.length] : state.palette.rgb;
            double strength = strength(state.mode, state.tick, length * i / count, i);
            if (halo && strength <= 0.03) {
                continue;
            }
            int color = tint(rgb, strength, halo, multicolor ? 0.12 : 0.25);
            int light = halo || strength > 0.12 ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords;
            var top = span.at((double) i / count).add(0, halo ? 0.115 : 0.01, 0);
            var bottom = top.add(0, halo ? -0.40 : -0.18, 0);
            ribbon(buffer, pose, top, bottom, across, color, color, light);
            ribbon(buffer, pose, top, bottom, other, color, color, light);
        }
    }

    private static double strength(GarlandMode mode, double tick, double distance, int group) {
        return switch (mode) {
            case STEADY -> 1;
            case TWINKLE -> 0.06 + 0.94 * wave(tick / 34 + (group % 2) * 0.5);
            case BREATH -> 0.12 + 0.88 * wave(tick / 72);
            case CHASE -> 0.08 + 0.92 * Math.pow(wave(distance / 3.0 - tick / 28), 4);
            case OFF -> 0;
        };
    }

    private static double wave(double phase) {
        return (1 + Math.cos(phase * 2 * Math.PI)) / 2;
    }

    private static int tint(int rgb, double strength, boolean halo, double white) {
        return halo ? ((int) Math.round(165 * strength) << 24) | rgb
            : 0xff000000 | mix(0x30343b, mix(rgb, 0xffffff, white), strength);
    }

    private static void ribbon(VertexConsumer buffer, PoseStack.Pose pose, Vec3 start, Vec3 end, Vec3 across,
                               int startColor, int endColor, int light) {
        var normal = end.subtract(start).cross(across).normalize();
        vertex(buffer, pose, start.subtract(across), 0, 0, startColor, light, normal);
        vertex(buffer, pose, end.subtract(across), 1, 0, endColor, light, normal);
        vertex(buffer, pose, end.add(across), 1, 1, endColor, light, normal);
        vertex(buffer, pose, start.add(across), 0, 1, startColor, light, normal);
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
        private GarlandMode mode;
        private double tick;
        private boolean bulbs;
        private FurnitureAppearance.Palette palette;

        private boolean multicolor() {
            return palette == FurnitureAppearance.Palette.ORIGINAL;
        }
    }
}
