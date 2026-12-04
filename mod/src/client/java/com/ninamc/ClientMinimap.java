package com.ninamc;

import com.ninamc.core.MinimapGrid;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;

final class ClientMinimap {
    private static final int TERRAIN_INTERVAL = 10;
    private static final int MARKER_INTERVAL = 4;
    private static final int UNKNOWN_TERRAIN = 0xff252b33;
    private static final int ENTITY_HEIGHT = 24;
    private static final int MARKER_CELL = 4;

    private DynamicTexture texture;
    private View view;
    private int terrainTicks;
    private int markerTicks;

    void tick(Minecraft client) {
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        if (!NinaMod.settings().minimapEnabled() || level == null || player == null) {
            close(client);
            return;
        }

        BlockPos position = player.blockPosition();
        boolean newWorld = view == null || view.level() != level;
        MinimapGrid grid = newWorld ? MinimapGrid.centeredOn(position.getX(), position.getZ()) : view.grid();
        boolean refreshTerrain = newWorld || !grid.isNearCenter(position.getX(), position.getZ(), 8) || --terrainTicks <= 0;
        if (refreshTerrain) {
            grid = MinimapGrid.centeredOn(position.getX(), position.getZ());
            if (texture == null) {
                texture = new DynamicTexture("Nina minimap", MinimapGrid.SAMPLES, MinimapGrid.SAMPLES, false);
                client.getTextureManager().register(MinimapHud.TERRAIN_TEXTURE, texture);
            }
            paintTerrain(level, grid, position.getY());
            terrainTicks = TERRAIN_INTERVAL;
        }
        if (refreshTerrain || --markerTicks <= 0) {
            view = collectMarkers(level, player, grid);
            markerTicks = MARKER_INTERVAL;
        }
    }

    View view() {
        return view;
    }

    void close(Minecraft client) {
        if (texture != null) {
            client.getTextureManager().release(MinimapHud.TERRAIN_TEXTURE);
            texture = null;
            view = null;
        }
    }

    private void paintTerrain(ClientLevel level, MinimapGrid grid, int playerY) {
        int westChunk = grid.west() >> 4;
        int northChunk = grid.north() >> 4;
        int eastChunk = (grid.west() + MinimapGrid.WORLD_WIDTH - 1) >> 4;
        int southChunk = (grid.north() + MinimapGrid.WORLD_WIDTH - 1) >> 4;
        boolean ceiling = level.dimensionType().hasCeiling();
        LevelChunk[][] loadedChunks = new LevelChunk[southChunk - northChunk + 1][eastChunk - westChunk + 1];
        for (int z = northChunk; z <= southChunk; z++) {
            for (int x = westChunk; x <= eastChunk; x++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null && (ceiling || chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE))) {
                    loadedChunks[z - northChunk][x - westChunk] = chunk;
                }
            }
        }

        var pixels = texture.getPixels();
        var pos = new BlockPos.MutableBlockPos();
        int[] previousHeights = new int[MinimapGrid.SAMPLES];
        Arrays.fill(previousHeights, Integer.MIN_VALUE);
        for (int row = 0; row < MinimapGrid.SAMPLES; row++) {
            int z = grid.sampleZ(row);
            LevelChunk[] chunks = loadedChunks[(z >> 4) - northChunk];
            for (int column = 0; column < MinimapGrid.SAMPLES; column++) {
                int x = grid.sampleX(column);
                LevelChunk chunk = chunks[(x >> 4) - westChunk];
                int rgb = UNKNOWN_TERRAIN;
                int visibleY = Integer.MIN_VALUE;
                if (chunk != null) {
                    int top = ceiling ? playerY - 1 : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                    int bottom = Math.max(chunk.getMinY(), top - (ceiling ? 12 : 4));
                    for (int y = top; y >= bottom; y--) {
                        pos.set(x, y, z);
                        MapColor color = chunk.getBlockState(pos).getMapColor(level, pos);
                        if (color != MapColor.NONE) {
                            int previous = previousHeights[column];
                            var brightness = MapColor.Brightness.NORMAL;
                            if (previous != Integer.MIN_VALUE && color != MapColor.WATER) {
                                brightness = y > previous ? MapColor.Brightness.HIGH
                                    : y < previous ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                            }
                            rgb = color.calculateARGBColor(brightness);
                            visibleY = y;
                            break;
                        }
                    }
                }
                pixels.setPixel(column, row, rgb);
                previousHeights[column] = visibleY;
            }
        }
        texture.upload();
    }

    private static View collectMarkers(ClientLevel level, LocalPlayer player, MinimapGrid grid) {
        double height = player.getY();
        AABB range = new AABB(grid.west(), height - ENTITY_HEIGHT, grid.north(),
            grid.west() + MinimapGrid.WORLD_WIDTH, height + ENTITY_HEIGHT, grid.north() + MinimapGrid.WORLD_WIDTH);
        Map<Integer, Marker> markers = new HashMap<>();
        List<PlayerMarker> players = new ArrayList<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, range,
                candidate -> candidate != player && candidate.isAlive() && !candidate.isSpectator()
                    && !candidate.isInvisibleTo(player))) {
            double x = entity.getX();
            double z = entity.getZ();
            if (!grid.contains(x, z) || Math.abs(entity.getY() - height) > ENTITY_HEIGHT) {
                continue;
            }
            int pixelX = grid.displayX(x);
            int pixelZ = grid.displayZ(z);
            if (entity instanceof Player other) {
                players.add(new PlayerMarker(pixelX, pixelZ, other.getScoreboardName()));
                continue;
            }

            Kind kind = switch (entity.getType().getCategory()) {
                case MONSTER -> Kind.MONSTER;
                case CREATURE, AMBIENT, AXOLOTLS, UNDERGROUND_WATER_CREATURE, WATER_CREATURE, WATER_AMBIENT -> Kind.ANIMAL;
                default -> null;
            };
            if (kind != null) {
                int cell = (pixelZ / MARKER_CELL) * (MinimapGrid.DISPLAY_WIDTH / MARKER_CELL) + pixelX / MARKER_CELL;
                Marker previous = markers.get(cell);
                if (previous == null || kind.compareTo(previous.kind()) > 0) {
                    markers.put(cell, new Marker(pixelX, pixelZ, kind));
                }
            }
        }
        return new View(level, grid, List.copyOf(markers.values()), List.copyOf(players));
    }

    enum Kind {
        ANIMAL(0xff8fdb69, "animal"),
        MONSTER(0xffff7575, "monster"),
        PLAYER(0xffffd578, "player");

        final int color;
        final Component label;

        Kind(int color, String label) {
            this.color = color;
            this.label = Component.translatable("nina_mc_mod.minimap." + label);
        }
    }

    record Marker(int x, int z, Kind kind) {
    }

    record PlayerMarker(int x, int z, String name) {
    }

    record View(ClientLevel level, MinimapGrid grid, List<Marker> markers, List<PlayerMarker> players) {
    }
}
