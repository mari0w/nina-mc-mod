package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.${identifier};

final class Platform {
    private Platform() {
    }

    static ${identifier} id(String path) {
        return ${identifier}.fromNamespaceAndPath(NinaMod.MOD_ID, path);
    }

    static PayloadTypeRegistry<RegistryFriendlyByteBuf> serverboundPlay() {
        return PayloadTypeRegistry.${serverboundPlay}();
    }
}
