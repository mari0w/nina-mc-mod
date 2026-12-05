package com.ninamc;

public interface InventoryTrashTarget {
    Area ninaTrashArea();

    record Area(int x, int y) {
        public static final int WIDTH = 24;
        public static final int HEIGHT = 22;

        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseX < x + WIDTH && mouseY >= y && mouseY < y + HEIGHT;
        }

        int centerX() {
            return x + WIDTH / 2;
        }

        int centerY() {
            return y + HEIGHT / 2;
        }
    }
}
