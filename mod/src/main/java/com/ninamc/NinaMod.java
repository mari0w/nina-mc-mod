package com.ninamc;

import com.ninamc.core.Settings;
import com.ninamc.core.SettingsFile;
import java.io.IOException;
import java.nio.file.Path;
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
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("nina-mc-mod.properties");
    private static volatile Settings settings = loadSettings();

    @Override
    public void onInitialize() {
        ItemStackLimits.register();
        ChestCarrying.register();
        CropHarvesting.register();
        Platform.serverboundPlay().register(SortItemsPayload.TYPE, SortItemsPayload.CODEC);
        Platform.serverboundPlay().register(ChainHeldPayload.TYPE, ChainHeldPayload.CODEC);

        ChainMining mining = new ChainMining();
        ServerPlayNetworking.registerGlobalReceiver(SortItemsPayload.TYPE,
            (payload, context) -> SortInventory.run(context.player(), payload.containerId()));
        ServerPlayNetworking.registerGlobalReceiver(ChainHeldPayload.TYPE,
            (payload, context) -> mining.updateHeld(context.player(), payload.held()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> mining.disconnect(handler.player));
        PlayerBlockBreakEvents.AFTER.register(mining::afterBreak);
        ServerTickEvents.END_SERVER_TICK.register(server -> mining.breakPending());
        ServerTickEvents.END_SERVER_TICK.register(HotbarRefill::refillPending);
    }

    static Settings settings() {
        return settings;
    }

    static void saveSettings(Settings updated) throws IOException {
        SettingsFile.save(CONFIG_FILE, updated);
        settings = updated;
    }

    private static Settings loadSettings() {
        try {
            return SettingsFile.load(CONFIG_FILE);
        } catch (IOException | IllegalArgumentException error) {
            LOGGER.warn("Could not load {}, using the default settings", CONFIG_FILE, error);
            return Settings.from(Settings.defaults());
        }
    }

    record SortItemsPayload(int containerId) implements CustomPacketPayload {
        static final Type<SortItemsPayload> TYPE = new Type<>(Platform.id("sort_chest"));
        static final StreamCodec<RegistryFriendlyByteBuf, SortItemsPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SortItemsPayload::containerId, SortItemsPayload::new);

        @Override
        public Type<SortItemsPayload> type() {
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
