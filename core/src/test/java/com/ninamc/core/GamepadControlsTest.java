package com.ninamc.core;

import static com.ninamc.core.GamepadControls.Action.*;
import static com.ninamc.core.Settings.GamepadButton.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GamepadControlsTest {
    @Test
    void usesFamiliarDefaultsWhenLoadingAnExistingConfiguration() {
        var controls = Settings.from(new Properties()).gamepadControls();
        assertTrue(controls.enabled());
        assertTrue(controls.rumbleEnabled());
        assertTrue(controls.down(JUMP, Set.of(A)));
        assertTrue(controls.down(ATTACK, Set.of(RIGHT_TRIGGER)));
        assertTrue(controls.down(USE, Set.of(LEFT_TRIGGER)));
        assertTrue(controls.down(INVENTORY, Set.of(Y)));
        assertTrue(controls.down(PREVIOUS_SLOT, Set.of(LEFT_BUMPER)));
        assertFalse(controls.down(JUMP, Set.of(B)));
    }

    @Test
    void prefersThePerspectiveChordToOpeningInventory() {
        var controls = Settings.from(new Properties()).gamepadControls();
        assertTrue(controls.down(PERSPECTIVE, Set.of(DPAD_UP, Y)));
        assertFalse(controls.down(INVENTORY, Set.of(DPAD_UP, Y)));
        assertTrue(controls.down(INVENTORY, Set.of(Y, B)));
    }

    @Test
    void settingsRoundTripCustomAndClearedGamepadMappings() {
        var properties = new Properties();
        properties.setProperty("gamepad.enabled", "false");
        properties.setProperty("gamepad.rumble", " FALSE ");
        properties.setProperty("gamepad.jump", "BACK+A");
        properties.setProperty("gamepad.attack", "invalid");
        properties.setProperty("gamepad.pause", "NONE");
        var settings = Settings.from(properties);
        var reloaded = Settings.from(settings.toProperties());
        assertEquals(settings, reloaded);
        assertFalse(reloaded.gamepadControls().enabled());
        assertFalse(reloaded.gamepadControls().rumbleEnabled());
        assertFalse(reloaded.gamepadControls().down(JUMP, Set.of(A)));
        assertTrue(reloaded.gamepadControls().down(JUMP, Set.of(A, BACK)));
        assertTrue(reloaded.gamepadControls().down(ATTACK, Set.of(RIGHT_TRIGGER)));
        assertFalse(reloaded.gamepadControls().down(PAUSE, Set.of(START)));
    }

    @Test
    void filtersDriftAndKeepsAnalogRangeWithoutFasterDiagonals() {
        var centered = GamepadInput.Stick.filtered(0.09f, -0.09f);
        assertFalse(new GamepadInput(Set.of(), centered, centered).active());
        assertTrue(new GamepadInput(Set.of(A), centered, centered).active());
        var half = GamepadInput.Stick.filtered(0, -0.59f);
        assertEquals(-0.5, half.y(), 0.001);
        assertTrue(new GamepadInput(Set.of(), centered, half).active());
        assertTrue(new GamepadInput(Set.of(), half, centered).active());
        var diagonal = GamepadInput.Stick.filtered(1, 1);
        assertEquals(1, Math.hypot(diagonal.x(), diagonal.y()), 0.001);
    }

    @Test
    void aSharedBumperOnlySwitchesSlotsAfterAnUninterruptedTap() {
        var tap = new GamepadInput.SlotTap();
        assertFalse(tap.update(true, false));
        assertTrue(tap.update(false, false));
        assertFalse(tap.update(false, false));
        tap.update(true, false);
        assertFalse(tap.update(false, true));
        tap.update(true, false);
        tap.update(true, true);
        assertFalse(tap.update(false, false));
        for (int tick = 0; tick < 6; tick++) {
            tap.update(true, false);
        }
        assertFalse(tap.update(false, false));
        tap.update(true, false);
        tap.reset();
        assertFalse(tap.update(false, false));
    }
}
