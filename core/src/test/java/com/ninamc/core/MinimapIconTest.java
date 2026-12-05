package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class MinimapIconTest {
    @Test
    void choosesRecognizableFacesForCommonEntities() {
        assertEquals(MinimapIcon.COW, MinimapIcon.forEntity("minecraft", "mooshroom", false));
        assertEquals(MinimapIcon.SHEEP, MinimapIcon.forEntity("minecraft", "sheep", false));
        assertEquals(MinimapIcon.PIG, MinimapIcon.forEntity("minecraft", "pig", false));
        assertEquals(MinimapIcon.CHICKEN, MinimapIcon.forEntity("minecraft", "chicken", false));
        assertEquals(MinimapIcon.CREEPER, MinimapIcon.forEntity("minecraft", "creeper", true));
        assertEquals(MinimapIcon.SKELETON, MinimapIcon.forEntity("minecraft", "stray", true));
    }

    @Test
    void usesCategoryIconsForUnknownEntitiesAndModdedNames() {
        assertEquals(MinimapIcon.ANIMAL, MinimapIcon.forEntity("minecraft", "cod", false));
        assertEquals(MinimapIcon.MONSTER, MinimapIcon.forEntity("minecraft", "warden", true));
        assertEquals(MinimapIcon.MONSTER, MinimapIcon.forEntity("example_mod", "sheep", true));
        assertEquals(MinimapIcon.ANIMAL, MinimapIcon.forEntity("example_mod", "skeleton", false));
    }

    @Test
    void framesFamiliarFacesAndFitsOtherCreaturesByTheirSize() {
        assertTrue(MinimapIcon.PLAYER.portraitScale() > 0);
        assertTrue(MinimapIcon.CHICKEN.portraitScale() > MinimapIcon.COW.portraitScale());
        assertTrue(MinimapIcon.CREEPER.portraitScale() > 0);
        assertEquals(0, MinimapIcon.SLIME.portraitScale());
        assertEquals(0, MinimapIcon.MONSTER.portraitScale());
    }
}
