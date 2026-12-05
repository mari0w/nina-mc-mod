package com.ninamc;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

final class StoragePackets {
    static final int SEARCH_LIMIT = 48;
    static final int SEARCH_ITEMS_LIMIT = 4096;
    static final int STORE = 0;
    static final int TAKE_STACK = 1;
    static final int TAKE_ONE = 2;
    static final int TAKE_TO_INVENTORY = 3;
    static final int STORE_BACKPACK = 4;

    private StoragePackets() {
    }

    record Entry(ItemStack item, int count) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC, Entry::item, ByteBufCodecs.VAR_INT, Entry::count, Entry::new);

    }

    record Browse(int menu, int request, int category, int page, String query, List<Integer> itemIds)
        implements CustomPacketPayload {
        static final Type<Browse> TYPE = new Type<>(Platform.id("storage_browse"));
        static final StreamCodec<RegistryFriendlyByteBuf, Browse> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Browse::menu, ByteBufCodecs.VAR_INT, Browse::request, ByteBufCodecs.VAR_INT, Browse::category,
            ByteBufCodecs.VAR_INT, Browse::page, ByteBufCodecs.stringUtf8(SEARCH_LIMIT), Browse::query,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(SEARCH_ITEMS_LIMIT)), Browse::itemIds, Browse::new);

        @Override
        public Type<Browse> type() {
            return TYPE;
        }
    }

    record Transfer(int menu, int revision, int slot, int operation) implements CustomPacketPayload {
        static final Type<Transfer> TYPE = new Type<>(Platform.id("storage_transfer"));
        static final StreamCodec<RegistryFriendlyByteBuf, Transfer> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Transfer::menu, ByteBufCodecs.VAR_INT, Transfer::revision,
            ByteBufCodecs.VAR_INT, Transfer::slot, ByteBufCodecs.VAR_INT, Transfer::operation, Transfer::new);

        @Override
        public Type<Transfer> type() {
            return TYPE;
        }
    }

    record Page(int menu, int request, int revision, int page, int pages, int chests, int kinds, List<Entry> entries)
        implements CustomPacketPayload {
        static final Type<Page> TYPE = new Type<>(Platform.id("storage_page"));
        static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Page::menu, ByteBufCodecs.VAR_INT, Page::request, ByteBufCodecs.VAR_INT, Page::revision,
            ByteBufCodecs.VAR_INT, Page::page, ByteBufCodecs.VAR_INT, Page::pages,
            ByteBufCodecs.VAR_INT, Page::chests, ByteBufCodecs.VAR_INT, Page::kinds,
            Entry.CODEC.apply(ByteBufCodecs.list(StorageMenu.CATALOG_SIZE)), Page::entries, Page::new);

        @Override
        public Type<Page> type() {
            return TYPE;
        }
    }
}
