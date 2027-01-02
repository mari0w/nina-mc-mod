package com.ninamc.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.ninamc.NinaWorlds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
abstract class BedRespawnMixin {
    @WrapOperation(method = "findRespawnPositionAndUseSpawnBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/portal/TeleportTransition;missingRespawnBlock("
            + "Lnet/minecraft/server/level/ServerPlayer;"
            + "Lnet/minecraft/world/level/portal/TeleportTransition$PostTeleportTransition;)"
            + "Lnet/minecraft/world/level/portal/TeleportTransition;"))
    private TeleportTransition nina$respawnAtBed(ServerPlayer player, TeleportTransition.PostTeleportTransition after,
                                                 Operation<TeleportTransition> missing,
                                                 @Local ServerPlayer.RespawnConfig config, @Local ServerLevel level) {
        var bed = config.respawnData();
        if (config.forced()
            || !level.environmentAttributes().getValue(EnvironmentAttributes.BED_RULE, bed.pos()).canSetSpawn(level)) {
            return missing.call(player, after);
        }
        var pos = NinaWorlds.bedLanding(level, bed.pos(), player);
        return pos == null ? TeleportTransition.createDefault(player, after)
            : new TeleportTransition(level, pos, Vec3.ZERO, bed.yaw(), bed.pitch(), after);
    }
}
