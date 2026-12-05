package com.ninamc.mixin;

import com.ninamc.NinaMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class NinaStorageChestChangeMixin {
    @Inject(method = "setChanged()V", at = @At("RETURN"))
    private void ninaRefreshStorageCatalogues(CallbackInfo ci) {
        if ((Object) this instanceof ChestBlockEntity chest && chest.getLevel() instanceof ServerLevel level
            && level.getServer().isSameThread()) {
            NinaMod.storageChestChanged(level, chest.getBlockPos());
        }
    }
}
