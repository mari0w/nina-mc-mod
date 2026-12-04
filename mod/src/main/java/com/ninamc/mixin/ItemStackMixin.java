package com.ninamc.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.ninamc.HotbarRefill;
import com.ninamc.ItemStackLimits;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    @Inject(method = "<init>(Lnet/minecraft/core/Holder;ILnet/minecraft/core/component/DataComponentPatch;)V",
        at = @At("RETURN"))
    private void nina$preserveDurableItemLimit(Holder<Item> item, int count, DataComponentPatch components, CallbackInfo ci) {
        ItemStackLimits.preserveDurableItemLimit((ItemStack) (Object) this, components);
    }

    @WrapMethod(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;"
        + "Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V")
    private void nina$refillAfterBreak(int amount, ServerLevel level, ServerPlayer player, Consumer<?> onBreak,
                                       Operation<Void> hurt) {
        ItemStack stack = (ItemStack) (Object) this;
        if (player == null || amount <= 0 || stack.isEmpty() || player.getMainHandItem() != stack) {
            hurt.call(amount, level, player, onBreak);
            return;
        }

        int slot = player.getInventory().getSelectedSlot();
        Item item = stack.getItem();
        hurt.call(amount, level, player, onBreak);
        if (stack.isEmpty()) {
            HotbarRefill.afterToolBreak(player, slot, item);
        }
    }
}
