package com.ninamc.core;

import static com.ninamc.core.MinimapGrid.SAMPLES;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class MinimapOverlapTest {
    private static final int SIZE = SAMPLES * SAMPLES;

    @Test
    void shortMovesReuseMostOfTheInteriorWithoutReadingOutsideTheCircle() {
        var start = MinimapGrid.centeredOn(-103, 40);
        var shift = new MinimapOverlap(start, MinimapGrid.centeredOn(-93, 40));
        int skipped = 0;
        for (int z = 0; z < SAMPLES; z++) {
            for (int x = 0; x < SAMPLES; x++) {
                if (shift.skipSample(x, z)) {
                    skipped++;
                    assertEquals(z * SAMPLES + x + 10, shift.previousPixel(x, z));
                }
            }
        }
        assertTrue(skipped > 22000);
        var jump = new MinimapOverlap(start, MinimapGrid.centeredOn(5000, 4800));
        assertFalse(jump.skipSample(96, 96));
        assertEquals(-1, jump.previousPixel(96, 96));
    }

    @Test
    void scrollingMatchesFreshFramesAcrossSeamsSlopesAndWater() {
        var previous = MinimapGrid.centeredOn(5, -8);
        var colors = new int[SIZE];
        var materials = new byte[SIZE];
        int[] pixels = paint(previous, colors, materials, null, null);
        int[][] moves = {{15, -8}, {15, 3}, {2, 16}, {-6, -9}, {-92, 0}, {0, 0}, {0, 90}, {5, 0}, {5000, 4800}};
        for (var point : moves) {
            var grid = MinimapGrid.centeredOn(point[0], point[1]);
            pixels = paint(grid, colors, materials, pixels, new MinimapOverlap(previous, grid));
            assertArrayEquals(paint(grid, new int[SIZE], new byte[SIZE], null, null), pixels);
            previous = grid;
        }
    }

    private int[] paint(MinimapGrid grid, int[] colors, byte[] materials, int[] oldPixels, MinimapOverlap reuse) {
        int[] heights = new int[SAMPLES];
        Arrays.fill(heights, Integer.MIN_VALUE);
        int[] pixels = new int[SIZE];
        for (int z = 0; z < SAMPLES; z++) {
            for (int x = 0; x < SAMPLES; x++) {
                if (Math.hypot(x + 0.5 - SAMPLES / 2, z + 0.5 - SAMPLES / 2) > SAMPLES / 2 - 1.8) {
                    heights[x] = Integer.MIN_VALUE;
                    continue;
                }
                if (reuse != null && reuse.skipSample(x, z)) {
                    continue;
                }
                int i = z * SAMPLES + x;
                int h = Math.floorMod(grid.sampleX(x) * 37 + grid.sampleZ(z) * 13, 41);
                materials[i] = (byte) (h < 11 ? 2 : 1);
                colors[i] = MinimapPalette.terrain(h * 0x050304, h, heights[x], h < 11, 0);
                heights[x] = h;
            }
        }
        for (int i = 0; i < SIZE; i++) {
            int x = i % SAMPLES;
            int z = i / SAMPLES;
            int source = reuse == null ? -1 : reuse.previousPixel(x, z);
            pixels[i] = source < 0 ? MinimapPalette.smooth(colors, materials, SAMPLES, x, z) : oldPixels[source];
        }
        return pixels;
    }
}
