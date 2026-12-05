package com.ninamc;

import com.ninamc.core.MinimapGrid;
import com.ninamc.core.MinimapIcon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.${identifier};

final class MinimapHud {
    static final ${identifier} TERRAIN_TEXTURE = Platform.id("minimap/terrain");
    private static final ${identifier} LOCAL_ARROW = Platform.id("textures/gui/minimap_pointer.png");
    private static final ${identifier} ENTITY_DOT = Platform.id("textures/gui/minimap_dot.png");
    private static final int MAP_SIZE = MinimapGrid.DISPLAY_WIDTH;
    private static final int EDGE_MARGIN = 7;
    private static final float TEXT_SCALE = 0.68f;
    private static final float COORDINATE_SCALE = 0.63f;
    private static final float NAME_SCALE = 0.52f;
    private static final int MAX_NAME_WIDTH = 32;
    private static final int ICON_SIZE = MinimapIcon.DISPLAY_SIZE;
    private static final int ARROW_SIZE = 6;
    private static final int PANEL = 0xc017212b;
    private static final int WHITE = 0xfff4f7fb;
    private static final int PLAYER_ACCENT = 0xffd9e9f3;
    private static final int AXIS_X = 0xfff1ad9e;
    private static final int AXIS_Y = 0xffb9db9c;
    private static final int AXIS_Z = 0xff9fd0ee;
    private static final int COORDINATE_GAP = 5;

    private final ClientMinimap minimap;

    MinimapHud(ClientMinimap minimap) {
        this.minimap = minimap;
    }

    void render(${hudGraphics} graphics) {
        Minecraft client = Minecraft.getInstance();
        var map = minimap.view();
        var player = client.player;
        if (map == null || player == null || map.level() != client.level || ClientPlatform.screen(client) != null
            || !NinaMod.settings().minimapEnabled()) {
            return;
        }

        int right = graphics.guiWidth() - EDGE_MARGIN;
        int terrainX = right - MAP_SIZE;
        int terrainY = player.getActiveEffects().isEmpty() ? EDGE_MARGIN : 56;
        graphics.blit(RenderPipelines.GUI_TEXTURED, TERRAIN_TEXTURE, terrainX, terrainY, 0f, 0f,
            MAP_SIZE, MAP_SIZE, MinimapGrid.SAMPLES, MinimapGrid.SAMPLES, MinimapGrid.SAMPLES, MinimapGrid.SAMPLES);

        for (var marker : map.dots()) {
            dot(graphics, terrainX + marker.x(), terrainY + marker.z(), marker.kind().color);
        }
        for (var marker : map.icons()) {
            entityIcon(graphics, client, terrainX + marker.x(), terrainY + marker.z(), marker);
        }
        for (var marker : map.players()) {
            playerMarker(graphics, client, marker, terrainX, terrainY);
        }
        if (map.grid().contains(player.getX(), player.getZ())) {
            int markerX = terrainX + map.grid().displayX(player.getX());
            int markerY = terrainY + map.grid().displayZ(player.getZ());
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(markerX + 0.5f, markerY + 0.5f).rotate((float) Math.toRadians(player.getYRot() + 180));
            graphics.blit(RenderPipelines.GUI_TEXTURED, LOCAL_ARROW, -ARROW_SIZE / 2, -ARROW_SIZE / 2, 0f, 0f,
                ARROW_SIZE, ARROW_SIZE, 64, 64, 64, 64);
            pose.popMatrix();
        }

        float compassX = terrainX + (MAP_SIZE - client.font.width("N") * TEXT_SCALE) / 2;
        text(graphics, client, "N", compassX, terrainY + 4, TEXT_SCALE);
        var position = player.blockPosition();
        coordinates(graphics, client, terrainX + MAP_SIZE / 2, terrainY + MAP_SIZE + 4,
            position.getX(), position.getY(), position.getZ());
    }

    private static void playerMarker(${hudGraphics} graphics, Minecraft client, ClientMinimap.PlayerMarker marker,
                                     int terrainX, int terrainY) {
        String name = marker.player().getScoreboardName();
        int rawWidth = client.font.width(name);
        float scale = Math.min(NAME_SCALE, (float) MAX_NAME_WIDTH / Math.max(rawWidth, 1));
        float nameWidth = Math.min(MAX_NAME_WIDTH, rawWidth * scale);
        int nameHeight = (int) Math.ceil(client.font.lineHeight * scale);
        int width = Math.max((int) Math.ceil(nameWidth) + 2, ICON_SIZE + 2);
        int height = nameHeight + ICON_SIZE + 3;
        var position = MinimapGrid.markerPosition(marker.x(), marker.z() - nameHeight - 2 - ICON_SIZE / 2,
            width, height);
        int centerX = terrainX + position.x() + width / 2;
        int top = terrainY + position.z();
        float nameX = centerX + 0.5f - nameWidth / 2;
        int faceX = centerX - ICON_SIZE / 2;
        int faceY = top + nameHeight + 2;

        text(graphics, client, name, nameX, top, scale);
        if (!MinimapPortrait.draw(graphics, client, faceX, faceY, marker.player(), MinimapIcon.PLAYER, PLAYER_ACCENT)) {
            dot(graphics, centerX, faceY + ICON_SIZE / 2, PLAYER_ACCENT);
        }
    }

    private static void entityIcon(${hudGraphics} graphics, Minecraft client, int x, int y,
                                   ClientMinimap.Marker marker) {
        int left = x - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        if (!MinimapPortrait.draw(graphics, client, left, top, marker.entity(), marker.icon(), marker.kind().color)) {
            dot(graphics, x, y, marker.kind().color);
        }
    }

    private static void dot(${hudGraphics} graphics, int x, int y, int color) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, ENTITY_DOT, x - 1, y - 1, 0f, 0f, 3, 3, 32, 32, 32, 32, color);
    }

    private static void panel(${hudGraphics} graphics, int left, int top, int right, int bottom) {
        graphics.fill(left + 1, top, right - 1, top + 1, PANEL);
        graphics.fill(left, top + 1, right, bottom - 1, PANEL);
        graphics.fill(left + 1, bottom - 1, right - 1, bottom, PANEL);
    }

    private static void coordinates(${hudGraphics} graphics, Minecraft client, int center, int y,
                                    int blockX, int blockY, int blockZ) {
        String x = Integer.toString(blockX);
        String height = Integer.toString(blockY);
        String z = Integer.toString(blockZ);
        var font = client.font;
        int width = font.width("X") + font.width(x) + font.width("Y") + font.width(height)
            + font.width("Z") + font.width(z) + 3 + COORDINATE_GAP * 2;
        int maxWidth = 2 * Math.min(center, graphics.guiWidth() - center - 3);
        float scale = Math.min(COORDINATE_SCALE, (float) Math.max(1, maxWidth - 6) / width);
        float halfTextWidth = width * scale / 2;
        int halfWidth = (int) Math.ceil(halfTextWidth) + 3;
        int boxHeight = (int) Math.ceil(font.lineHeight * scale) + 4;
        panel(graphics, center - halfWidth, y, center + halfWidth, y + boxHeight);

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(center - halfTextWidth, y + 2).scale(scale);
        int cursor = axis(graphics, client, "X", x, 0, AXIS_X) + COORDINATE_GAP;
        cursor = axis(graphics, client, "Y", height, cursor, AXIS_Y) + COORDINATE_GAP;
        axis(graphics, client, "Z", z, cursor, AXIS_Z);
        pose.popMatrix();
    }

    private static int axis(${hudGraphics} graphics, Minecraft client, String label, String value, int x, int color) {
        var font = client.font;
        graphics.${hudText}(font, label, x, 0, color, true);
        int valueX = x + font.width(label) + 1;
        graphics.${hudText}(font, value, valueX, 0, WHITE, true);
        return valueX + font.width(value);
    }

    private static void text(${hudGraphics} graphics, Minecraft client, String text, float x, int y, float scale) {
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y).scale(scale);
        graphics.${hudText}(client.font, text, 0, 0, WHITE, true);
        pose.popMatrix();
    }
}
