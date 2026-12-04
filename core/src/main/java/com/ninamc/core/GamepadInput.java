package com.ninamc.core;

import com.ninamc.core.Settings.GamepadButton;
import java.util.Set;

public record GamepadInput(Set<GamepadButton> buttons, Stick move, Stick look, boolean connected) {
    public static final GamepadInput EMPTY = new GamepadInput(Set.of(), Stick.ZERO, Stick.ZERO, false);

    public GamepadInput(Set<GamepadButton> buttons, Stick move, Stick look) {
        this(buttons, move, look, true);
    }

    public GamepadInput {
        buttons = Set.copyOf(buttons);
    }

    public boolean active() {
        return !buttons.isEmpty() || !move.equals(Stick.ZERO) || !look.equals(Stick.ZERO);
    }

    public record Stick(float x, float y) {
        static final Stick ZERO = new Stick(0, 0);
        private static final double DEAD_ZONE = 0.18;

        public static Stick filtered(float x, float y) {
            double length = Math.hypot(x, y);
            if (length <= DEAD_ZONE) {
                return ZERO;
            }
            double scale = (Math.min(length, 1) - DEAD_ZONE) / ((1 - DEAD_ZONE) * length);
            return new Stick((float) (x * scale), (float) (y * scale));
        }
    }

    public static final class SlotTap {
        private int ticks;
        private boolean consumed;

        public boolean update(boolean held, boolean interacting) {
            if (held) {
                ticks++;
                consumed |= interacting || ticks > 5;
                return false;
            }
            boolean tap = ticks > 0 && !consumed && !interacting;
            reset();
            return tap;
        }

        public void reset() {
            ticks = 0;
            consumed = false;
        }
    }
}
