package com.ninamc;

import com.ninamc.core.MinimapGrid;
import com.ninamc.core.MinimapIcon;
import com.ninamc.core.MinimapOverlap;
import com.ninamc.core.MinimapPalette;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;

final class ClientMinimap {
    private static final int TERRAIN_INTERVAL = 10;
    private static final int MARKER_INTERVAL = 4;
    private static final int UNKNOWN_TERRAIN = 0xff23282a;
    private static final int OPEN_CAVERN = 0xff30282a;
    private static final byte NO_SURFACE = 0;
    private static final byte LAND = 1;
    private static final byte WATER = 2;
    private static final byte LAVA = 3;
    private static final int TERRAIN_INTERIOR = -1;
    private static final int[] TERRAIN_MASK = terrainMask();
    private static final int ENTITY_HEIGHT = 24;
    private static final int MARKER_CELL = 4;
    private static final int ICON_RADIUS = (MinimapIcon.DISPLAY_SIZE + 1) / 2;
    private static final int ICON_SPACING = MinimapIcon.DISPLAY_SIZE + 1;

    private final int[] terrainColors = new int[TERRAIN_MASK.length];
    private final byte[] terrainMaterials = new byte[TERRAIN_MASK.length];
    private int[] lastPixels = new int[TERRAIN_MASK.length];
    private int[] nextPixels = new int[TERRAIN_MASK.length];
    private MinimapTerrainTexture texture;
    private View view;
    private int terrainTicks;
    private int markerTicks;
    private int terrainY;
    private boolean terrainDirty;

    void tick(Minecraft client) {
        ClientLevel level = client.level;
        LocalPlayer player = client.player;
        if (!NinaMod.settings().minimapEnabled() || level == null || player == null
            || level.dimension().equals(Nightmare.LEVEL)) {
            close(client);
            return;
        }

        BlockPos position = player.blockPosition();
        boolean newWorld = view == null || view.level() != level;
        MinimapGrid grid = newWorld ? MinimapGrid.centeredOn(position.getX(), position.getZ()) : view.grid();
        boolean movedAcrossMap = !grid.contains(position.getX(), position.getZ());
        boolean movedAway = !grid.isNearCenter(position.getX(), position.getZ(), 8);
        boolean movedVertically = level.dimensionType().hasCeiling() && Math.abs(position.getY() - terrainY) >= 2;
        if (terrainTicks > 0) {
            terrainTicks--;
        }
        boolean refreshTerrain = newWorld || movedAcrossMap || terrainTicks == 0 && (terrainDirty || movedAway || movedVertically);
        if (refreshTerrain) {
            grid = MinimapGrid.centeredOn(position.getX(), position.getZ());
            if (texture == null) {
                texture = new MinimapTerrainTexture();
                client.getTextureManager().register(MinimapHud.TERRAIN_TEXTURE, texture);
            }
            paintTerrain(level, grid, position.getY());
            terrainY = position.getY();
            terrainTicks = TERRAIN_INTERVAL;
            terrainDirty = false;
        }
        if (refreshTerrain || --markerTicks <= 0) {
            view = collectMarkers(level, player, grid);
            markerTicks = MARKER_INTERVAL;
        }
    }

    void chunkChanged(ClientLevel level, ChunkPos chunk) {
        if (terrainDirty || view == null || view.level() != level) {
            return;
        }
        var grid = view.grid();
        terrainDirty = chunk.getMaxBlockX() >= grid.west() && chunk.getMinBlockX() < grid.west() + MinimapGrid.WORLD_WIDTH
            && chunk.getMaxBlockZ() >= grid.north() && chunk.getMinBlockZ() < grid.north() + MinimapGrid.WORLD_WIDTH;
    }

    void blockChanged(ClientLevel level, BlockPos pos, BlockState previous, BlockState current) {
        if (terrainDirty || view == null || view.level() != level || !view.grid().contains(pos.getX(), pos.getZ())) {
            return;
        }
        int y = pos.getY();
        if (level.dimensionType().hasCeiling()) {
            if (y < terrainY - 25 || y >= terrainY) {
                return;
            }
        } else if (y < level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 32) {
            return;
        }
        terrainDirty = previous.isAir() != current.isAir()
            || previous.getMapColor(level, pos) != current.getMapColor(level, pos)
            || previous.getFluidState().getType() != current.getFluidState().getType();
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
        terrainDirty = false;
    }

    private void paintTerrain(ClientLevel level, MinimapGrid grid, int playerY) {
        int westChunk = grid.west() >> 4;
        int northChunk = grid.north() >> 4;
        int eastChunk = (grid.west() + MinimapGrid.WORLD_WIDTH - 1) >> 4;
        int southChunk = (grid.north() + MinimapGrid.WORLD_WIDTH - 1) >> 4;
        boolean ceiling = level.dimensionType().hasCeiling();
        MinimapOverlap overlap = !terrainDirty && !ceiling && view != null && view.level() == level
            ? new MinimapOverlap(view.grid(), grid) : null;
        LevelChunk[][] loadedChunks = new LevelChunk[southChunk - northChunk + 1][eastChunk - westChunk + 1];
        for (int z = northChunk; z <= southChunk; z++) {
            for (int x = westChunk; x <= eastChunk; x++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk != null && (ceiling || chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE))) {
                    loadedChunks[z - northChunk][x - westChunk] = chunk;
                }
            }
        }

        var pos = new BlockPos.MutableBlockPos();
        int[] previousHeights = new int[MinimapGrid.SAMPLES];
        Arrays.fill(previousHeights, Integer.MIN_VALUE);
        for (int row = 0; row < MinimapGrid.SAMPLES; row++) {
            int z = grid.sampleZ(row);
            LevelChunk[] chunks = loadedChunks[(z >> 4) - northChunk];
            for (int column = 0; column < MinimapGrid.SAMPLES; column++) {
                int index = row * MinimapGrid.SAMPLES + column;
                if (TERRAIN_MASK[index] != TERRAIN_INTERIOR) {
                    previousHeights[column] = Integer.MIN_VALUE;
                    continue;
                }
                if (overlap != null && overlap.skipSample(column, row)) {
                    continue;
                }
                int x = grid.sampleX(column);
                LevelChunk chunk = chunks[(x >> 4) - westChunk];
                int rgb = UNKNOWN_TERRAIN;
                int visibleY = Integer.MIN_VALUE;
                byte material = NO_SURFACE;
                if (chunk != null) {
                    int top = ceiling ? playerY - 1 : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                    int bottom = Math.max(chunk.getMinY(), top - (ceiling ? 24 : 4));
                    if (ceiling) {
                        rgb = OPEN_CAVERN;
                    }
                    for (int y = top; y >= bottom; y--) {
                        pos.set(x, y, z);
                        MapColor color = chunk.getBlockState(pos).getMapColor(level, pos);
                        if (color != MapColor.NONE) {
                            material = terrainMaterial(color);
                            int base = material == WATER && !ceiling
                                ? MinimapPalette.water(waterDepth(chunk, pos, y)) : terrainColor(color);
                            rgb = MinimapPalette.terrain(base, y, previousHeights[column],
                                material != LAND, ceiling ? top - y : 0);
                            visibleY = y;
                            break;
                        }
                    }
                }
                terrainColors[index] = rgb;
                terrainMaterials[index] = material;
                previousHeights[column] = visibleY;
            }
        }

        var pixels = texture.getPixels();
        for (int row = 0; row < MinimapGrid.SAMPLES; row++) {
            for (int column = 0; column < MinimapGrid.SAMPLES; column++) {
                int index = row * MinimapGrid.SAMPLES + column;
                int color = TERRAIN_MASK[index];
                if (color == TERRAIN_INTERIOR) {
                    int old = overlap == null ? -1 : overlap.previousPixel(column, row);
                    color = old >= 0 ? lastPixels[old]
                        : MinimapPalette.smooth(terrainColors, terrainMaterials, MinimapGrid.SAMPLES, column, row);
                }
                nextPixels[index] = color;
                pixels.setPixel(column, row, color);
            }
        }
        texture.upload();
        int[] swap = lastPixels;
        lastPixels = nextPixels;
        nextPixels = swap;
    }

    private static byte terrainMaterial(MapColor color) {
        if (color == MapColor.WATER) {
            return WATER;
        }
        if (color == MapColor.FIRE) {
            return LAVA;
        }
        return LAND;
    }

    private static int waterDepth(LevelChunk chunk, BlockPos.MutableBlockPos position, int surfaceY) {
        int depth = 1;
        for (int below = 2; below < 12 && surfaceY - below >= chunk.getMinY(); below += 2) {
            position.setY(surfaceY - below);
            if (!chunk.getFluidState(position).is(FluidTags.WATER)) {
                break;
            }
            depth = below + 1;
        }
        return depth;
    }

    private static int terrainColor(MapColor color) {
        if (color == MapColor.WATER) {
            return MinimapPalette.water(6);
        }
        if (color == MapColor.FIRE) {
            return 0xca7148;
        }
        if (color == MapColor.NETHER) {
            return 0x784c47;
        }
        if (color == MapColor.GRASS) {
            return 0x809160;
        }
        if (color == MapColor.PLANT) {
            return 0x6c8258;
        }
        return color.calculateARGBColor(MapColor.Brightness.NORMAL);
    }

    private static int[] terrainMask() {
        int width = MinimapGrid.SAMPLES;
        double radius = width / 2.0;
        int[] mask = new int[width * width];
        for (int row = 0; row < width; row++) {
            for (int column = 0; column < width; column++) {
                double coverage = radius + 0.5 - Math.hypot(column + 0.5 - radius, row + 0.5 - radius);
                int alpha = (int) Math.round(Math.clamp(coverage, 0, 1) * 255);
                mask[row * width + column] = coverage >= 2.3 ? TERRAIN_INTERIOR : alpha << 24 | 0x485f64;
            }
        }
        return mask;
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
            if (!MinimapGrid.insideCircle(pixelX, pixelZ, 2)) {
                continue;
            }
            if (entity instanceof AbstractClientPlayer other) {
                players.add(new PlayerMarker(pixelX, pixelZ, other));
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
                    var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
                    var icon = MinimapIcon.forEntity(id.getNamespace(), id.getPath(), kind == Kind.MONSTER);
                    markers.put(cell, new Marker(pixelX, pixelZ, kind, icon, entity));
                }
            }
        }
        int selfX = grid.displayX(player.getX());
        int selfZ = grid.displayZ(player.getZ());
        var icons = new ArrayList<Marker>();
        var dots = new ArrayList<Marker>();
        var candidates = new ArrayList<>(markers.values());
        candidates.sort(Comparator.comparing(Marker::kind).reversed().thenComparingInt(Marker::z)
            .thenComparingInt(Marker::x));
        for (Marker marker : candidates) {
            if (hasRoomForIcon(marker, selfX, selfZ, players, icons)) {
                icons.add(marker);
            } else {
                dots.add(marker);
            }
        }
        return new View(level, grid, List.copyOf(icons), List.copyOf(dots), List.copyOf(players));
    }

    private static boolean hasRoomForIcon(Marker marker, int selfX, int selfZ, List<PlayerMarker> players,
                                          List<Marker> icons) {
        int x = marker.x();
        int z = marker.z();
        if (!MinimapGrid.insideCircle(x, z, ICON_RADIUS + 3) || overlaps(x, z, selfX, selfZ, ICON_RADIUS + 4)
            || overlaps(x, z, MinimapGrid.DISPLAY_WIDTH / 2, 5, ICON_RADIUS + 3)) {
            return false;
        }
        for (var other : players) {
            if (overlaps(x, z, other.x(), other.z(), ICON_RADIUS + 6)) {
                return false;
            }
        }
        for (var other : icons) {
            if (overlaps(x, z, other.x(), other.z(), ICON_SPACING)) {
                return false;
            }
        }
        return true;
    }

    private static boolean overlaps(int x, int z, int otherX, int otherZ, int spacing) {
        return Math.abs(x - otherX) < spacing && Math.abs(z - otherZ) < spacing;
    }

    enum Kind {
        ANIMAL(0xff9bcbb4),
        MONSTER(0xffff4969);

        final int color;

        Kind(int color) {
            this.color = color;
        }
    }

    record Marker(int x, int z, Kind kind, MinimapIcon icon, LivingEntity entity) {
    }

    record PlayerMarker(int x, int z, AbstractClientPlayer player) {
    }

    record View(ClientLevel level, MinimapGrid grid, List<Marker> icons, List<Marker> dots, List<PlayerMarker> players) {
    }
}
