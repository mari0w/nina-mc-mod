package com.ninamc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.ninamc.HotbarRefill;
import com.ninamc.NinaMod;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
abstract class BlockDropsMixin {
    @WrapOperation(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;"
        + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;"
        + "Lnet/minecraft/world/item/ItemStack;)V",
        at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private static void nina$collectChainDrops(List<ItemStack> drops, Consumer<ItemStack> spawn, Operation<Void> original,
                                               BlockState state, Level world, BlockPos pos, BlockEntity blockEntity,
                                               Entity breaker, ItemStack tool) {
        if (breaker instanceof ServerPlayer player && world instanceof ServerLevel level
            && NinaMod.collectsChainDrops(player, level, state, blockEntity, tool)) {
            if (!drops.isEmpty()) {
                HotbarRefill.refillBrokenToolBeforePickup(player);
            }
            Consumer<ItemStack> collect = drop -> {
                var item = drop.getItem();
                int count = drop.getCount();
                player.getInventory().add(drop);
                int collected = count - drop.getCount();
                if (collected > 0) {
                    player.awardStat(Stats.ITEM_PICKED_UP.get(item), collected);
                }
                spawn.accept(drop);
            };
            original.call(drops, collect);
        } else {
            original.call(drops, spawn);
        }
    }
}
