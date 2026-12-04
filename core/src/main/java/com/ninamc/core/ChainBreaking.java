package com.ninamc.core;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

public final class ChainBreaking {
    private ChainBreaking() {
    }

    public static <P> int breakConnected(P origin, int limit, Function<P, Iterable<P>> neighbors,
                                         BooleanSupplier canContinue, Predicate<P> tryBreak) {
        Queue<P> pending = new ArrayDeque<>();
        Set<P> visited = new HashSet<>();
        visited.add(origin);
        int broken = 1;

        if (limit > 1) {
            enqueueNeighbors(origin, neighbors, pending, visited);
        }

        while (broken < limit && !pending.isEmpty() && canContinue.getAsBoolean()) {
            P candidate = pending.remove();
            if (tryBreak.test(candidate)) {
                broken++;
                if (broken < limit) {
                    enqueueNeighbors(candidate, neighbors, pending, visited);
                }
            }
        }
        return broken;
    }

    private static <P> void enqueueNeighbors(P position, Function<P, Iterable<P>> neighbors,
                                            Queue<P> pending, Set<P> visited) {
        for (P neighbor : neighbors.apply(position)) {
            if (visited.add(neighbor)) {
                pending.add(neighbor);
            }
        }
    }
}
