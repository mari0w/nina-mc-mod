package com.ninamc;

final class WardrobeGrid {
    static final int COLUMNS = 3;
    static final int ROWS = 2;
    private final int size;
    private int selected;
    private int topRow;

    WardrobeGrid(int size, int selected) {
        this.size = size;
        select(selected);
    }

    int selected() {
        return selected;
    }

    int first() {
        return topRow * COLUMNS;
    }

    int last() {
        return Math.min(size, first() + COLUMNS * ROWS);
    }

    int topRow() {
        return topRow;
    }

    int totalRows() {
        return (size + COLUMNS - 1) / COLUMNS;
    }

    void select(int index) {
        selected = Math.clamp(index, 0, size - 1);
        int row = selected / COLUMNS;
        if (row < topRow) {
            topRow = row;
        } else if (row >= topRow + ROWS) {
            topRow = row - ROWS + 1;
        }
    }

    void move(int column, int row) {
        int selectedRow = selected / COLUMNS;
        int selectedColumn = selected % COLUMNS;
        int targetRow = Math.clamp(selectedRow + row, 0, totalRows() - 1);
        int targetColumn = Math.clamp(selectedColumn + column, 0, COLUMNS - 1);
        select(Math.min(size - 1, targetRow * COLUMNS + targetColumn));
    }

    void scroll(int rows) {
        topRow = Math.clamp(topRow + rows, 0, Math.max(0, totalRows() - ROWS));
    }
}
