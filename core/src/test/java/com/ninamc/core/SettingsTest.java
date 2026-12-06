package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ninamc.core.Settings.GamepadButton;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class SettingsTest {
    @Test
    void defaultsMatchBothKeyboardAndGamepadControls() {
        Settings settings = Settings.from(Settings.defaults());
        assertEquals(32, settings.chainLimit());
        assertEquals(256, settings.treeLimit());
        assertEquals("key.keyboard.r", settings.sortKey());
        assertEquals("key.keyboard.grave.accent", settings.chainKey());

        assertTrue(settings.sortGamepad().matches(Set.of(GamepadButton.LEFT_BUMPER, GamepadButton.RIGHT_BUMPER)::contains));
        assertFalse(settings.sortGamepad().matches(button -> button == GamepadButton.LEFT_BUMPER));
        assertFalse(settings.sortGamepad().matches(button -> button == GamepadButton.RIGHT_BUMPER));
        assertFalse(settings.sortGamepad().matches(button -> button == GamepadButton.RIGHT_THUMB));
        assertTrue(settings.gamepadControls().down(GamepadControls.Action.SNEAK, Set.of(GamepadButton.RIGHT_THUMB)));
        assertTrue(settings.chainGamepad().matches(button -> button == GamepadButton.B));
    }

    @Test
    void migratesExistingR3SortWhenItSharesTheSneakButton() {
        var values = new Properties();
        values.setProperty("sortGamepad", " right_thumb ");
        values.setProperty("gamepad.sneak", "RIGHT_THUMB");
        values.setProperty("sortKey", "key.keyboard.f");
        values.setProperty("chainGamepad", "X");

        assertEquals("LEFT_BUMPER+RIGHT_BUMPER", Settings.from(values).sortGamepad().propertyValue());
        values.setProperty("gamepad.layout", "controlify");
        Settings settings = Settings.from(values);
        assertEquals("LEFT_BUMPER+RIGHT_BUMPER", settings.sortGamepad().propertyValue());
        assertEquals("RIGHT_THUMB", settings.gamepadControls().binding(GamepadControls.Action.SNEAK).propertyValue());
        assertEquals("key.keyboard.f", settings.sortKey());
        assertEquals("X", settings.chainGamepad().propertyValue());
        assertEquals(settings, Settings.from(settings.toProperties()));
    }

    @Test
    void retainsNonconflictingBindingsAndChangesSavedAfterTheUpgrade() {
        var values = new Properties();
        values.setProperty("gamepad.layout", "controlify");
        values.setProperty("sortGamepad", "RIGHT_THUMB");
        values.setProperty("gamepad.sneak", "LEFT_THUMB");
        assertEquals("RIGHT_THUMB", Settings.from(values).sortGamepad().propertyValue());

        values.setProperty("gamepad.sneak", "RIGHT_THUMB");
        values.setProperty("sortGamepad", "NONE");
        assertEquals("NONE", Settings.from(values).sortGamepad().propertyValue());

        var saved = Settings.from(values).toProperties();
        saved.setProperty("sortGamepad", "RIGHT_THUMB");
        assertEquals("RIGHT_THUMB", Settings.from(saved).sortGamepad().propertyValue());
    }

    @Test
    void readsTheNewTreeLimitIndependentlyAndKeepsLegacyCustomLimits() {
        var values = new Properties();
        values.setProperty("chainLimit", "1");
        assertEquals(1, Settings.from(values).treeLimit());

        values.setProperty("treeLimit", " 190 ");
        Settings settings = Settings.from(values);
        assertEquals(1, settings.chainLimit());
        assertEquals(190, settings.treeLimit());
        assertEquals(settings, Settings.from(settings.toProperties()));

        values.setProperty("treeLimit", "400");
        assertEquals(256, Settings.from(values).treeLimit());
        values.setProperty("treeLimit", "0");
        assertEquals(1, Settings.from(values).treeLimit());
    }

    @Test
    void supportsCustomKeysButtonCombinationsAndDisablingButtons() {
        var values = new Properties();
        values.setProperty("chainLimit", " 12 ");
        values.setProperty("sortKey", " key.keyboard.f ");
        values.setProperty("chainKey", "key.keyboard.left.alt");
        values.setProperty("sortGamepad", "dpad_up + x");
        values.setProperty("chainGamepad", "none");
        Settings settings = Settings.from(values);

        assertEquals(12, settings.chainLimit());
        assertEquals("key.keyboard.f", settings.sortKey());
        assertEquals("key.keyboard.left.alt", settings.chainKey());
        assertTrue(settings.sortGamepad().matches(button -> button == GamepadButton.DPAD_UP || button == GamepadButton.X));
        assertFalse(settings.sortGamepad().matches(button -> button == GamepadButton.X));
        assertFalse(settings.chainGamepad().matches(button -> true));
    }

    @Test
    void clampsOutOfRangeLimitsAndFallsBackOnMalformedValues() {
        var values = new Properties();
        values.setProperty("chainLimit", "9999");
        assertEquals(128, Settings.from(values).chainLimit());
        values.setProperty("chainLimit", "-45");
        assertEquals(1, Settings.from(values).chainLimit());
        values.setProperty("chainLimit", "many");
        values.setProperty("sortGamepad", "X+");
        values.setProperty("chainGamepad", "UNKNOWN_BUTTON");

        Settings settings = Settings.from(values);
        assertEquals(32, settings.chainLimit());
        assertEquals("LEFT_BUMPER+RIGHT_BUMPER", settings.sortGamepad().propertyValue());
        assertTrue(settings.chainGamepad().matches(button -> button == GamepadButton.B));
    }

    @Test
    void readsTheMinimapToggleWithWhitespaceAndDefaultsToEnabled() {
        var values = new Properties();
        values.setProperty("minimapEnabled", " FALSE ");
        Settings settings = Settings.from(values);

        assertFalse(settings.minimapEnabled());
        assertTrue(Settings.from(new Properties()).minimapEnabled());
    }

    @Test
    void furnitureOutlineDefaultsToOffAndKeepsAnExplicitOptIn() {
        var values = new Properties();
        assertFalse(Settings.from(values).furnitureOutlineEnabled());
        values.setProperty("furnitureOutlineEnabled", " TRUE ");
        var settings = Settings.from(values).withLightLevelsEnabled(true);

        assertTrue(settings.furnitureOutlineEnabled());
        assertTrue(Settings.from(settings.toProperties()).furnitureOutlineEnabled());
        assertFalse(Settings.from(Settings.defaults()).furnitureOutlineEnabled());
    }

    @Test
    void friendlyFireDefaultsToOffAndKeepsAnExplicitOptIn() {
        assertFalse(Settings.from(Settings.defaults()).friendlyFireEnabled());
        assertFalse(Settings.from(new Properties()).friendlyFireEnabled());

        var values = new Properties();
        values.setProperty("friendlyFireEnabled", " TRUE ");
        var settings = Settings.from(values).withLightLevelsEnabled(true);
        assertTrue(settings.friendlyFireEnabled());
        assertTrue(Settings.from(settings.toProperties()).friendlyFireEnabled());
    }
}
