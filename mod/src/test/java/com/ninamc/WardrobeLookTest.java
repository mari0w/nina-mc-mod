package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

final class WardrobeLookTest {
    @Test
    void changingOneFeatureKeepsTheRestOfTheLook() {
        var look = new WardrobeLook(1, 2, 3, 1, 2, 0);
        assertEquals(new WardrobeLook(1, 2, 3, 3, 2, 0), look.with(WardrobeLook.Field.HAIR_COLOR, 3));
        assertEquals(new WardrobeLook(1, 2, 3, 1, 2, 2), look.with(WardrobeLook.Field.OUTFIT, 2));
    }

    @Test
    void customLookHasAStableIdAndRoundTrips() {
        var look = new WardrobeLook(1, 2, 3, 0, 3, 2);
        assertEquals("look_123032", look.id());
        assertEquals(look, WardrobeLook.decode(look.id()));
        assertEquals("pink_blossom", look.outfitId());
        assertEquals(new WardrobeLook(1, 2, 7, 0, 3, 2), WardrobeLook.decode("look_127032"));
    }

    @Test
    void previouslyEquippedOutfitsOpenWithTheirOriginalStyle() {
        assertEquals(new WardrobeLook(1, 0, 2, 1, 1, 3), WardrobeLook.decode("olive_female"));
        assertEquals(new WardrobeLook(0, 0, 0, 1, 1, 1), WardrobeLook.decode("midnight_black"));
    }

    @Test
    void invalidRecipesDoNotDecodeAsCustomLooks() {
        assertNull(WardrobeLook.decode("look_1230331"));
        assertNull(WardrobeLook.decode("look_12-032"));
        assertNull(WardrobeLook.decode("look_140000"));
        assertNull(WardrobeLook.decode("look_008000"));
        assertNull(WardrobeLook.decode("look_200000"));
        assertNull(WardrobeLook.decode("look_000004"));
        assertNull(WardrobeLook.decode("original_female"));
        assertNull(WardrobeLook.decode("baby_female"));
    }

    @Test
    void babyPresetsKeepTheirIds() {
        assertEquals(WardrobeLook.Baby.CURL, WardrobeLook.Baby.find("baby"));
        assertEquals(WardrobeLook.Baby.BLOND, WardrobeLook.Baby.find("baby_blond"));
        assertEquals(WardrobeLook.Baby.TUFTS, WardrobeLook.Baby.find("baby_tufts"));
        assertEquals(WardrobeLook.Baby.SIDE_PART, WardrobeLook.Baby.find("baby_side_part"));
        assertEquals(WardrobeLook.Baby.TWIN_BRAIDS, WardrobeLook.Baby.find("baby_twin_braids"));
        assertNull(WardrobeLook.Baby.find("baby_unknown"));
    }

    @Test
    void crownOutfitHasSeparateBabyAndAdultLooks() {
        assertEquals(WardrobeLook.Baby.RAINBOW_CROWN, WardrobeLook.Baby.find("baby_rainbow_crown"));
        assertNull(WardrobeLook.decode("baby_rainbow_crown"));
        assertNull(WardrobeLook.Baby.find("rainbow_crown"));
        assertEquals("rainbow_crown", WardrobeLook.decode("rainbow_crown").outfitId());
        assertEquals("rainbow_crown", WardrobeLook.decode("rainbow_crown_female").outfitId());
    }
}
