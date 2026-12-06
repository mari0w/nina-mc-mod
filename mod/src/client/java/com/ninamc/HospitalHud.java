package com.ninamc;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

final class HospitalHud {
    private static final Identifier VIGNETTE = Platform.id("textures/gui/hospital/injury_vignette.png");

    private HospitalHud() {
    }

    static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.HOTBAR, Platform.id("hospital_injury"), (graphics, time) -> {
            var client = Minecraft.getInstance();
            var player = client.player;
            if (HospitalRecovery.isPatient(player) && !player.isSleeping() && !player.isSpectator()
                && client.options.getCameraType().isFirstPerson()) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, 0, 0, 0, 0,
                    graphics.guiWidth(), graphics.guiHeight(), 256, 256, 256, 256);
            }
        });
    }
}
