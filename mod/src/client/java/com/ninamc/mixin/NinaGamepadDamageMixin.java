package com.ninamc.mixin;

import com.ninamc.NinaClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class NinaGamepadDamageMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void nina$rumbleOnDamage(ClientboundDamageEventPacket packet, CallbackInfo info) {
        NinaClient.controllerDamaged(Minecraft.getInstance(), packet);
    }
}
