package com.ninamc.mixin;

import com.ninamc.NinaWorlds;
import dev.wroud.mc.worlds.manager.group.WorldGroups;
import dev.wroud.mc.worlds.manager.group.WorldKind;
import java.util.function.Function;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WorldGroups.class, remap = false)
abstract class NinaWorldPortalMixin {
    @Inject(method = "portalDestination", at = @At("HEAD"), cancellable = true)
    private static void nina$route(MinecraftServer server, ServerLevel from, Entity entity, WorldKind kind,
                                   ResourceKey<Level> vanilla, Function<ResourceKey<Level>, ServerLevel> resolve,
                                   CallbackInfoReturnable<ServerLevel> result) {
        var target = NinaWorlds.portal(from, kind);
        if (target != null) {
            result.setReturnValue(resolve.apply(target));
        }
    }
}
