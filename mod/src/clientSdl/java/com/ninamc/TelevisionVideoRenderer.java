package com.ninamc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class TelevisionVideoRenderer implements BlockEntityRenderer<TelevisionProgram, TelevisionVideoRenderer.State> {
    private static final TelevisionVideoPlayer PLAYER = new TelevisionVideoPlayer();

    static void register() {
        BlockEntityRendererRegistry.register(Television.PROGRAM_TYPE, context -> new TelevisionVideoRenderer());
        ClientTickEvents.END_CLIENT_TICK.register(PLAYER::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PLAYER.clear(client));
        ClientLifecycleEvents.CLIENT_STOPPING.register(PLAYER::close);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        // The screen may extend beyond the first block of a wide television.
        return true;
    }

    @Override
    public int getViewDistance() {
        return TelevisionVideoPlayer.DISTANCE + Television.MAX_WIDTH;
    }

    @Override
    public boolean shouldRender(TelevisionProgram program, Vec3 cameraPos) {
        return program.channel() != TelevisionChannel.LOGO && program.getBlockState().getValue(BlockStateProperties.LIT)
            && BlockEntityRenderer.super.shouldRender(program, cameraPos);
    }

    @Override
    public void extractRenderState(TelevisionProgram program, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(program, state, overlay);
        state.selection = null;
        if (!(program.getLevel() instanceof ClientLevel level) || !shouldRender(program, cameraPos)) {
            return;
        }
        var block = program.getBlockState();
        var screen = Television.screen(block);
        var facing = block.getValue(Television.FACING);
        Vec3 center = point(facing, screen.depth(), (screen.left() + screen.right()) / 2, (screen.top() + screen.bottom()) / 2)
            .add(Vec3.atLowerCornerOf(program.getBlockPos()));
        var offset = center.subtract(cameraPos);
        double distance = offset.lengthSqr();
        var forward = Minecraft.getInstance().gameRenderer.mainCamera().forwardVector();
        if (distance > TelevisionVideoPlayer.DISTANCE * TelevisionVideoPlayer.DISTANCE
            || offset.dot(Vec3.atLowerCornerOf(facing.getUnitVec3i())) >= 0
            || offset.x * forward.x() + offset.y * forward.y() + offset.z * forward.z() < Math.sqrt(distance) * 0.42) {
            return;
        }
        var selection = new TelevisionVideoPlayer.Selection(program.getBlockPos(), program.channel(), program.startedAt());
        PLAYER.offer(level, selection, center, distance);
        state.selection = selection;
        state.facing = facing;
        state.screen = screen;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.selection != null && PLAYER.displays(state.selection)) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TelevisionVideoPlayer.TEXTURE),
                (matrix, buffer) -> screen(buffer, matrix, state.facing, state.screen));
        }
    }

    private static void screen(VertexConsumer buffer, PoseStack.Pose matrix, Direction facing, Television.Screen screen) {
        double height = screen.top() - screen.bottom();
        double width = screen.right() - screen.left();
        double aspect = (double) TelevisionChannel.WIDTH / TelevisionChannel.HEIGHT;
        double horizontal = Math.max(0, (width - height * aspect) / 2);
        double vertical = Math.max(0, (height - width / aspect) / 2);
        double left = screen.left() + horizontal;
        double right = screen.right() - horizontal;
        double bottom = screen.bottom() + vertical;
        double top = screen.top() - vertical;
        if (horizontal > 0) {
            quad(buffer, matrix, facing, screen.depth(), screen.left(), left, bottom, top, 0xff000000);
            quad(buffer, matrix, facing, screen.depth(), right, screen.right(), bottom, top, 0xff000000);
        }
        if (vertical > 0) {
            quad(buffer, matrix, facing, screen.depth(), left, right, screen.bottom(), bottom, 0xff000000);
            quad(buffer, matrix, facing, screen.depth(), left, right, top, screen.top(), 0xff000000);
        }
        quad(buffer, matrix, facing, screen.depth(), left, right, bottom, top, 0xffffffff);
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose matrix, Direction facing, double depth,
                             double left, double right, double bottom, double top, int color) {
        vertex(buffer, matrix, facing, point(facing, depth, right, top), 0, 0, color);
        vertex(buffer, matrix, facing, point(facing, depth, right, bottom), 0, 1, color);
        vertex(buffer, matrix, facing, point(facing, depth, left, bottom), 1, 1, color);
        vertex(buffer, matrix, facing, point(facing, depth, left, top), 1, 0, color);
    }

    private static Vec3 point(Direction facing, double depth, double horizontal, double y) {
        return new Vec3(0.5, y, 0.5).relative(facing, 0.5 - depth).relative(facing.getClockWise(), horizontal - 0.5);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose matrix, Direction facing,
                               Vec3 point, float u, float v, int color) {
        buffer.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z)
            .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT)
            .setNormal(matrix, facing.getStepX(), 0, facing.getStepZ());
    }

    static final class State extends BlockEntityRenderState {
        private TelevisionVideoPlayer.Selection selection;
        private Direction facing;
        private Television.Screen screen;
    }
}
