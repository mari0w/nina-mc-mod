package com.ninamc.mixin;

import com.ninamc.NinaMod;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class EntityDismountMixin {
    @Inject(method = "removePassenger", at = @At("RETURN"))
    private void nina$parkDismountedMount(Entity passenger, CallbackInfo ci) {
        NinaMod.onDismount((Entity) (Object) this, passenger);
    }
}
