package com.ninamc.mixin;

import com.ninamc.HospitalRecovery;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SleepStatus.class)
abstract class HospitalSleepStatusMixin {
    @ModifyVariable(method = {"update", "areEnoughDeepSleeping"}, at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayer> nina$excludeClinicalRest(List<ServerPlayer> players) {
        return players.stream().filter(player -> !HospitalRecovery.isClinicalRest(player)).toList();
    }
}
