package com.ninamc.mixin;

import com.ninamc.CampusBall;
import com.ninamc.PlayerHandHolding;
import com.ninamc.XiaobaiBall;
import com.ninamc.XiaobaiDog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class NinaFriendlyAttackMixin {
    @Shadow public HitResult hitResult;
    @Shadow public LocalPlayer player;
    @Shadow public MultiPlayerGameMode gameMode;
    @Unique private boolean nina$interactionPress;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void nina$handleAttack(CallbackInfoReturnable<Boolean> callback) {
        nina$interactionPress = false;
        if (player == null || player.isSpectator()) {
            return;
        }
        if (hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player target
            && target != player && !player.isShiftKeyDown() && ClientPlayNetworking.canSend(PlayerHandHolding.Toggle.TYPE)) {
            nina$interactionPress = true;
            gameMode.stopDestroyBlock();
            ClientPlayNetworking.send(new PlayerHandHolding.Toggle(target.getId()));
            callback.setReturnValue(false);
        } else if (hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof CampusBall ball) {
            nina$interactionPress = true;
            gameMode.stopDestroyBlock();
            if (ball.isFootball() && ClientPlayNetworking.canSend(CampusBall.Kick.TYPE)) {
                ClientPlayNetworking.send(new CampusBall.Kick(ball.getId()));
            }
            callback.setReturnValue(false);
        } else if (XiaobaiBall.isHeldBy(player) && ClientPlayNetworking.canSend(XiaobaiBall.Throw.TYPE)) {
            nina$interactionPress = true;
            gameMode.stopDestroyBlock();
            player.connection.send(new ServerboundSetCarriedItemPacket(player.getInventory().getSelectedSlot()));
            ClientPlayNetworking.send(new XiaobaiBall.Throw(player.getYRot(), player.getXRot()));
            callback.setReturnValue(false);
        } else if (hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof XiaobaiDog) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void nina$holdInteractionAttack(boolean pressing, CallbackInfo callback) {
        if (!pressing) {
            nina$interactionPress = false;
        } else if (nina$interactionPress) {
            callback.cancel();
        }
    }
}
