package com.ninamc;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;

final class GomokuClient {
    static void register() {
        BlockEntityRendererRegistry.register(GomokuTable.TYPE, context -> new GomokuRenderer());
        ClientPlayNetworking.registerGlobalReceiver(GomokuBoard.Open.TYPE, (packet, context) ->
            ClientPlatform.setScreen(context.client(), new GomokuScreen(packet.pos())));
    }
}
