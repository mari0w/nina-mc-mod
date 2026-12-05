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

    public static int water(int depth) {
        int shallow = 0x71a6b5;
        int deep = 0x426884;
        int amount = Math.clamp(depth, 1, 12) - 1;
        return (blendChannel(shallow >>> 16, deep >>> 16, amount) << 16)
            | (blendChannel(shallow >>> 8, deep >>> 8, amount) << 8)
            | blendChannel(shallow, deep, amount);
    }

    private static int blendChannel(int shallow, int deep, int amount) {
        return ((shallow & 255) * (11 - amount) + (deep & 255) * amount) / 11;
    }

    public static int smooth(int[] colors, byte[] materials, int width, int x, int z) {
        int center = z * width + x;
        byte material = materials[center];
        if (material == 0) {
            return colors[center];
        }

        int red = 0;
        int green = 0;
        int blue = 0;
        int totalWeight = 0;
        int east = Math.min(x + 1, width - 1);
        int south = Math.min(z + 1, colors.length / width - 1);
        for (int row = Math.max(z - 1, 0); row <= south; row++) {
            int rowWeight = row == z ? 2 : 1;
            for (int column = Math.max(x - 1, 0); column <= east; column++) {
                int sample = row * width + column;
                if (materials[sample] != material) {
                    continue;
                }
                int weight = column == x ? rowWeight * 2 : rowWeight;
                int color = colors[sample];
                red += ((color >>> 16) & 255) * weight;
                green += ((color >>> 8) & 255) * weight;
                blue += (color & 255) * weight;
                totalWeight += weight;
            }
        }
        return 0xff000000 | ((red / totalWeight) << 16) | ((green / totalWeight) << 8) | blue / totalWeight;
    }

    private static int channel(int color, int gray, int shade) {
        return Math.clamp((color * 85 + gray * 15) / 100 + shade, 0, 255);
    }
}
