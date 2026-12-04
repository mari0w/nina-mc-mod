package com.ninamc.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class ChestSorting {
    private ChestSorting() {
    }

    public interface Stacks<S> {
        boolean isEmpty(S stack);
        String itemId(S stack);
        boolean sameKind(S first, S second);
        int amount(S stack);
        int maxAmount(S stack);
        S withAmount(S stack, int amount);
        S empty();
    }

    public static <S> List<S> sort(List<S> slots, Stacks<S> stacks) {
        Map<String, List<Group<S>>> groupsById = new TreeMap<>();
        for (S stack : slots) {
            if (stacks.isEmpty(stack)) {
                continue;
            }
            List<Group<S>> groups = groupsById.computeIfAbsent(stacks.itemId(stack), id -> new ArrayList<>());
            Group<S> group = groups.stream()
                .filter(candidate -> stacks.sameKind(candidate.item, stack))
                .findFirst()
                .orElseGet(() -> {
                    Group<S> newGroup = new Group<>(stack);
                    groups.add(newGroup);
                    return newGroup;
                });
            group.total += stacks.amount(stack);
        }

        List<S> sorted = new ArrayList<>(slots.size());
        for (List<Group<S>> groups : groupsById.values()) {
            for (Group<S> group : groups) {
                int maxAmount = stacks.maxAmount(group.item);
                while (group.total > 0) {
                    if (sorted.size() == slots.size()) {
                        return slots;
                    }
                    int amount = Math.min(group.total, maxAmount);
                    sorted.add(stacks.withAmount(group.item, amount));
                    group.total -= amount;
                }
            }
        }
        while (sorted.size() < slots.size()) {
            sorted.add(stacks.empty());
        }
        return sorted;
    }

    private static final class Group<S> {
        private final S item;
        private int total;

        private Group(S item) {
            this.item = item;
        }
    }
}
