package com.ninamc.mixin;

import com.ninamc.HospitalRecovery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class HospitalSleepOverlayMixin {
    @Inject(method = "extractSleepOverlay", at = @At("HEAD"), cancellable = true)
    private void nina$keepHospitalViewVisible(CallbackInfo callback) {
        if (HospitalRecovery.isPatient(Minecraft.getInstance().player)) {
            callback.cancel();
        }
    }
}
