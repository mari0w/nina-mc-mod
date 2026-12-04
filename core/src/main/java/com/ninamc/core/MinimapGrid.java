package com.ninamc.core;

public record MinimapGrid(int west, int north) {
    public static final int SAMPLES = 64;
    public static final int BLOCKS_PER_SAMPLE = 2;
    public static final int WORLD_WIDTH = SAMPLES * BLOCKS_PER_SAMPLE;
    public static final int DISPLAY_WIDTH = 112;

    public static MinimapGrid centeredOn(int blockX, int blockZ) {
        int alignedX = Math.floorDiv(blockX, BLOCKS_PER_SAMPLE) * BLOCKS_PER_SAMPLE;
        int alignedZ = Math.floorDiv(blockZ, BLOCKS_PER_SAMPLE) * BLOCKS_PER_SAMPLE;
        return new MinimapGrid(alignedX - WORLD_WIDTH / 2, alignedZ - WORLD_WIDTH / 2);
    }

    public int sampleX(int column) {
        return west + column * BLOCKS_PER_SAMPLE + BLOCKS_PER_SAMPLE / 2;
    }

    public int sampleZ(int row) {
        return north + row * BLOCKS_PER_SAMPLE + BLOCKS_PER_SAMPLE / 2;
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

    public static int nameLeft(int markerX, int textWidth) {
        return Math.clamp(markerX - textWidth / 2, 1, DISPLAY_WIDTH - textWidth - 1);
    }

    public boolean isNearCenter(int blockX, int blockZ, int distance) {
        return Math.abs(blockX - west - WORLD_WIDTH / 2) < distance
            && Math.abs(blockZ - north - WORLD_WIDTH / 2) < distance;
    }
}
