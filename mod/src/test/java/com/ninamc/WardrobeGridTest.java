package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class WardrobeGridTest {
    @Test
    void oneOutfitRemainsSelectedWhileNavigatingOrScrolling() {
        var grid = new WardrobeGrid(1, -1);
        grid.scroll(1);
        grid.move(1, 1);
        assertEquals(0, grid.selected());
        assertEquals(0, grid.first());
        assertEquals(1, grid.last());
    }

    @Test
    void movingDownRevealsTheThirdRowAndPreservesTheColumn() {
        var grid = new WardrobeGrid(12, 1);
        grid.move(0, 1);
        assertEquals(4, grid.selected());
        assertEquals(0, grid.first());
        grid.move(0, 1);
        assertEquals(7, grid.selected());
        assertEquals(3, grid.first());
        assertEquals(9, grid.last());
        grid.move(0, -1);
        grid.move(0, -1);
        assertEquals(1, grid.selected());
        assertEquals(0, grid.first());
    }

    @Test
    void wheelScrollsWithoutEquippingAStyleAndStopsAtTheLastRow() {
        var grid = new WardrobeGrid(12, 1);
        grid.scroll(1);
        assertEquals(3, grid.first());
        grid.scroll(10);
        assertEquals(6, grid.first());
        assertEquals(12, grid.last());
        assertEquals(1, grid.selected());
        grid.select(11);
        assertEquals(11, grid.selected());
        grid.scroll(-9);
        assertEquals(0, grid.first());
        assertEquals(11, grid.selected());
    }

    @Test
    void partiallyFilledLastRowClampsToAnAvailableSkin() {
        var grid = new WardrobeGrid(5, 2);
        grid.move(0, 1);
        assertEquals(4, grid.selected());
        assertEquals(5, grid.last());
    }
}
