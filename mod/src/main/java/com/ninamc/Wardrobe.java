package com.ninamc;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class Wardrobe {
    public static final String ORIGINAL = "original";
    public static final List<String> SKINS = List.of("rainbow_crown", "midnight_black", "pink_blossom", "olive");
    private static final String FEMALE_SUFFIX = "_female";
    private static final AttachmentType<String> WORN = AttachmentRegistry.create(Platform.id("wardrobe_skin"),
        builder -> builder.persistent(Codec.STRING).copyOnDeath());
    private static final StreamCodec<io.netty.buffer.ByteBuf, String> SKIN = ByteBufCodecs.stringUtf8(24);

    private Wardrobe() {
    }

    static void register() {
        WardrobeBlock.register();
        Platform.clientboundPlay().register(Open.TYPE, Open.CODEC);
        Platform.clientboundPlay().register(Worn.TYPE, Worn.CODEC);
        Platform.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (request, context) -> choose(context.player(), request));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer joining = handler.player;
            String current = skin(joining);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player != joining) {
                    send(joining, player.getUUID(), skin(player));
                    send(player, joining.getUUID(), current);
                }
            }
            send(joining, joining.getUUID(), current);
        });
    }

    static void open(ServerPlayer player, BlockPos position) {
        if (ServerPlayNetworking.canSend(player, Open.TYPE)) {
            ServerPlayNetworking.send(player, new Open(position, skin(player)));
        }
    }

    private static void choose(ServerPlayer player, Choose request) {
        double reach = player.blockInteractionRange() + 1;
        if (!canWear(request.skin()) || player.isSpectator()
            || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(request.position())) > reach * reach
            || !player.level().isLoaded(request.position())
            || !player.level().getBlockState(request.position()).is(WardrobeBlock.BLOCK)) {
            return;
        }
        var data = (AttachmentTarget) player;
        if (ORIGINAL.equals(request.skin())) {
            data.removeAttached(WORN);
        } else {
            data.setAttached(WORN, request.skin());
        }
        var server = player.level().getServer();
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            send(online, player.getUUID(), request.skin());
        }
    }

    private static String skin(ServerPlayer player) {
        String value = ((AttachmentTarget) player).getAttachedOrElse(WORN, ORIGINAL);
        return canWear(value) ? value : ORIGINAL;
    }

    static boolean canWear(String skin) {
        return ORIGINAL.equals(skin) || SKINS.contains(outfit(skin));
    }

    static boolean isFemale(String skin) {
        return skin.endsWith(FEMALE_SUFFIX);
    }

    static String outfit(String skin) {
        return isFemale(skin) ? skin.substring(0, skin.length() - FEMALE_SUFFIX.length()) : skin;
    }

    static String variant(String outfit, boolean female) {
        return female ? outfit + FEMALE_SUFFIX : outfit;
    }

    private static void send(ServerPlayer recipient, UUID player, String skin) {
        if (ServerPlayNetworking.canSend(recipient, Worn.TYPE)) {
            ServerPlayNetworking.send(recipient, new Worn(player, skin));
        }
    }

    record Open(BlockPos position, String skin) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Platform.id("wardrobe_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, Open::position, SKIN, Open::skin, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    record Choose(BlockPos position, String skin) implements CustomPacketPayload {
        static final Type<Choose> TYPE = new Type<>(Platform.id("wardrobe_choose"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, Choose::position, SKIN, Choose::skin, Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    record Worn(UUID player, String skin) implements CustomPacketPayload {
        static final Type<Worn> TYPE = new Type<>(Platform.id("wardrobe_worn"));
        static final StreamCodec<RegistryFriendlyByteBuf, Worn> CODEC =
            StreamCodec.composite(UUIDUtil.STREAM_CODEC, Worn::player, SKIN, Worn::skin, Worn::new);

        @Override
        public Type<Worn> type() {
            return TYPE;
        }
    }
}
