package com.ninamc;

import net.minecraft.util.Mth;

enum SlidePath {
    INDOOR(0.88, 1, 20, 19),
    GARDEN(1.43, 1.32, 28, 23);

    // The same normalized points are used by the generated chute model.
    private static final double LADDER = -1.23;
    private static final double CHUTE_START = -0.45;
    private static final double CHUTE_END = 0.925;
    private static final double RUNOUT = 1.36;
    private static final double PLATFORM = 1.52;
    private static final double BOTTOM = 0.145;
    static final double SEAT_HEIGHT = 0.72;
    private static final int STEP_ON = 9;
    final double heightScale;
    final double depthScale;
    private final int climbTicks;
    private final int slideTicks;

    SlidePath(double heightScale, double depthScale, int climbTicks, int slideTicks) {
        this.heightScale = heightScale;
        this.depthScale = depthScale;
        this.climbTicks = climbTicks;
        this.slideTicks = slideTicks;
    }

    int duration() {
        return climbTicks + STEP_ON + slideTicks;
    }

    Point at(int tick) {
        if (tick <= climbTicks) {
            double fraction = Math.clamp((double) tick / climbTicks, 0, 1);
            double y = Mth.lerp(fraction, 0.02, PLATFORM) * heightScale;
            return new Point(LADDER * depthScale, y, y, false);
        }
        int elapsed = tick - climbTicks;
        if (elapsed < STEP_ON) {
            double fraction = (double) elapsed / STEP_ON;
            double deck = PLATFORM * heightScale;
            return new Point(Mth.lerp(fraction, LADDER, CHUTE_START) * depthScale,
                deck - SEAT_HEIGHT * fraction, deck, false);
        }
        double t = Math.clamp((double) (elapsed - STEP_ON) / slideTicks, 0, 1);
        double forward = Mth.lerp(t * (0.58 + 0.42 * t), CHUTE_START, RUNOUT);
        double grade = Math.clamp((forward - CHUTE_START) / (CHUTE_END - CHUTE_START), 0, 1);
        double deck = Mth.lerp(grade, PLATFORM, BOTTOM) * heightScale;
        return new Point(forward * depthScale, Math.max(0.015, deck - SEAT_HEIGHT), deck, true);
    }

    record Point(double forward, double feet, double deck, boolean sliding) {}
}
