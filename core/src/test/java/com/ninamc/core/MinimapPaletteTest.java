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
}
