package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class ChainBreakingTest {
    @Test
    void countsTheOriginalAndStopsAtTheNearestBlocksWithoutRevisitingAnyPosition() {
        var neighbors = Map.of(
            "root", List.of("left", "right"),
            "left", List.of("left two", "root", "right"),
            "right", List.of("left two", "root")
        );
        var attempts = new ArrayList<String>();

        int broken = ChainBreaking.breakConnected("root", 4,
            pos -> neighbors.getOrDefault(pos, List.of()),
            () -> true, attempts::add);

        assertEquals(List.of("left", "right", "left two"), attempts);
        assertEquals(4, broken);
    }

    @Test
    void stopsAtProtectedOrDifferentBlocksAndDoesNotSpendTheLimitOnFailedAttempts() {
        var neighbors = Map.of(
            "root", List.of("covered", "other type", "ore"),
            "covered", List.of("unreachable ore"),
            "ore", List.of("another ore", "root")
        );
        var attempts = new ArrayList<String>();

        int broken = ChainBreaking.breakConnected("root", 10, pos -> neighbors.getOrDefault(pos, List.of()),
            () -> true, pos -> {
                attempts.add(pos);
                return pos.equals("ore") || pos.equals("another ore");
            });

        assertEquals(List.of("covered", "other type", "ore", "another ore"), attempts);
        assertEquals(3, broken);
    }

    @Test
    void disablesExtraBreaksAtOneAndStopsWhenTheToolRunsOut() {
        var attempts = new ArrayList<Integer>();
        assertEquals(1, ChainBreaking.breakConnected(0, 1, pos -> List.of(1, 2),
            () -> true, attempts::add));
        assertEquals(List.of(), attempts);

        int broken = ChainBreaking.breakConnected(0, 32, pos -> List.of(pos + 1),
            () -> attempts.size() < 3, attempts::add);
        assertEquals(List.of(1, 2, 3), attempts);
        assertEquals(4, broken);
    }

    @Test
    void boundsNeighborChecksWhenThereAreMoreBlocksThanTheHardLimit() {
        var attempts = new ArrayList<Integer>();
        int broken = ChainBreaking.breakConnected(0, Settings.MAX_CHAIN_LIMIT, pos -> List.of(pos - 1, pos + 1),
            () -> true, attempts::add);

        assertEquals(128, broken);
        assertEquals(127, attempts.size());
    }
}
