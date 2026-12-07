package com.ninamc;

import java.util.Arrays;
import java.util.UUID;

final class GomokuGame {
    static final int SIZE = 15;
    static final int CELLS = SIZE * SIZE;
    static final int BLACK = 1;
    static final int WHITE = 2;
    static final int DRAW = 3;
    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    final byte[] cells = new byte[CELLS];
    UUID black;
    UUID white;
    int moves;
    int outcome;
    int last = -1;
    int revision;

    int turn() {
        return (moves & 1) == 0 ? BLACK : WHITE;
    }

    boolean canPlay(UUID player) {
        UUID current = turn() == BLACK ? black : white;
        UUID opponent = turn() == BLACK ? white : black;
        return outcome == 0 && (current == null ? !player.equals(opponent) : player.equals(current));
    }

    boolean play(UUID player, int index) {
        if (index < 0 || index >= CELLS || cells[index] != 0 || !canPlay(player)) {
            return false;
        }
        int color = turn();
        if (color == BLACK) {
            black = player;
        } else {
            white = player;
        }
        cells[index] = (byte) color;
        last = index;
        moves++;
        revision++;
        if (wins(index, color)) {
            outcome = color;
        } else if (moves == CELLS) {
            outcome = DRAW;
        }
        return true;
    }

    void reset() {
        Arrays.fill(cells, (byte) 0);
        black = white = null;
        moves = outcome = 0;
        last = -1;
        revision++;
    }

    void restore(String board, UUID first, UUID second, int previousMove, int version) {
        reset();
        revision = version;
        if (board.length() != CELLS) {
            return;
        }
        for (int i = 0; i < CELLS; i++) {
            int color = board.charAt(i) - '0';
            if (color == BLACK || color == WHITE) {
                cells[i] = (byte) color;
                moves++;
            }
        }
        black = first;
        white = second;
        if (previousMove >= 0 && previousMove < CELLS && cells[previousMove] != 0) {
            last = previousMove;
            if (wins(last, cells[last])) {
                outcome = cells[last];
            }
        }
        if (outcome == 0 && moves == CELLS) {
            outcome = DRAW;
        }
    }

    String board() {
        var result = new StringBuilder(CELLS);
        for (byte cell : cells) {
            result.append((char) ('0' + cell));
        }
        return result.toString();
    }

    private boolean wins(int index, int color) {
        int x = index % SIZE;
        int z = index / SIZE;
        for (var direction : DIRECTIONS) {
            int dx = direction[0];
            int dz = direction[1];
            if (1 + count(x, z, dx, dz, color) + count(x, z, -dx, -dz, color) >= 5) {
                return true;
            }
        }
        return false;
    }

    private int count(int x, int z, int dx, int dz, int color) {
        int length = 0;
        for (x += dx, z += dz; x >= 0 && x < SIZE && z >= 0 && z < SIZE && cells[z * SIZE + x] == color; x += dx, z += dz) {
            length++;
        }
        return length;
    }
}
