package com.ninamc.mixin;

import com.ninamc.BabyBlanket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class BabyBlanketPickupMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void ninaOnlyBabiesPickUpBlankets(Player player, CallbackInfo callback) {
        if (player instanceof ServerPlayer viewer && ((ItemEntity) (Object) this).getItem().is(BabyBlanket.ITEM)
            && !BabyBlanket.canCarry(viewer)) {
            callback.cancel();
        }
    }
}
