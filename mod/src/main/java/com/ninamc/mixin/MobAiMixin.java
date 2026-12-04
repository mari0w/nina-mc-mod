package com.ninamc.mixin;

import com.ninamc.NinaMod;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobAiMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void nina$pauseParkedMountAi(CallbackInfo ci) {
        if (NinaMod.stopMountWandering((Mob) (Object) this)) {
            ci.cancel();
        }
    }
}
