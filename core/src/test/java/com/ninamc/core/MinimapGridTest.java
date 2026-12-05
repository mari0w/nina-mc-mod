package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class MinimapGridTest {
    @Test
    void projectsEastRightAndSouthDownFromTheSameSamplesAsTheTerrain() {
        MinimapGrid grid = MinimapGrid.centeredOn(-10, 24);

        assertEquals(-106, grid.sampleX(0));
        assertEquals(-105, grid.sampleX(1));
        assertEquals(-104, grid.sampleX(2));
        assertEquals(85, grid.sampleX(191));
        assertEquals(-72, grid.sampleZ(0));
        assertEquals(119, grid.sampleZ(191));
        assertEquals(28, grid.displayX(-10));
        assertEquals(28, grid.displayZ(24));
        assertTrue(grid.displayX(2) > 28);
        assertTrue(grid.displayZ(36) > 28);
    }

    @Test
    void includesTheWestAndNorthEdgesAndExcludesTheEastAndSouthEdges() {
        MinimapGrid grid = MinimapGrid.centeredOn(-1, -5);

        assertEquals(-97, grid.west());
        assertEquals(-101, grid.north());
        assertTrue(grid.contains(-97, -101));
        assertFalse(grid.contains(-97.01, -101));
        assertFalse(grid.contains(-97, -101.01));
        assertTrue(grid.contains(94.99, 90.99));
        assertFalse(grid.contains(95, 90.99));
        assertFalse(grid.contains(94.99, 91));
        assertEquals(55, grid.displayX(94.99));
        assertEquals(55, grid.displayZ(90.99));
    }

    @Test
    void recentersAfterLeavingTheMovementWindowOrTeleporting() {
        MinimapGrid grid = MinimapGrid.centeredOn(300, 201);

        assertTrue(grid.isNearCenter(307, 194, 8));
        assertFalse(grid.isNearCenter(308, 194, 8));
        assertFalse(grid.isNearCenter(300, 193, 8));
        assertFalse(grid.isNearCenter(0, 0, 8));
    }

    @Test
    void keepsMarkersOutOfTheCircleCornersAndClearOfTheRim() {
        assertTrue(MinimapGrid.insideCircle(28, 28, 2));
        assertTrue(MinimapGrid.insideCircle(28, 2, 2));
        assertFalse(MinimapGrid.insideCircle(28, 1, 2));
        assertFalse(MinimapGrid.insideCircle(1, 1, 0));
        assertFalse(MinimapGrid.insideCircle(54, 54, 0));
    }

    @Test
    void centersThePlayerPortraitAndFitsItsNameAndFrameInsideTheCircle() {
        assertEquals(new MinimapGrid.MarkerPosition(17, 16), MinimapGrid.markerPosition(28, 16, 22, 19));
        for (int[] marker : new int[][]{{4, 27}, {51, 27}, {28, 2}, {28, 53}}) {
            for (int width : new int[]{12, 28, 40}) {
                int height = 19;
                var label = MinimapGrid.markerPosition(marker[0], marker[1] - 15, width, height);
                assertTrue(MinimapGrid.insideCircle(label.x(), label.z(), 2));
                assertTrue(MinimapGrid.insideCircle(label.x() + width - 1, label.z(), 2));
                assertTrue(MinimapGrid.insideCircle(label.x(), label.z() + height - 1, 2));
                assertTrue(MinimapGrid.insideCircle(label.x() + width - 1, label.z() + height - 1, 2));
            }
        }
    }
}
