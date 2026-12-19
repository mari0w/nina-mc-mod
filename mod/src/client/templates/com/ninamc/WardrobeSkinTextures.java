package com.ninamc;

import com.mojang.blaze3d.platform.NativeImage;
import com.ninamc.core.FacialExpression;
import com.ninamc.core.FacialExpression.Gaze;
import java.io.IOException;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.${identifier};

final class WardrobeSkinTextures {
    private static final String DIRECTORY = "textures/entity/wardrobe/";
    private static final int SIZE = 256;
    private static final int HEAD_HEIGHT = 64;
    private static final int CACHE_SIZE = 96;
    private static final LinkedHashMap<String, ${identifier}> REGISTERED = new LinkedHashMap<>(16, .75f, true);
    private static final int[] HAIR_COLORS = {0x302b37, 0x714531, 0xc9984d, 0xb75e87};
    private static final int[] SKIN_COLORS = {0xf1c4a8, 0xd8a27f, 0xad7552, 0x794b38};

    private WardrobeSkinTextures() {
    }

    static int swatch(WardrobeLook.Field field, int index) {
        return 0xFF000000 | (field == WardrobeLook.Field.HAIR_COLOR ? HAIR_COLORS[index] : SKIN_COLORS[index]);
    }

    static boolean prepare(String id, ${identifier} location) {
        return prepare(id, id, location, null, Gaze.CENTER);
    }

    static boolean prepare(String id, String variant, ${identifier} location, FacialExpression expression, Gaze gaze) {
        if (REGISTERED.get(variant) != null) {
            return true;
        }
        WardrobeLook look = WardrobeLook.decode(id);
        if (look == null && WardrobeLook.Baby.find(id) == null) {
            return false;
        }
        var client = Minecraft.getInstance();
        NativeImage composed = new NativeImage(SIZE, SIZE, false);
        try {
            if (!WardrobeLook.isCustom(id)) {
                try (var source = read(client, id)) {
                    if (source.getWidth() != SIZE || source.getHeight() != SIZE) {
                        throw new IOException("Unexpected wardrobe texture dimensions");
                    }
                    composed.copyFrom(source);
                }
                paint(composed, id, expression, gaze);
            } else {
                try (var outfit = read(client, look.outfitId()); var faces = read(client, "features_faces");
                     var hair = read(client, "features_hair")) {
                    if (outfit.getWidth() != SIZE || outfit.getHeight() != SIZE
                        || faces.getWidth() != SIZE * 4 || faces.getHeight() != HEAD_HEIGHT * 8
                        || hair.getWidth() != SIZE * 4 || hair.getHeight() != HEAD_HEIGHT * WardrobeLook.Field.HAIR.size()) {
                        throw new IOException("Unexpected wardrobe atlas dimensions");
                    }
                    composed.copyFrom(outfit);
                    int faceX = look.skinTone() * SIZE;
                    int faceY = (look.body() * 4 + look.face()) * HEAD_HEIGHT;
                    int hairX = look.hairColor() * SIZE;
                    int hairY = look.hair() * HEAD_HEIGHT;
                    for (int y = 0; y < HEAD_HEIGHT; y++) {
                        for (int x = 0; x < SIZE; x++) {
                            composed.setPixel(x, y, faces.getPixel(faceX + x, faceY + y));
                        }
                    }
                    paint(composed, id, expression, gaze);
                    // Preserve strands over the animated eyes, just as with the original face.
                    for (int y = 0; y < HEAD_HEIGHT; y++) {
                        for (int x = 0; x < SIZE; x++) {
                            int strand = hair.getPixel(hairX + x, hairY + y);
                            if ((strand >>> 24) != 0) {
                                composed.setPixel(x, y, strand);
                            }
                        }
                    }
                    shadeHands(composed, look.skinTone());
                }
            }
        } catch (IOException failure) {
            composed.close();
            NinaMod.LOGGER.warn("Could not compose wardrobe skin {}", variant, failure);
            return false;
        }
        var manager = client.getTextureManager();
        manager.register(location, new DynamicTexture(() -> "Nina wardrobe " + variant, composed));
        REGISTERED.put(variant, location);
        if (REGISTERED.size() > CACHE_SIZE) {
            manager.release(REGISTERED.pollFirstEntry().getValue());
        }
        return true;
    }

    private static void paint(NativeImage texture, String id, FacialExpression expression, Gaze gaze) {
        if (expression == null) {
            return;
        }
        WardrobeFace.paint(new WardrobeFace.Pixels() {
            public int get(int x, int y) {
                return texture.getPixel(32 + x, 32 + y);
            }

            public void set(int x, int y, int color) {
                texture.setPixel(32 + x, 32 + y, color);
            }
        }, id, expression, gaze);
    }

    static void clear() {
        var manager = Minecraft.getInstance().getTextureManager();
        REGISTERED.values().forEach(manager::release);
        REGISTERED.clear();
    }

    private static NativeImage read(Minecraft client, String name) throws IOException {
        try (var stream = client.getResourceManager().open(Platform.id(DIRECTORY + name + ".png"))) {
            return NativeImage.read(stream);
        }
    }

    private static void shadeHands(NativeImage texture, int skinTone) {
        if (skinTone == 1) {
            return;
        }
        int tone = SKIN_COLORS[skinTone];
        int redShift = (tone >> 16 & 255) - 216;
        int greenShift = (tone >> 8 & 255) - 162;
        int blueShift = (tone & 255) - 127;
        for (int arm = 0; arm < 2; arm++) {
            int startX = arm == 0 ? 160 : 128;
            int startY = arm == 0 ? 112 : 240;
            for (int y = startY; y < startY + 16; y++) {
                for (int x = startX; x < startX + 56; x++) {
                    int color = texture.getPixel(x, y);
                    int red = color >> 16 & 255;
                    int green = color >> 8 & 255;
                    int blue = color & 255;
                    if ((color >>> 24) != 0 && red - green >= 14 && green - blue >= 12) {
                        texture.setPixel(x, y, color & 0xFF000000
                            | Math.clamp(red + redShift, 0, 255) << 16
                            | Math.clamp(green + greenShift, 0, 255) << 8
                            | Math.clamp(blue + blueShift, 0, 255));
                    }
                }
            }
        }
    }
}
