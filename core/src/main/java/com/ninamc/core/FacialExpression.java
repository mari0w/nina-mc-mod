package com.ninamc.core;

/** Stable indices for the synchronized facial expression. */
public enum FacialExpression {
    NORMAL, HAPPY, SAD;

    public FacialExpression next() {
        return switch (this) {
            case NORMAL -> HAPPY;
            case HAPPY -> SAD;
            case SAD -> NORMAL;
        };
    }

    public static FacialExpression fromId(int id) {
        return switch (id) {
            case 1 -> HAPPY;
            case 2 -> SAD;
            default -> NORMAL;
        };
    }

    public enum Gaze {
        LEFT(-1), CENTER(0), RIGHT(1);

        private final int direction;

        Gaze(int direction) {
            this.direction = direction;
        }

        public int direction() {
            return direction;
        }

        public static Gaze fromHeadYaw(float yaw) {
            if (yaw < -12f) {
                return LEFT;
            }
            if (yaw > 12f) {
                return RIGHT;
            }
            return CENTER;
        }
    }

    /** Damage temporarily overrides, but does not replace, the manual selection. */
    public static final class State {
        public static final int INJURY_TICKS = 60;
        private FacialExpression selected = NORMAL;
        private int injuryTicks;

        public FacialExpression cycle() {
            selected = selected.next();
            return selected;
        }

        public FacialExpression tick(boolean hurt, boolean dead, boolean patient) {
            if (hurt) {
                injuryTicks = INJURY_TICKS;
            } else if (injuryTicks > 0) {
                injuryTicks--;
            }
            return visible(dead, patient);
        }

        public FacialExpression visible(boolean dead, boolean patient) {
            return dead || patient || injuryTicks > 0 ? SAD : selected;
        }
    }
}
