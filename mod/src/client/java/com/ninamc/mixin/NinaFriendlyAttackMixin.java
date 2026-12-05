package com.ninamc.mixin;

import com.ninamc.XiaobaiDog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class NinaFriendlyAttackMixin {
    @Shadow public HitResult hitResult;
    @Shadow public LocalPlayer player;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void nina$skipFriendlyAttack(CallbackInfoReturnable<Boolean> callback) {
        if (player != null && !player.isSpectator()
            && hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof XiaobaiDog) {
            callback.setReturnValue(false);
        }
    }
}
