package com.ninamc;

import com.ninamc.core.FacialExpression;
import com.ninamc.core.FacialExpression.Gaze;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WardrobeFaceTest {
    private static final String DIRECTORY = "/assets/nina_mc_mod/textures/entity/wardrobe/";

    @Test
    void allBabyAndStandardOutfitsHaveDistinctExpressionsAndGaze() throws IOException {
        for (var baby : WardrobeLook.Baby.ALL) {
            verify(baby.id(), read(baby.id()));
        }
        for (String outfit : WardrobeLook.OUTFITS) {
            verify(outfit, read(outfit));
            verify(outfit + "_female", read(outfit + "_female"));
        }
    }

    @Test
    void customFaceStylesWorkWithAllSkinTones() throws IOException {
        var atlas = read("features_faces");
        for (int body = 0; body < 2; body++) {
            for (int tone = 0; tone < 4; tone++) {
                for (int style = 0; style < 4; style++) {
                    var look = WardrobeLook.DEFAULT.with(WardrobeLook.Field.BODY, body)
                        .with(WardrobeLook.Field.FACE, style).with(WardrobeLook.Field.SKIN_TONE, tone);
                    var face = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
                    face.setRGB(0, 0, 256, 64, atlas.getRGB(tone * 256, (body * 4 + style) * 64, 256, 64, null, 0, 256), 0, 256);
                    verify(look.id(), face);
                }
            }
        }
    }

    private static void verify(String id, BufferedImage source) {
        var normal = painted(source, id, FacialExpression.NORMAL, Gaze.CENTER);
        var happy = painted(source, id, FacialExpression.HAPPY, Gaze.CENTER);
        var sad = painted(source, id, FacialExpression.SAD, Gaze.CENTER);
        var left = painted(source, id, FacialExpression.NORMAL, Gaze.LEFT);
        var right = painted(source, id, FacialExpression.NORMAL, Gaze.RIGHT);
        assertNotEquals(hash(normal), hash(happy), id);
        assertNotEquals(hash(happy), hash(sad), id);
        assertNotEquals(hash(normal), hash(sad), id);
        assertNotEquals(hash(left), hash(right), id);
        // Eyes move, but the mouth and the other five faces of the head do not.
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 256; x++) {
                if (x < 32 || x >= 64 || y < 32 || y >= 64) {
                    assertEquals(source.getRGB(x, y), sad.getRGB(x, y), id);
                }
            }
        }
        assertArrayEquals(left.getRGB(32, 57, 32, 7, null, 0, 32), right.getRGB(32, 57, 32, 7, null, 0, 32), id);
    }

    private static int hash(BufferedImage image) {
        return java.util.Arrays.hashCode(image.getRGB(32, 32, 32, 32, null, 0, 32));
    }

    private static BufferedImage painted(BufferedImage source, String id, FacialExpression expression, Gaze gaze) {
        var image = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 256, 256, source.getRGB(0, 0, 256, 256, null, 0, 256), 0, 256);
        WardrobeFace.paint(new WardrobeFace.Pixels() {
            public int get(int x, int y) { return image.getRGB(32 + x, 32 + y); }
            public void set(int x, int y, int argb) { image.setRGB(32 + x, 32 + y, argb); }
        }, id, expression, gaze);
        return image;
    }

    private static BufferedImage read(String name) throws IOException {
        try (var stream = WardrobeFaceTest.class.getResourceAsStream(DIRECTORY + name + ".png")) {
            assertNotNull(stream, name);
            return ImageIO.read(stream);
        }
    }
}
