package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import org.junit.jupiter.api.Test;

final class ChestSortingTest {
    private static final Stack EMPTY = new Stack("", "", 0, 64);
    private static final ChestSorting.Stacks<Stack> ACCESS = new ChestSorting.Stacks<>() {
        @Override
        public boolean isEmpty(Stack stack) {
            return stack.count == 0;
        }

        @Override
        public String itemId(Stack stack) {
            return stack.id;
        }

        @Override
        public boolean sameKind(Stack first, Stack second) {
            return first.id.equals(second.id) && first.components.equals(second.components);
        }

        @Override
        public int amount(Stack stack) {
            return stack.count;
        }

        @Override
        public int maxAmount(Stack stack) {
            return stack.max;
        }

        @Override
        public Stack withAmount(Stack stack, int amount) {
            return new Stack(stack.id, stack.components, amount, stack.max);
        }

        @Override
        public Stack empty() {
            return EMPTY;
        }
    };

    @Test
    void combinesMatchingItemsSortsByIdAndMovesEmptySlotsToTheEnd() {
        var before = List.of(new Stack("iron", "", 32, 64), EMPTY, new Stack("apple", "", 8, 64),
            new Stack("iron", "", 40, 64), new Stack("iron", "", 5, 64), EMPTY);
        var expected = List.of(new Stack("apple", "", 8, 64), new Stack("iron", "", 64, 64),
            new Stack("iron", "", 13, 64), EMPTY, EMPTY, EMPTY);

        assertEquals(expected, ChestSorting.sort(before, ACCESS));
        assertEquals(expected, ChestSorting.sort(expected, ACCESS));
        assertEquals(32, before.getFirst().count);
    }

    @Test
    void keepsComponentsSeparateAndRespectsSixteenAndOneItemStackLimits() {
        var before = List.of(new Stack("banner", "blue", 7, 16), new Stack("banner", "red", 12, 16),
            new Stack("banner", "blue", 13, 16), new Stack("pickaxe", "named", 1, 1),
            new Stack("pickaxe", "named", 1, 1), EMPTY);
        var expected = List.of(new Stack("banner", "blue", 16, 16), new Stack("banner", "blue", 4, 16),
            new Stack("banner", "red", 12, 16), new Stack("pickaxe", "named", 1, 1),
            new Stack("pickaxe", "named", 1, 1), EMPTY);

        assertEquals(expected, ChestSorting.sort(before, ACCESS));
    }

    @Test
    void leavesAnEmptyChestAndAnOverfilledChestIntact() {
        assertEquals(List.of(EMPTY, EMPTY), ChestSorting.sort(List.of(EMPTY, EMPTY), ACCESS));

        var overfilled = List.of(new Stack("apple", "", 192, 64), EMPTY);
        assertSame(overfilled, ChestSorting.sort(overfilled, ACCESS));
    }

    private record Stack(String id, String components, int count, int max) {
    }
}
