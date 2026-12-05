package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

final class MinimapPaletteTest {
    @Test
    void neutralizesSaturatedTerrainWithoutRemovingItsHue() {
        assertEquals(0xffde0b0b, MinimapPalette.terrain(0xf90000, 64, Integer.MIN_VALUE, false, 0));
        assertEquals(0xff4f7c95, MinimapPalette.terrain(0x497e9c, 64, 64, false, 0));
    }

    @Test
    void shadesSlopesGentlyAndKeepsLiquidsFlat() {
        assertEquals(0xff838383, MinimapPalette.terrain(0x808080, 65, 64, false, 0));
        assertEquals(0xff8c8c8c, MinimapPalette.terrain(0x808080, 100, 64, false, 0));
        assertEquals(0xff747474, MinimapPalette.terrain(0x808080, 40, 64, false, 0));
        assertEquals(0xff808080, MinimapPalette.terrain(0x808080, 40, 64, true, 0));
    }

    @Test
    void placesDeepCavernFloorsBehindNearbyTerrainWithoutBlackeningThem() {
        assertEquals(0xff808080, MinimapPalette.terrain(0x808080, 52, 52, true, 0));
        assertEquals(0xff6c6c6c, MinimapPalette.terrain(0x808080, 42, 42, true, 10));
        assertEquals(0xff606060, MinimapPalette.terrain(0x808080, 28, 28, true, 24));
    }

    @Test
    void softensSpecklesWithinTheSameTerrain() {
        int land = 0xff909090;
        int shadow = 0xff303030;
        int[] colors = {land, land, land, land, shadow, land, land, land, land};
        byte[] materials = {1, 1, 1, 1, 1, 1, 1, 1, 1};

        assertEquals(0xff787878, MinimapPalette.smooth(colors, materials, 3, 1, 1));
    }

    @Test
    void preservesShorelinesAndUnknownTerrain() {
        int water = 0xff557f96;
        int land = 0xff809160;
        int unknown = 0xff23282a;
        int[] colors = {water, water, land, water, water, unknown};
        byte[] materials = {2, 2, 1, 2, 2, 0};

        assertEquals(water, MinimapPalette.smooth(colors, materials, 3, 1, 0));
        assertEquals(land, MinimapPalette.smooth(colors, materials, 3, 2, 0));
        assertEquals(unknown, MinimapPalette.smooth(colors, materials, 3, 2, 1));
    }

    @Test
    void distinguishesShallowsFromDeepWater() {
        assertEquals(0x71a6b5, MinimapPalette.water(1));
        assertEquals(0x5b899e, MinimapPalette.water(6));
        assertEquals(0x426884, MinimapPalette.water(64));
    }
}
