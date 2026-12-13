package com.ninamc.core;

import static com.ninamc.core.MinimapGrid.SAMPLES;

public final class MinimapOverlap {
    private static final int RIM = 2;
    private static final int FILTER_MARGIN = 3;
    private static final int[] COPY_INSETS = insets(RIM + FILTER_MARGIN);
    private static final int[] SKIP_INSETS = insets(RIM + 2 * FILTER_MARGIN);

    private final int dx;
    private final int dz;

    public MinimapOverlap(MinimapGrid previous, MinimapGrid current) {
        dx = current.west() - previous.west();
        dz = current.north() - previous.north();
    }

    public int previousPixel(int x, int z) {
        return intersects(x, z, COPY_INSETS) ? (z + dz) * SAMPLES + x + dx : -1;
    }

    public boolean skipSample(int x, int z) {
        return intersects(x, z, SKIP_INSETS);
    }

    private boolean intersects(int x, int z, int[] insets) {
        int oldZ = z + dz;
        if (oldZ < 0 || oldZ >= SAMPLES) {
            return false;
        }
        int oldX = x + dx;
        return x >= insets[z] && x < SAMPLES - insets[z]
                && oldX >= insets[oldZ] && oldX < SAMPLES - insets[oldZ];
    }

    private static int[] insets(int inset) {
        int[] margins = new int[SAMPLES];
        double center = SAMPLES / 2.0;
        for (int z = 0; z < SAMPLES; z++) {
            int x = 0;
            while (x < SAMPLES / 2 && Math.hypot(x + 0.5 - center, z + 0.5 - center) > center - inset) {
                x++;
            }
            margins[z] = x;
        }
        return margins;
    }
}
