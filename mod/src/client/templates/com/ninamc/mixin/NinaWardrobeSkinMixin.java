package com.ninamc.mixin;

import com.ninamc.WardrobeClientSkin;
import net.minecraft.client.player.AbstractClientPlayer;
import ${wardrobeSkinPackage}.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
abstract class NinaWardrobeSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void ninaWardrobeSkin(CallbackInfoReturnable<PlayerSkin> info) {
        var player = (AbstractClientPlayer) (Object) this;
        info.setReturnValue(WardrobeClientSkin.resolve(player.getUUID(), info.getReturnValue()));
    }
}
