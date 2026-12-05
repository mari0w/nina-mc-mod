package com.ninamc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

final class LightLevelsHud {
    private static final int RADIUS = 10;
    private static final int REFRESH_TICKS = 4;
    private static final int GREEN = 0xff91f7a1;
    private static final String[] DIGITS = {
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15"
    };
    private ClientLevel level;
    private BlockPos origin;
    private int remainingTicks;
    private List<Sample> samples = List.of();

    void tick(Minecraft client) {
        ClientLevel world = client.level;
        var player = client.player;
        if (!NinaMod.settings().lightLevelsEnabled() || world == null || player == null) {
            level = null;
            origin = null;
            samples = List.of();
            return;
        }
        BlockPos position = player.blockPosition();
        if (world != level || !position.equals(origin) || --remainingTicks <= 0) {
            samples = collect(world, position);
            level = world;
            origin = position;
            remainingTicks = REFRESH_TICKS;
        }
    }

    void render(${hudGraphics} graphics) {
        Minecraft client = Minecraft.getInstance();
        if (samples.isEmpty() || level != client.level || ClientPlatform.screen(client) != null
            || !NinaMod.settings().lightLevelsEnabled()) {
            return;
        }
        var renderer = client.gameRenderer;
        var camera = renderer.${mainCamera}();
        Vec3 eye = camera.${cameraPosition}();
        var forward = camera.${cameraForward}();
        for (Sample sample : samples) {
            Vec3 point = sample.position();
            double depth = (point.x - eye.x) * forward.x() + (point.y - eye.y) * forward.y()
                + (point.z - eye.z) * forward.z();
            if (depth < 0.65) {
                continue;
            }
            Vec3 screen = renderer.projectPointToScreen(point);
            if (Math.abs(screen.x) >= 0.98 || Math.abs(screen.y) >= 0.98
                || level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    CollisionContext.empty())).getType() != HitResult.Type.MISS) {
                continue;
            }

            float x = (float) ((screen.x + 1) * graphics.guiWidth() / 2);
            float y = (float) ((1 - screen.y) * graphics.guiHeight() / 2);
            float scale = (float) Math.clamp(4.0 / depth, 0.42, 0.88);
            String number = DIGITS[sample.brightness()];
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(x - client.font.width(number) * scale / 2f, y - client.font.lineHeight * scale / 2f)
                .scale(scale);
            graphics.${hudText}(client.font, number, 0, 0, GREEN, true);
            pose.popMatrix();
        }
    }

    private static List<Sample> collect(ClientLevel level, BlockPos origin) {
        var lights = level.getChunkSource().getLightEngine().getLayerListener(LightLayer.BLOCK);
        var samples = new ArrayList<Sample>();
        var floor = new BlockPos.MutableBlockPos();
        var space = new BlockPos.MutableBlockPos();
        int firstY = Math.max(level.getMinY(), origin.getY() - 4);
        int lastY = Math.min(level.getMaxY() - 1, origin.getY() + 2);
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                if (dx * dx + dz * dz > RADIUS * RADIUS || !level.isLoaded(floor.set(x, firstY, z))) {
                    continue;
                }
                for (int y = firstY; y <= lastY; y++) {
                    floor.set(x, y, z);
                    var block = level.getBlockState(floor);
                    if (block.isAir() || !block.getFluidState().isEmpty()) {
                        continue;
                    }
                    double top = block.getCollisionShape(level, floor).max(Direction.Axis.Y, 0.5, 0.5);
                    if (top <= 0 || top > 1) {
                        continue;
                    }
                    space.set(x, y + 1, z);
                    var above = level.getBlockState(space);
                    if (above.getFluidState().isEmpty() && above.getCollisionShape(level, space).isEmpty()) {
                        var point = new Vec3(x + 0.5, y + top + 0.035, z + 0.5);
                        samples.add(new Sample(point, blockLight(lights, BlockPos.containing(point))));
                    }
                }
            }
        }
        return List.copyOf(samples);
    }

    private static int blockLight(LayerLightEventListener lights, BlockPos position) {
        var section = lights.getDataLayerData(SectionPos.of(position));
        return section == null ? 0 : section.get(SectionPos.sectionRelative(position.getX()),
            SectionPos.sectionRelative(position.getY()), SectionPos.sectionRelative(position.getZ()));
    }

    private record Sample(Vec3 position, int brightness) {
    }
}
