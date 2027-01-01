package com.ninamc.mixin;

import dev.wroud.mc.worlds.command.WorldsCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldsCommands.class, remap = false)
abstract class NinaWorldCommandsMixin {
    @Inject(method = "register", at = @At("HEAD"), cancellable = true)
    private static void nina$menuOnly(CallbackInfo info) {
        info.cancel();
    }
}
