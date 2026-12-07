package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SlidePathTest {
    @Test
    void climbsFirstAndThenSlidesForwardToTheRunout() {
        for (var path : SlidePath.values()) {
            var first = path.at(0);
            assertFalse(first.sliding());
            double lastForward = first.forward();
            double lastDeck = first.deck();
            boolean sliding = false;
            for (int tick = 1; tick <= path.duration(); tick++) {
                var point = path.at(tick);
                assertTrue(point.feet() >= 0);
                assertTrue(point.forward() >= lastForward);
                assertTrue(Math.abs(point.feet() - path.at(tick - 1).feet()) < 0.26);
                assertTrue(!sliding || point.sliding());
                assertTrue(!sliding || point.deck() <= lastDeck);
                lastForward = point.forward();
                lastDeck = point.deck();
                sliding = point.sliding();
            }
            var end = path.at(path.duration());
            assertTrue(end.sliding());
            assertEquals(1.36 * path.depthScale, end.forward(), 1.0E-6);
            assertEquals(0.145 * path.heightScale, end.deck(), 1.0E-6);
            assertEquals(end, path.at(path.duration() + 1));
        }
        assertTrue(SlidePath.GARDEN.at(25).deck() > SlidePath.INDOOR.at(25).deck());
    }
}
