package com.ninamc.core;

public enum GamepadImpact {
    NONE(0, 0, 0), HIT(24_000, 13_000, 95), FALL(39_000, 17_000, 135);

    private final int lowFrequency;
    private final int highFrequency;
    private final int durationMillis;

    GamepadImpact(int lowFrequency, int highFrequency, int durationMillis) {
        this.lowFrequency = lowFrequency;
        this.highFrequency = highFrequency;
        this.durationMillis = durationMillis;
    }

    public static GamepadImpact forDamage(boolean fall, boolean hit) {
        if (fall) {
            return FALL;
        }
        return hit ? HIT : NONE;
    }

    public int lowFrequency() {
        return lowFrequency;
    }

    public int highFrequency() {
        return highFrequency;
    }

    public int durationMillis() {
        return durationMillis;
    }
}
