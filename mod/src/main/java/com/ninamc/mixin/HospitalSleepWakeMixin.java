package com.ninamc.mixin;

import com.ninamc.HospitalRecovery;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class HospitalSleepWakeMixin {
    @Inject(method = "stopSleepInBed", at = @At("HEAD"), cancellable = true)
    private void nina$keepClinicalRest(boolean forcefulWakeUp, boolean updateLevelList, CallbackInfo callback) {
        // The server wakes all sleepers with these arguments when the night is skipped.
        if (!forcefulWakeUp && !updateLevelList && HospitalRecovery.isClinicalRest((ServerPlayer) (Object) this)) {
            callback.cancel();
        }
    }
}
