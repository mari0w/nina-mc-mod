package com.ninamc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import javax.imageio.ImageIO;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

final class WaystoneEffectsTest {
    @Test
    void chargeShowsTwoSecondsAndFillsAsTimeDecreases() {
        assertProgress(40, 0, "2.0");
        assertProgress(20, 5, "1.0");
        assertProgress(4, 9, "0.2");
        assertProgress(0, 10, "0.0");
    }

    @Test
    void crystalShellIsTranslucentAndItsInnerLightIsOpaque() throws IOException {
        String texture = "/assets/nina_mc_mod/textures/block/waystone_";
        try (var shell = getClass().getResourceAsStream(texture + "pearl.png");
             var core = getClass().getResourceAsStream(texture + "core.png")) {
            assertNotNull(shell);
            assertNotNull(core);
            int shellOpacity = ImageIO.read(shell).getRGB(16, 16) >>> 24;
            assertTrue(shellOpacity > 0 && shellOpacity < 255);
            assertEquals(255, ImageIO.read(core).getRGB(16, 16) >>> 24);
        }
    }

    private static void assertProgress(int remaining, int filled, String seconds) {
        var contents = (TranslatableContents) WaystoneEffects.progressMessage(remaining).getContents();
        var parts = contents.getArgs();
        assertEquals("nina_mc_mod.waystone.charging", contents.getKey());
        assertEquals("■".repeat(filled), ((Component) parts[0]).getString());
        assertEquals("■".repeat(10 - filled), ((Component) parts[1]).getString());
        assertEquals(seconds, parts[2]);
    }
}
