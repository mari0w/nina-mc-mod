package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class MinimapGridTest {
    @Test
    void projectsEastRightAndSouthDownFromTheSameSamplesAsTheTerrain() {
        MinimapGrid grid = MinimapGrid.centeredOn(-10, 24);

        assertEquals(-73, grid.sampleX(0));
        assertEquals(53, grid.sampleX(63));
        assertEquals(-39, grid.sampleZ(0));
        assertEquals(87, grid.sampleZ(63));
        assertEquals(32, grid.displayX(-10));
        assertEquals(32, grid.displayZ(24));
        assertTrue(grid.displayX(2) > 32);
        assertTrue(grid.displayZ(36) > 32);
    }

    @Test
    void includesTheWestAndNorthEdgesAndExcludesTheEastAndSouthEdges() {
        MinimapGrid grid = MinimapGrid.centeredOn(-1, -5);

        assertEquals(-66, grid.west());
        assertEquals(-70, grid.north());
        assertTrue(grid.contains(-66, -70));
        assertFalse(grid.contains(-66.01, -70));
        assertFalse(grid.contains(-66, -70.01));
        assertTrue(grid.contains(61.99, 57.99));
        assertFalse(grid.contains(62, 57.99));
        assertFalse(grid.contains(61.99, 58));
        assertEquals(63, grid.displayX(61.99));
        assertEquals(63, grid.displayZ(57.99));
    }

    @Test
    void recentersAfterLeavingTheMovementWindowOrTeleporting() {
        MinimapGrid grid = MinimapGrid.centeredOn(300, 200);

        assertTrue(grid.isNearCenter(307, 193, 8));
        assertFalse(grid.isNearCenter(308, 193, 8));
        assertFalse(grid.isNearCenter(300, 192, 8));
        assertFalse(grid.isNearCenter(0, 0, 8));
    }

    @Test
    void keepsMarkersOutOfTheCircleCornersAndClearOfTheRim() {
        assertTrue(MinimapGrid.insideCircle(32, 32, 2));
        assertTrue(MinimapGrid.insideCircle(32, 2, 2));
        assertFalse(MinimapGrid.insideCircle(32, 1, 2));
        assertFalse(MinimapGrid.insideCircle(1, 1, 0));
        assertFalse(MinimapGrid.insideCircle(62, 62, 0));
    }

    @Test
    void centersThePlayerPortraitAndFitsItsNameAndFrameInsideTheCircle() {
        assertEquals(new MinimapGrid.MarkerPosition(21, 18), MinimapGrid.markerPosition(32, 18, 22, 21));
        for (int[] marker : new int[][]{{4, 31}, {59, 31}, {32, 2}, {32, 61}}) {
            for (int width : new int[]{12, 31, 46}) {
                int height = 21;
                var label = MinimapGrid.markerPosition(marker[0], marker[1] - 15, width, height);
                assertTrue(MinimapGrid.insideCircle(label.x(), label.z(), 2));
                assertTrue(MinimapGrid.insideCircle(label.x() + width - 1, label.z(), 2));
                assertTrue(MinimapGrid.insideCircle(label.x(), label.z() + height - 1, 2));
                assertTrue(MinimapGrid.insideCircle(label.x() + width - 1, label.z() + height - 1, 2));
            }
        }
    }
}
