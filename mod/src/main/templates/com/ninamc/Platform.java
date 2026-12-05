package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.${identifier};
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.${horsePackage}.AbstractHorse;
import net.minecraft.world.level.${gameRulesClass};

final class Platform {
    private Platform() {
    }

    static ${identifier} id(String path) {
        return ${identifier}.fromNamespaceAndPath(NinaMod.MOD_ID, path);
    }

    static ${identifier} minecraftId(String path) {
        return ${identifier}.withDefaultNamespace(path);
    }

    static PayloadTypeRegistry<RegistryFriendlyByteBuf> serverboundPlay() {
        return PayloadTypeRegistry.${serverboundPlay}();
    }

    static PayloadTypeRegistry<RegistryFriendlyByteBuf> clientboundPlay() {
        return PayloadTypeRegistry.${clientboundPlay}();
    }

    static boolean blockDropsEnabled(ServerLevel level) {
        return level.getGameRules().${blockDropsRule};
    }

    static boolean isTamedMount(Mob mob) {
        return mob instanceof AbstractHorse mount && mount.isTamed();
    }
}
