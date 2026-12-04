package com.ninamc.core;

public final class MinimapPalette {
    private MinimapPalette() {
    }

    public static int terrain(int rgb, int height, int northHeight, boolean liquid, int caveDepth) {
        int elevation = liquid || northHeight == Integer.MIN_VALUE
            ? 0 : Math.clamp(height - northHeight, -4, 4) * 3;
        int shade = elevation - Math.clamp(caveDepth, 0, 16) * 2;
        int red = (rgb >> 16) & 255;
        int green = (rgb >> 8) & 255;
        int blue = rgb & 255;
        int gray = (red * 3 + green * 6 + blue) / 10;
        return 0xff000000 | (channel(red, gray, shade) << 16) | (channel(green, gray, shade) << 8)
            | channel(blue, gray, shade);
    }

    private static int channel(int color, int gray, int shade) {
        return Math.clamp((color * 85 + gray * 15) / 100 + shade, 0, 255);
    }
}
