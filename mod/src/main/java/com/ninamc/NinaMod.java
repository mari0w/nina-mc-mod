package com.ninamc;

import com.ninamc.core.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NinaMod implements ModInitializer {
    static final String MOD_ID = "nina_mc_mod";
    static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    static final Settings SETTINGS = loadSettings();

    @Override
    public void onInitialize() {
        Platform.serverboundPlay().register(SortChestPayload.TYPE, SortChestPayload.CODEC);
        Platform.serverboundPlay().register(ChainHeldPayload.TYPE, ChainHeldPayload.CODEC);

        ChainMining mining = new ChainMining(SETTINGS.chainLimit());
        ServerPlayNetworking.registerGlobalReceiver(SortChestPayload.TYPE,
            (payload, context) -> SortChest.run(context.player(), payload.containerId()));
        ServerPlayNetworking.registerGlobalReceiver(ChainHeldPayload.TYPE,
            (payload, context) -> mining.updateHeld(context.player(), payload.held()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> mining.disconnect(handler.player));
        PlayerBlockBreakEvents.AFTER.register(mining::afterBreak);
        ServerTickEvents.END_SERVER_TICK.register(server -> mining.breakPending());
    }

    private static Settings loadSettings() {
        Path directory = FabricLoader.getInstance().getConfigDir();
        Path path = directory.resolve("nina-mc-mod.properties");
        Properties defaults = Settings.defaults();
        try {
            if (Files.notExists(path)) {
                Files.createDirectories(directory);
                try (var writer = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
                    defaults.store(writer, "Nina MC Mod");
                }
                return Settings.from(defaults);
            }
            Properties properties = new Properties(defaults);
            try (var reader = Files.newBufferedReader(path)) {
                properties.load(reader);
            }
            return Settings.from(properties);
        } catch (IOException | IllegalArgumentException error) {
            LOGGER.warn("Could not load {}, using the default settings", path, error);
            return Settings.from(defaults);
        }
    }

    record SortChestPayload(int containerId) implements CustomPacketPayload {
        static final Type<SortChestPayload> TYPE = new Type<>(Platform.id("sort_chest"));
        static final StreamCodec<RegistryFriendlyByteBuf, SortChestPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SortChestPayload::containerId, SortChestPayload::new);

        @Override
        public Type<SortChestPayload> type() {
            return TYPE;
        }
    }

    record ChainHeldPayload(boolean held) implements CustomPacketPayload {
        static final Type<ChainHeldPayload> TYPE = new Type<>(Platform.id("chain_held"));
        static final StreamCodec<RegistryFriendlyByteBuf, ChainHeldPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, ChainHeldPayload::held, ChainHeldPayload::new);

        @Override
        public Type<ChainHeldPayload> type() {
            return TYPE;
        }
    }
}
