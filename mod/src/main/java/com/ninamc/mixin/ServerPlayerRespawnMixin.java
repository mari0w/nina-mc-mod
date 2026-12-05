package com.ninamc.mixin;

import com.ninamc.NinaMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerRespawnMixin {
    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private void nina$respawnAtDogBed(boolean alive, TeleportTransition.PostTeleportTransition post,
                                     CallbackInfoReturnable<TeleportTransition> callback) {
        var transition = NinaMod.findDogBedRespawn((ServerPlayer) (Object) this, post);
        if (transition != null) {
            callback.setReturnValue(transition);
        }
    }
}
