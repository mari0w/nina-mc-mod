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
        assertTrue(controls.down(NEXT_SLOT, Set.of(RIGHT_BUMPER)));
        assertTrue(controls.down(DROP, Set.of(DPAD_DOWN)));
        assertTrue(controls.down(CHAT, Set.of(DPAD_UP)));
        assertTrue(controls.down(PERSPECTIVE, Set.of(BACK)));
        assertFalse(controls.down(DROP, Set.of(B)));
        assertFalse(controls.down(CHAT, Set.of(DPAD_RIGHT)));
        assertFalse(controls.down(JUMP, Set.of(B)));
        assertFalse(controls.down(TOGGLE_LIGHT_LEVELS, Set.of(B)));
        assertFalse(controls.down(TOGGLE_LIGHT_LEVELS, Set.of(DPAD_RIGHT)));
        assertTrue(controls.down(TOGGLE_LIGHT_LEVELS, Set.of(B, DPAD_RIGHT)));
    }

    @Test
    void prefersACustomPerspectiveChordToOpeningInventory() {
        var properties = new Properties();
        properties.setProperty("gamepad.perspective", "BACK+Y");
        var controls = Settings.from(properties).gamepadControls();
        assertTrue(controls.down(PERSPECTIVE, Set.of(BACK, Y)));
        assertFalse(controls.down(INVENTORY, Set.of(BACK, Y)));
        assertTrue(controls.down(INVENTORY, Set.of(Y, B)));
    }

    @Test
    void migratesTheOldDefaultsAndKeepsCustomOverrides() {
        var properties = new Properties();
        properties.setProperty("gamepad.drop", "B");
        properties.setProperty("gamepad.chat", "DPAD_RIGHT");
        properties.setProperty("gamepad.perspective", "Y + DPAD_UP");
        properties.setProperty("gamepad.jump", "RIGHT_BUMPER+A");
        properties.setProperty("sortGamepad", "Y+LEFT_BUMPER");
        properties.setProperty("chainGamepad", "LEFT_BUMPER");
        Settings migrated = Settings.from(properties);
        assertTrue(migrated.gamepadControls().down(DROP, Set.of(DPAD_DOWN)));
        assertTrue(migrated.gamepadControls().down(CHAT, Set.of(DPAD_UP)));
        assertTrue(migrated.gamepadControls().down(PERSPECTIVE, Set.of(BACK)));
        assertTrue(migrated.gamepadControls().down(JUMP, Set.of(RIGHT_BUMPER, A)));
        assertEquals("LEFT_BUMPER+RIGHT_BUMPER", migrated.sortGamepad().propertyValue());
        assertEquals("B", migrated.chainGamepad().propertyValue());

        var edited = migrated.toProperties();
        edited.setProperty("gamepad.drop", "B");
        edited.setProperty("sortGamepad", "LEFT_BUMPER+Y");
        edited.setProperty("chainGamepad", "NONE");
        Settings reloaded = Settings.from(edited);
        assertTrue(reloaded.gamepadControls().down(DROP, Set.of(B)));
        assertEquals("Y+LEFT_BUMPER", reloaded.sortGamepad().propertyValue());
        assertEquals("NONE", reloaded.chainGamepad().propertyValue());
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
