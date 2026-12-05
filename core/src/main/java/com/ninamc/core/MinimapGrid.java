package com.ninamc.core;

public record MinimapGrid(int west, int north) {
    public static final int WORLD_WIDTH = 192;
    public static final int SAMPLES = WORLD_WIDTH;
    public static final int DISPLAY_WIDTH = 56;

    public static MinimapGrid centeredOn(int blockX, int blockZ) {
        return new MinimapGrid(blockX - WORLD_WIDTH / 2, blockZ - WORLD_WIDTH / 2);
    }

    public int sampleX(int column) {
        return west + column;
    }

    public int sampleZ(int row) {
        return north + row;
    }

    public boolean contains(double worldX, double worldZ) {
        return worldX >= west && worldX < west + WORLD_WIDTH
            && worldZ >= north && worldZ < north + WORLD_WIDTH;
    }

    public int displayX(double worldX) {
        return (int) Math.floor((worldX - west) * DISPLAY_WIDTH / WORLD_WIDTH);
    }

    public int displayZ(double worldZ) {
        return (int) Math.floor((worldZ - north) * DISPLAY_WIDTH / WORLD_WIDTH);
    }

    public static boolean insideCircle(int pixelX, int pixelZ, int inset) {
        int x = pixelX * 2 + 1 - DISPLAY_WIDTH;
        int z = pixelZ * 2 + 1 - DISPLAY_WIDTH;
        int diameter = DISPLAY_WIDTH - inset * 2;
        return x * x + z * z <= diameter * diameter;
    }

    public static MarkerPosition markerPosition(int centerX, int preferredTop, int width, int height) {
        int center = DISPLAY_WIDTH / 2;
        int radius = center - 2;
        int halfWidth = (width + 1) / 2;
        int halfHeight = (int) Math.sqrt(radius * radius - halfWidth * halfWidth);
        int z = Math.clamp(preferredTop, center - halfHeight, center + halfHeight - height);
        int farSide = Math.max(center - z, z + height - center);
        int span = (int) Math.sqrt(radius * radius - farSide * farSide);
        int x = Math.clamp(centerX - width / 2, center - span, center + span - width);
        return new MarkerPosition(x, z);
    }

    public boolean isNearCenter(int blockX, int blockZ, int distance) {
        return Math.abs(blockX - west - WORLD_WIDTH / 2) < distance
            && Math.abs(blockZ - north - WORLD_WIDTH / 2) < distance;
    }

    public record MarkerPosition(int x, int z) {
    }
}
