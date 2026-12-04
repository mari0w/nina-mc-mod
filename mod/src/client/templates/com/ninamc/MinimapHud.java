package com.ninamc;

import com.ninamc.core.MinimapGrid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.${hudGraphics};
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.${identifier};

final class MinimapHud {
    static final ${identifier} TERRAIN_TEXTURE = Platform.id("minimap/terrain");
    private static final int INSET = 6;
    private static final int MAP_SIZE = MinimapGrid.DISPLAY_WIDTH;
    private static final int PANEL = 0xe51a2129;
    private static final int FRAME = 0xff778591;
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

        var position = player.blockPosition();
        String coordinates = "X " + position.getX() + "   Y " + position.getY() + "   Z " + position.getZ();
        int coordinatesWidth = client.font.width(coordinates);
        int panelWidth = Math.max(MAP_SIZE + INSET * 2, coordinatesWidth + INSET * 2);
        int right = graphics.guiWidth() - 7;
        int left = right - panelWidth;
        int top = player.getActiveEffects().isEmpty() ? 7 : 56;
        int terrainX = left + (panelWidth - MAP_SIZE) / 2;
        int lineHeight = client.font.lineHeight;
        int terrainY = top + INSET + lineHeight + 2;
        int labelsY = terrainY + MAP_SIZE + 5;

        graphics.fill(left, top, right, labelsY + 32, PANEL);
        graphics.fill(terrainX - 1, terrainY - 1, terrainX + MAP_SIZE + 1, terrainY + MAP_SIZE + 1, FRAME);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TERRAIN_TEXTURE, terrainX, terrainY, 0f, 0f,
            MAP_SIZE, MAP_SIZE, MinimapGrid.SAMPLES, MinimapGrid.SAMPLES, MinimapGrid.SAMPLES, MinimapGrid.SAMPLES);

        graphics.enableScissor(terrainX, terrainY, terrainX + MAP_SIZE, terrainY + MAP_SIZE);
        for (var marker : map.markers()) {
            dot(graphics, terrainX + marker.x(), terrainY + marker.z(), marker.kind().color);
        }
        for (var marker : map.players()) {
            dot(graphics, terrainX + marker.x(), terrainY + marker.z(), ClientMinimap.Kind.PLAYER.color);
        }
        if (map.grid().contains(player.getX(), player.getZ())) {
            int markerX = terrainX + map.grid().displayX(player.getX());
            int markerY = terrainY + map.grid().displayZ(player.getZ());
            dot(graphics, markerX, markerY, WHITE);
            double yaw = Math.toRadians(player.getYRot());
            int tipX = markerX - (int) Math.round(Math.sin(yaw) * 4);
            int tipY = markerY + (int) Math.round(Math.cos(yaw) * 4);
            graphics.fill(tipX - 1, tipY - 1, tipX + 2, tipY + 2, WHITE);
        }
        graphics.disableScissor();

        graphics.${hudText}(client.font, "N", terrainX + (MAP_SIZE - client.font.width("N")) / 2,
            terrainY + 3, WHITE, true);
        for (var marker : map.players()) {
            String name = client.font.plainSubstrByWidth(marker.name(), MAP_SIZE - 2);
            int textWidth = client.font.width(name);
            int nameX = terrainX + MinimapGrid.nameLeft(marker.x(), textWidth);
            int nameY = terrainY + marker.z() - lineHeight - 3;
            graphics.fill(nameX - 1, nameY - 1, nameX + textWidth + 1, nameY + lineHeight, PANEL);
            graphics.${hudText}(client.font, name, nameX, nameY, WHITE, false);
        }
        graphics.${hudText}(client.font, coordinates, left + (panelWidth - coordinatesWidth) / 2,
            labelsY, WHITE, true);
        int firstColumn = left + INSET + 2;
        int secondColumn = left + panelWidth / 2 + 2;
        legend(graphics, client, ClientMinimap.Kind.PLAYER, firstColumn, labelsY + 11);
        legend(graphics, client, ClientMinimap.Kind.MONSTER, secondColumn, labelsY + 11);
        legend(graphics, client, ClientMinimap.Kind.ANIMAL, firstColumn, labelsY + 21);
    }

    private static void dot(${hudGraphics} graphics, int x, int y, int color) {
        graphics.fill(x - 2, y - 2, x + 3, y + 3, DARK);
        graphics.fill(x - 1, y - 1, x + 2, y + 2, color);
    }

    private static void legend(${hudGraphics} graphics, Minecraft client, ClientMinimap.Kind kind, int x, int y) {
        dot(graphics, x, y + 3, kind.color);
        graphics.${hudText}(client.font, kind.label, x + 5, y, WHITE, false);
    }
}
