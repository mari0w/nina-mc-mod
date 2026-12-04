package com.ninamc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.ninamc.HotbarRefill;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @WrapOperation(method = "place", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
    private void nina$refillAfterPlacement(ItemStack placed, int amount, LivingEntity user, Operation<Void> consume,
                                           BlockPlaceContext context) {
        if (!(user instanceof ServerPlayer player) || context.getHand() != InteractionHand.MAIN_HAND
            || placed.getCount() != amount || player.getMainHandItem() != placed) {
            consume.call(placed, amount, user);
            return;
        }

        int slot = player.getInventory().getSelectedSlot();
        // An empty stack no longer exposes the item and components of the last block.
        ItemStack sample = placed.copy();
        consume.call(placed, amount, user);
        if (placed.isEmpty()) {
            HotbarRefill.afterPlacement(player, slot, sample);
        }
    }
}
