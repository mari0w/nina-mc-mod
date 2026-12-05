package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ninamc.core.InputState.Actions;
import org.junit.jupiter.api.Test;

final class InputStateTest {
    @Test
    void sortsOncePerPressAndUsesTheCurrentlyOpenChest() {
        var input = new InputState();
        assertEquals(new Actions(18, null), input.update(true, false, 18, false));
        assertEquals(new Actions(null, null), input.update(true, false, 18, false));
        assertEquals(new Actions(null, null), input.update(false, false, 18, false));
        assertEquals(new Actions(19, null), input.update(true, false, 19, false));
    }

    @Test
    void openingAChestWhileHoldingSortDoesNotTriggerSorting() {
        var input = new InputState();
        assertEquals(new Actions(null, null), input.update(true, false, null, true));
        assertEquals(new Actions(null, null), input.update(true, false, 4, false));
    }

    @Test
    void sortsTheBackpackWithContainerZeroOncePerPress() {
        var input = new InputState();
        assertEquals(new Actions(null, null), input.update(true, false, null, true));
        assertEquals(new Actions(null, null), input.update(true, false, 0, false));
        assertEquals(new Actions(null, null), input.update(false, false, 0, false));
        assertEquals(new Actions(0, null), input.update(true, false, 0, false));
        assertEquals(new Actions(null, null), input.update(true, false, 0, false));
    }

    @Test
    void reportsHoldAndReleaseTransitionsOnlyWhilePlaying() {
        var input = new InputState();
        assertEquals(new Actions(null, null), input.update(false, true, null, false));
        assertEquals(new Actions(null, true), input.update(false, true, null, true));
        assertEquals(new Actions(null, null), input.update(false, true, null, true));
        assertEquals(new Actions(null, false), input.update(false, true, 3, false));
        assertEquals(new Actions(null, true), input.update(false, true, null, true));
        assertEquals(new Actions(null, false), input.update(false, false, null, true));
    }

    @Test
    void togglesLightLevelsOnlyOnNewInputWhilePlaying() {
        var input = new InputState();
        assertFalse(input.updateLightToggle(true, false, false));
        assertFalse(input.updateLightToggle(true, false, true));
        assertFalse(input.updateLightToggle(false, false, true));
        assertTrue(input.updateLightToggle(true, false, true));
        assertFalse(input.updateLightToggle(true, false, true));
        assertFalse(input.updateLightToggle(false, true, false));
        assertTrue(input.updateLightToggle(false, true, true));
    }
}
