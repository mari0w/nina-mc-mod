package com.ninamc.mixin;

import com.ninamc.NinaWorlds;
import dev.wroud.mc.worlds.server.level.CustomServerLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Inject;

@Mixin(value = CustomServerLevel.class, remap = false)
abstract class NinaWorldSpawnMixin {
    @Inject(method = "getRespawnData", at = @At("HEAD"), cancellable = true)
    private void nina$spawn(CallbackInfoReturnable<LevelData.RespawnData> result) {
        var spawn = NinaWorlds.respawn((ServerLevel) (Object) this);
        if (spawn != null) {
            result.setReturnValue(spawn);
        }
    }
}
