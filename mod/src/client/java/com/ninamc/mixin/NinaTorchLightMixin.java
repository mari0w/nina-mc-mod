package com.ninamc.mixin;

import com.ninamc.ClientTorchLight;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightEngine.class)
abstract class NinaTorchLightMixin {
    @Shadow @Final protected LightChunkGetter chunkSource;

    @Inject(method = "getLightValue", at = @At("RETURN"), cancellable = true)
    private void nina$addHeldTorchLight(BlockPos pos, CallbackInfoReturnable<Integer> callback) {
        if ((Object) this instanceof BlockLightEngine) {
            int torchLight = ClientTorchLight.at(chunkSource, pos);
            if (torchLight > callback.getReturnValueI()) {
                callback.setReturnValue(torchLight);
            }
        }
    }
}
