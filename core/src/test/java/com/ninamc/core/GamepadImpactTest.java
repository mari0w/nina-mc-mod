package com.ninamc.core;

import static com.ninamc.core.GamepadImpact.FALL;
import static com.ninamc.core.GamepadImpact.HIT;
import static com.ninamc.core.GamepadImpact.NONE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GamepadImpactTest {
    @Test
    void onlyCombatAndFallsHaveAnImpact() {
        assertEquals(NONE, GamepadImpact.forDamage(false, false));
        assertEquals(HIT, GamepadImpact.forDamage(false, true));
        assertEquals(FALL, GamepadImpact.forDamage(true, false));
        assertEquals(FALL, GamepadImpact.forDamage(true, true));
    }

    @Test
    void fallsHaveAStrongerPulseAndBothPulsesStayShort() {
        assertTrue(HIT.lowFrequency() > 0 && HIT.highFrequency() > 0);
        assertTrue(FALL.lowFrequency() > HIT.lowFrequency());
        assertTrue(FALL.highFrequency() > HIT.highFrequency());
        assertTrue(HIT.durationMillis() > 0 && HIT.durationMillis() < FALL.durationMillis());
        assertTrue(FALL.durationMillis() <= 150);
    }
}
