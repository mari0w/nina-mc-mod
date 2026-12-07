package com.ninamc.mixin;

import com.ninamc.NightmarePlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
abstract class NightmareFoodMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void nina$freezeDreamHunger(ServerPlayer player, CallbackInfo callback) {
        if (((NightmarePlayer) player).nina$getDreamEscrow() != null) {
            callback.cancel();
        }
    }
}
