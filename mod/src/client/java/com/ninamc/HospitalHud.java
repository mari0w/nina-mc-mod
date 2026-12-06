package com.ninamc;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class HospitalHud {
    private static final Identifier VIGNETTE = Platform.id("textures/gui/hospital/injury_vignette.png");
    private static final int LABEL = 0xffeef5ef;
    private static final int SECONDARY = 0xffa9c0bc;
    private static final int BAR = 0xff71cbb2;
    private static int sample;
    private static int sampledAt;

    private HospitalHud() {
    }

    static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR, Platform.id("hospital_injury"), (graphics, time) -> {
            var client = Minecraft.getInstance();
            var player = client.player;
            if (!HospitalRecovery.isPatient(player) || player.isSleeping() || player.isSpectator()) {
                return;
            }
            if (client.options.getCameraType().isFirstPerson()) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, 0, 0, 0, 0,
                    graphics.guiWidth(), graphics.guiHeight(), 256, 256, 256, 256);
            }
            if (ClientPlatform.screen(client) instanceof HospitalDoctorScreen) {
                return;
            }
            int remaining = remaining(client);
            int x = 12;
            int y = 12;
            int width = Math.min(172, graphics.guiWidth() - 24);
            graphics.fill(x, y, x + width, y + 35, 0xde152729);
            graphics.fill(x, y, x + 2, y + 35, remaining > 0 ? BAR : 0xffcc817b);
            if (remaining > 0) {
                progress(graphics, client.font, x + 10, y + 7, width - 20, remaining);
            } else {
                graphics.text(client.font, HospitalClient.text("injured"), x + 10, y + 7, LABEL, false);
                graphics.text(client.font, HospitalClient.text("seek_doctor"), x + 10, y + 21, SECONDARY, false);
            }
        });
    }

    static int remaining(Minecraft client) {
        var player = client.player;
        int received = HospitalRecovery.treatmentLeft(player);
        if (player == null || received == 0) {
            sample = 0;
            return 0;
        }
        if (received != sample || player.tickCount < sampledAt) {
            sample = received;
            sampledAt = player.tickCount;
        }
        return Math.max(1, sample - (player.tickCount - sampledAt));
    }

    static void progress(GuiGraphicsExtractor graphics, Font font, int x, int y, int width, int ticks) {
        int duration = HospitalRecovery.TREATMENT_DURATION;
        int left = Math.clamp(ticks, 0, duration);
        var seconds = Component.translatable("nina_mc_mod.hospital.seconds_left", (left + 19) / 20);
        graphics.text(font, HospitalClient.text("treatment_active"), x, y, LABEL, false);
        graphics.text(font, seconds, x + width - font.width(seconds), y, SECONDARY, false);
        graphics.fill(x, y + 16, x + width, y + 21, 0xff304649);
        graphics.fill(x, y + 16, x + width * (duration - left) / duration, y + 21, BAR);
    }
}
