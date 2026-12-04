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
        assertEquals(56, grid.displayX(-10));
        assertEquals(56, grid.displayZ(24));
        assertTrue(grid.displayX(2) > 56);
        assertTrue(grid.displayZ(36) > 56);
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
        assertEquals(111, grid.displayX(61.99));
        assertEquals(111, grid.displayZ(57.99));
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
    void centersPlayerNamesAndKeepsNamesInsideBothMapEdges() {
        assertEquals(46, MinimapGrid.nameLeft(56, 20));
        assertEquals(1, MinimapGrid.nameLeft(0, 20));
        assertEquals(91, MinimapGrid.nameLeft(111, 20));
        assertEquals(1, MinimapGrid.nameLeft(111, 110));
    }
}
