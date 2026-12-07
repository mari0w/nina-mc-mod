package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class PianoMusicTest {
    @Test
    void permitsChordsAndLimitsRepeatedNotesBetweenServerTicks() {
        var performance = new PianoMusic.Performance();
        for (int note = 0; note < 10; note++) {
            assertTrue(performance.takeNote(100));
        }
        assertFalse(performance.takeNote(100));
        assertTrue(performance.takeNote(101));
        assertFalse(performance.takeNote(101));
        for (int note = 0; note < 10; note++) {
            assertTrue(performance.takeNote(200));
        }
        assertFalse(performance.takeNote(200));
    }
}
