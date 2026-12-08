package com.ninamc.mixin;

import com.ninamc.NinaClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
abstract class NinaClientBlockChangeMixin {
    @Inject(method = "updatePOIOnBlockStateChange", at = @At("TAIL"))
    private void nina$notifyClientEffects(BlockPos pos, BlockState previous, BlockState current, CallbackInfo info) {
        if ((Object) this instanceof ClientLevel level) {
            NinaClient.onClientBlockChanged(level, pos, previous, current);
        }
    }
}
