package com.ninamc.mixin;

import com.ninamc.NightmarePlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class NightmarePlayerMixin implements NightmarePlayer {
    @Unique
    private CompoundTag nina$dreamEscrow;

    @Override
    public CompoundTag nina$getDreamEscrow() {
        return nina$dreamEscrow;
    }

    @Override
    public void nina$setDreamEscrow(CompoundTag escrow) {
        nina$dreamEscrow = escrow;
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void nina$readDreamEscrow(ValueInput input, CallbackInfo callback) {
        nina$dreamEscrow = input.read("nina_nightmare", CompoundTag.CODEC).orElse(null);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void nina$saveDreamEscrow(ValueOutput output, CallbackInfo callback) {
        output.storeNullable("nina_nightmare", CompoundTag.CODEC, nina$dreamEscrow);
    }

    @Inject(method = "tickRegeneration", at = @At("HEAD"), cancellable = true)
    private void nina$pausePeacefulRegenerationInDreams(CallbackInfo callback) {
        if (nina$dreamEscrow != null) {
            callback.cancel();
        }
    }

    @Inject(method = "drop(Z)V", at = @At("HEAD"), cancellable = true)
    private void nina$lockDreamSword(boolean wholeStack, CallbackInfo callback) {
        if (nina$dreamEscrow != null) {
            callback.cancel();
        }
    }
}
