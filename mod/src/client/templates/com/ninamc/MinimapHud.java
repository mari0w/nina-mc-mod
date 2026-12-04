package com.ninamc;

import com.ninamc.core.MinimapGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.gui.components.${playerFaceRenderer};
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.${identifier};

final class MinimapHud {
    static final ${identifier} TERRAIN_TEXTURE = Platform.id("minimap/terrain");
    private static final ${identifier} LOCAL_ARROW = ${identifier}.withDefaultNamespace("textures/map/decorations/player.png");
    private static final int MAP_SIZE = MinimapGrid.DISPLAY_WIDTH;
    private static final int EDGE_MARGIN = 7;
    private static final float TEXT_SCALE = 0.75f;
    private static final float NAME_SCALE = 0.68f;
    private static final int MAX_NAME_WIDTH = 44;
    private static final int FACE_SIZE = 10;
    private static final int DARK = 0xff172029;
    private static final int WHITE = 0xfff4f7fb;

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

        for (var marker : map.markers()) {
            dot(graphics, terrainX + marker.x(), terrainY + marker.z(), marker.kind().color);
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
            graphics.blit(RenderPipelines.GUI_TEXTURED, LOCAL_ARROW, -4, -4, 0f, 0f, 8, 8, 8, 8);
            pose.popMatrix();
        }

        text(graphics, client, "N", terrainX + (MAP_SIZE - textWidth(client, "N")) / 2, terrainY + 4, TEXT_SCALE);
        var position = player.blockPosition();
        String coordinates = "X" + position.getX() + " Y" + position.getY() + " Z" + position.getZ();
        int width = textWidth(client, coordinates);
        int coordinatesX = Math.min(terrainX + (MAP_SIZE - width) / 2, right - width);
        text(graphics, client, coordinates, coordinatesX, terrainY + MAP_SIZE + 3, TEXT_SCALE);
    }

    private static void playerMarker(${hudGraphics} graphics, Minecraft client, ClientMinimap.PlayerMarker marker,
                                     int terrainX, int terrainY) {
        String name = marker.player().getScoreboardName();
        int rawWidth = client.font.width(name);
        float scale = Math.min(NAME_SCALE, (float) MAX_NAME_WIDTH / Math.max(rawWidth, 1));
        int nameWidth = Math.min(MAX_NAME_WIDTH, (int) Math.ceil(rawWidth * scale));
        int nameHeight = (int) Math.ceil(client.font.lineHeight * scale);
        int width = Math.max(nameWidth, FACE_SIZE) + 2;
        int height = nameHeight + FACE_SIZE + 5;
        var position = MinimapGrid.markerPosition(marker.x(), marker.z() - nameHeight - 4 - FACE_SIZE / 2,
            width, height);
        int centerX = terrainX + position.x() + width / 2;
        int top = terrainY + position.z();
        int nameX = centerX - nameWidth / 2;
        int faceX = centerX - FACE_SIZE / 2;
        int faceY = top + nameHeight + 4;

        graphics.fill(nameX - 1, top, nameX + nameWidth + 1, top + nameHeight + 2, 0xe51d1e21);
        text(graphics, client, name, nameX, top + 1, scale);
        graphics.fill(faceX - 1, faceY - 1, faceX + FACE_SIZE + 1, faceY + FACE_SIZE + 1, 0xffd2b789);
        ${playerFaceRenderer}.${drawPlayerFace}(graphics, marker.player().getSkin(), faceX, faceY, FACE_SIZE);
    }

    private static void dot(${hudGraphics} graphics, int x, int y, int color) {
        graphics.fill(x - 1, y - 1, x + 2, y + 2, DARK);
        graphics.fill(x, y, x + 1, y + 1, color);
    }

    private static int textWidth(Minecraft client, String text) {
        return (int) Math.ceil(client.font.width(text) * TEXT_SCALE);
    }

    private static void text(${hudGraphics} graphics, Minecraft client, String text, int x, int y, float scale) {
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y).scale(scale);
        graphics.${hudText}(client.font, text, 0, 0, WHITE, true);
        pose.popMatrix();
    }
}
