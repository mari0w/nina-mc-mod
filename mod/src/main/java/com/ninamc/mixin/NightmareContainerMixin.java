package com.ninamc.mixin;

import com.ninamc.NightmareConnection;
import com.ninamc.NightmarePlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundTeleportToEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class NightmareContainerMixin implements NightmareConnection {
    @Shadow public ServerPlayer player;

    @Override
    @Invoker("restartClientLoadTimerAfterRespawn")
    public abstract void nina$awaitDreamTerrain();

    @Inject(method = "handleTeleportToEntityPacket", at = @At("HEAD"), cancellable = true)
    private void nina$keepDreamSpectatorsInArena(ServerboundTeleportToEntityPacket packet, CallbackInfo callback) {
        if (player.level().getServer().isSameThread() && player.isSpectator()
            && ((NightmarePlayer) player).nina$getDreamEscrow() != null && packet.getEntity(player.level()) == null) {
            callback.cancel();
        }
    }

    @Inject(method = "handleContainerClick", at = @At("HEAD"), cancellable = true)
    private void nina$lockDreamInventory(ServerboundContainerClickPacket packet, CallbackInfo callback) {
        if (player.level().getServer().isSameThread() && ((NightmarePlayer) player).nina$getDreamEscrow() != null) {
            player.containerMenu.sendAllDataToRemote();
            callback.cancel();
        }
    }
}
