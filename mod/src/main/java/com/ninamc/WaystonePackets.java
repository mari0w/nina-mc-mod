package com.ninamc;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;

final class WaystonePackets {
    private static final StreamCodec<RegistryFriendlyByteBuf, WaystoneData> STONE = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, WaystoneData::id,
        ResourceKey.streamCodec(Registries.DIMENSION), WaystoneData::dimension, BlockPos.STREAM_CODEC, WaystoneData::pos,
        ByteBufCodecs.stringUtf8(WaystoneData.MAX_NAME_LENGTH), WaystoneData::name, WaystoneData::new);

    private WaystonePackets() {
    }

    record Menu(WaystoneData origin, List<WaystoneData> destinations, boolean canRename) implements CustomPacketPayload {
        static final Type<Menu> TYPE = new Type<>(Platform.id("waystone_menu_v2"));
        static final StreamCodec<RegistryFriendlyByteBuf, Menu> CODEC = StreamCodec.composite(
            STONE, Menu::origin,
            STONE.apply(ByteBufCodecs.list(WaystoneData.MAX_STONES)), Menu::destinations,
            ByteBufCodecs.BOOL, Menu::canRename, Menu::new);

        @Override
        public Type<Menu> type() {
            return TYPE;
        }
    }

    record Rename(UUID origin, String name) implements CustomPacketPayload {
        static final Type<Rename> TYPE = new Type<>(Platform.id("waystone_rename"));
        static final StreamCodec<RegistryFriendlyByteBuf, Rename> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Rename::origin,
            ByteBufCodecs.stringUtf8(WaystoneData.MAX_NAME_LENGTH), Rename::name, Rename::new);

        @Override
        public Type<Rename> type() {
            return TYPE;
        }
    }

    record Travel(UUID origin, UUID destination) implements CustomPacketPayload {
        static final Type<Travel> TYPE = new Type<>(Platform.id("waystone_travel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Travel> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Travel::origin, UUIDUtil.STREAM_CODEC, Travel::destination, Travel::new);

        @Override
        public Type<Travel> type() {
            return TYPE;
        }
    }
}
