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
        var grid = new WardrobeGrid(12, 2);
        grid.move(0, 1);
        assertEquals(6, grid.selected());
        assertEquals(0, grid.first());
        grid.move(0, 1);
        assertEquals(10, grid.selected());
        assertEquals(4, grid.first());
        assertEquals(12, grid.last());
        grid.move(0, -1);
        grid.move(0, -1);
        assertEquals(2, grid.selected());
        assertEquals(0, grid.first());
    }

    @Test
    void wheelScrollsWithoutEquippingAStyleAndStopsAtTheLastRow() {
        var grid = new WardrobeGrid(12, 1);
        grid.scroll(1);
        grid.scroll(1);
        assertEquals(4, grid.first());
        assertEquals(1, grid.selected());
        grid.select(11);
        assertEquals(11, grid.selected());
        grid.scroll(-9);
        assertEquals(0, grid.first());
        assertEquals(11, grid.selected());
    }

    @Test
    void partiallyFilledLastRowClampsToAnAvailableSkin() {
        var grid = new WardrobeGrid(10, 7);
        grid.move(0, 1);
        assertEquals(9, grid.selected());
        assertEquals(10, grid.last());
    }
}
