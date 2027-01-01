package com.ninamc;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

final class WorldPackets {
    private WorldPackets() {
    }

    record Open() implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Platform.id("worlds_open"));
        static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    record Menu(List<NinaWorld> worlds, UUID current, boolean canCreate) implements CustomPacketPayload {
        static final Type<Menu> TYPE = new Type<>(Platform.id("worlds_menu"));
        static final StreamCodec<ByteBuf, Menu> CODEC = StreamCodec.composite(
            ByteBufCodecs.fromCodec(NinaWorld.CODEC).apply(ByteBufCodecs.list()), Menu::worlds,
            UUIDUtil.STREAM_CODEC, Menu::current,
            ByteBufCodecs.BOOL, Menu::canCreate, Menu::new);

        @Override
        public Type<Menu> type() {
            return TYPE;
        }
    }

    record Create(String name, String seed, int terrain, boolean isolated, boolean creative,
                  boolean nether, boolean end) implements CustomPacketPayload {
        static final Type<Create> TYPE = new Type<>(Platform.id("worlds_create"));
        static final StreamCodec<ByteBuf, Create> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(NinaWorld.NAME_LENGTH), Create::name,
            ByteBufCodecs.stringUtf8(NinaWorld.SEED_LENGTH), Create::seed,
            ByteBufCodecs.VAR_INT, Create::terrain,
            ByteBufCodecs.BOOL, Create::isolated,
            ByteBufCodecs.BOOL, Create::creative,
            ByteBufCodecs.BOOL, Create::nether,
            ByteBufCodecs.BOOL, Create::end, Create::new);

        @Override
        public Type<Create> type() {
            return TYPE;
        }
    }

    record Enter(UUID id) implements CustomPacketPayload {
        static final Type<Enter> TYPE = new Type<>(Platform.id("worlds_enter"));
        static final StreamCodec<ByteBuf, Enter> CODEC = UUIDUtil.STREAM_CODEC.map(Enter::new, Enter::id);

        @Override
        public Type<Enter> type() {
            return TYPE;
        }
    }
}
