package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class GomokuGameTest {
    private final UUID black = UUID.randomUUID();
    private final UUID white = UUID.randomUUID();

    @Test
    void playersAlternateAndCannotOverwriteOrTakeAnOccupiedSide() {
        var game = new GomokuGame();
        assertFalse(game.play(black, -1));
        assertTrue(game.play(black, 112));
        assertFalse(game.play(black, 113));
        assertFalse(game.play(white, 112));
        assertTrue(game.play(white, 113));
        assertFalse(game.play(UUID.randomUUID(), 114));
        assertEquals(2, game.revision);
    }

    @Test
    void fiveWinsInEveryDirectionAndSurvivesReload() {
        for (int step : new int[]{1, 15, 16, 14}) {
            var game = new GomokuGame();
            for (int move = 0; move < 5; move++) {
                assertTrue(game.play(black, 37 + move * step));
                if (move < 4) {
                    assertEquals(0, game.outcome);
                    assertTrue(game.play(white, 210 + move));
                }
            }
            assertEquals(GomokuGame.BLACK, game.outcome);
            assertFalse(game.play(white, 214));
            var reloaded = new GomokuGame();
            reloaded.restore(game.board(), game.black, game.white, game.last, game.revision);
            assertEquals(game.outcome, reloaded.outcome);
            assertEquals(game.board(), reloaded.board());
            reloaded.reset();
            assertEquals(0, reloaded.moves);
            assertTrue(reloaded.play(white, 0));
        }
    }

    @Test
    void adjacentRowsDoNotFormOneLine() {
        var game = new GomokuGame();
        for (int i = 0; i < 5; i++) {
            assertTrue(game.play(black, 12 + i));
            if (i < 4) {
                assertTrue(game.play(white, 210 + i));
            }
        }
        assertEquals(0, game.outcome);
    }
}
