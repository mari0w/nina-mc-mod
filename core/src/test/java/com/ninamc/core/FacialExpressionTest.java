package com.ninamc.core;

import static com.ninamc.core.FacialExpression.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FacialExpressionTest {
    @Test
    void cyclesEverySelectionAndReturnsToNormal() {
        var state = new FacialExpression.State();
        assertEquals(NORMAL, state.visible(false, false));
        assertEquals(HAPPY, state.cycle());
        assertEquals(SAD, state.cycle());
        assertEquals(NORMAL, state.cycle());
        for (var expression : FacialExpression.values()) {
            assertEquals(expression, FacialExpression.fromId(expression.ordinal()));
        }
        assertEquals(NORMAL, FacialExpression.fromId(-1));
        assertEquals(NORMAL, FacialExpression.fromId(3));
    }

    @Test
    void damageOverridesManualSelectionAndRestartsTheCountdown() {
        var state = new FacialExpression.State();
        state.cycle();
        assertEquals(SAD, state.tick(true, false, false));
        for (int i = 0; i < State.INJURY_TICKS - 1; i++) {
            assertEquals(SAD, state.tick(false, false, false));
        }
        assertEquals(SAD, state.tick(true, false, false));
        assertEquals(SAD, state.cycle());
        assertEquals(NORMAL, state.cycle());
        assertEquals(HAPPY, state.cycle());
        for (int i = 0; i < State.INJURY_TICKS - 1; i++) {
            assertEquals(SAD, state.tick(false, false, false));
        }
        assertEquals(HAPPY, state.tick(false, false, false));
    }

    @Test
    void deathAndHospitalTreatmentOverrideUntilRecovery() {
        var state = new FacialExpression.State();
        state.cycle();
        assertEquals(SAD, state.tick(false, true, false));
        assertEquals(SAD, state.tick(false, false, true));
        assertEquals(HAPPY, state.tick(false, false, false));
        assertEquals(NORMAL, new FacialExpression.State().visible(false, false));
    }

    @Test
    void gazeFollowsHorizontalHeadRotation() {
        assertEquals(Gaze.LEFT, Gaze.fromHeadYaw(-30));
        assertEquals(-1, Gaze.LEFT.direction());
        assertEquals(Gaze.CENTER, Gaze.fromHeadYaw(-12));
        assertEquals(0, Gaze.CENTER.direction());
        assertEquals(Gaze.CENTER, Gaze.fromHeadYaw(12));
        assertEquals(Gaze.RIGHT, Gaze.fromHeadYaw(30));
        assertEquals(1, Gaze.RIGHT.direction());
    }

    @Test
    void olderSettingsGetDefaultsAndNewBindingsPersist() {
        var original = Settings.from(new Properties());
        assertEquals("key.keyboard.v", original.expressionKey());
        var controls = original.gamepadControls();
        assertTrue(controls.down(GamepadControls.Action.CYCLE_EXPRESSION, Set.of(Settings.GamepadButton.B, Settings.GamepadButton.X)));
        assertFalse(controls.down(GamepadControls.Action.SWAP_HANDS, Set.of(Settings.GamepadButton.B, Settings.GamepadButton.X)));
        assertTrue(controls.down(GamepadControls.Action.SWAP_HANDS, Set.of(Settings.GamepadButton.X)));
        var properties = original.toProperties();
        properties.setProperty("expressionKey", "key.keyboard.k");
        properties.setProperty("gamepad.cycle_expression", "GUIDE");
        var changed = Settings.from(properties);
        assertEquals(changed, Settings.from(changed.toProperties()));
        assertEquals("key.keyboard.k", changed.expressionKey());
        assertTrue(changed.gamepadControls().down(GamepadControls.Action.CYCLE_EXPRESSION, Set.of(Settings.GamepadButton.GUIDE)));
    }
}
