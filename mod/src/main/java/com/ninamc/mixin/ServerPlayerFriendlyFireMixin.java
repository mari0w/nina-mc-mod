package com.ninamc.mixin;

import com.ninamc.NinaMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerFriendlyFireMixin {
    @Inject(method = "canHarmPlayer", at = @At("HEAD"), cancellable = true)
    private void nina$checkFriendlyFire(Player other, CallbackInfoReturnable<Boolean> result) {
        if ((Object) this != other && !NinaMod.friendlyFireEnabled()) {
            result.setReturnValue(false);
        }
    }
}
