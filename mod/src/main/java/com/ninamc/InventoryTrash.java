package com.ninamc;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.world.item.ItemStack;

public final class InventoryTrash {
    private InventoryTrash() {
    }

    static void register() {
        Platform.serverboundPlay().register(DiscardStack.TYPE, DiscardStack.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DiscardStack.TYPE,
            (payload, context) -> discard(context.player(), payload.expected()));
    }

    static void discard(ServerPlayer player, HashedStack expected) {
        var menu = player.inventoryMenu;
        if (player.containerMenu != menu || player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return;
        }

        ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) {
            return;
        }

        var hashOps = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
        if (expected.matches(carried, component -> component.encodeValue(hashOps).getOrThrow().asInt())) {
            menu.setCarried(ItemStack.EMPTY);
            menu.broadcastChanges();
        }
    }

    public record DiscardStack(HashedStack expected) implements CustomPacketPayload {
        public static final Type<DiscardStack> TYPE = new Type<>(Platform.id("discard_stack"));
        static final StreamCodec<RegistryFriendlyByteBuf, DiscardStack> CODEC =
            StreamCodec.composite(HashedStack.STREAM_CODEC, DiscardStack::expected, DiscardStack::new);

        @Override
        public Type<DiscardStack> type() {
            return TYPE;
        }
    }
}
