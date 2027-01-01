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
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NinaMod implements ModInitializer {
    static final String MOD_ID = "nina_mc_mod";
    static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("nina-mc-mod.properties");
    private static final ChainMining CHAIN_MINING = new ChainMining();
    private static final MountParking MOUNT_PARKING = new MountParking();
    private static volatile Settings settings = loadSettings();

    @Override
    public void onInitialize() {
        PrismheartOre.register();
        ItemStackLimits.register();
        XiaobaiCompanion.register();
        ChestCarrying.register();
        CropHarvesting.register();
        Waystones.register();
        NinaWorlds.register();
        Wardrobe.register();
        PlayerExpressions.register();
        PlayerHandHolding.register();
        StorageHub.register();
        DecorationCabinet.register();
        InventoryTrash.register();
        TrashCan.register();
        ChristmasTree.register();
        FestiveDecoration.register();
        Stethoscope.registerSound();
        ShopFixture.register();
        FoodTruckMenu.register();
        SnackFoods.register();
        CampusBall.register();
        VenuePanel.register();
        CommercialStreet.register();
        ShopSign.register();
        ShopDisplay.register();
        CtFilm.register();
        CtSeat.register();
        XrayViewer.register();
        ChristmasMusicDisc.register();
        MilkBottle.register();
        Toilet.register();
        Washbasin.register();
        Shower.register();
        Bathtub.register();
        AirConditioner.register();
        Fan.register();
        FurnitureBed.register();
        SlidingDoor.register();
        Nightstand.register();
        HospitalRecovery.register();
        if (!FabricLoader.getInstance().isModLoaded("nina_wood_edit")) {
            new WoodEdit().register();
        }
        HospitalTransport.register();
        TownLife.register();
        HospitalKiosk.register();
        Nightmare.register();
        ModernLamp.register();
        DiningTable.register();
        DiningStool.register();
        Curtain.register();
        Refrigerator.register();
        WallCloset.register();
        WashingMachine.register();
        KitchenCabinet.register();
        KitchenAppliance.register();
        KitchenItems.register();
        ModernSofa.register();
        VillaRailing.register();
        Fireplace.register();
        BabyStroller.register();
        BabyBlanket.register();
        Television.register();
        NeonGarland.register();
        GardenSwing.register();
        Computer.register();
        RockingChair.register();
        NurseryBed.register();
        GomokuTable.register();
        Piano.register();
        PlaygroundSlide.register();
        StudyDesk.register();
        OfficeChair.register();
        FurnitureAppearance.register();
        Platform.serverboundPlay().register(SortItemsPayload.TYPE, SortItemsPayload.CODEC);
        Platform.serverboundPlay().register(ChainHeldPayload.TYPE, ChainHeldPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(SortItemsPayload.TYPE,
            (payload, context) -> SortInventory.run(context.player(), payload.containerId(), payload.sortsBackpack()));
        ServerPlayNetworking.registerGlobalReceiver(ChainHeldPayload.TYPE,
            (payload, context) -> CHAIN_MINING.updateHeld(context.player(), payload.held()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> CHAIN_MINING.disconnect(handler.player));
        PlayerBlockBreakEvents.BEFORE.register(CHAIN_MINING::beforeBreak);
        PlayerBlockBreakEvents.AFTER.register(CHAIN_MINING::afterBreak);
        PlayerBlockBreakEvents.CANCELED.register(CHAIN_MINING::cancelBreak);
        ServerTickEvents.END_SERVER_TICK.register(server -> CHAIN_MINING.breakPending());
        ServerTickEvents.END_SERVER_TICK.register(HotbarRefill::refillPending);
    }

    static Settings settings() {
        return settings;
    }

    public static boolean friendlyFireEnabled() {
        return settings.friendlyFireEnabled();
    }

    public static BlockState furniturePlacement(BlockState state, BlockPlaceContext context) {
        return FurnitureAppearance.placementAppearance(state, context);
    }

    public static void storageChestChanged(ServerLevel level, BlockPos pos) {
        StorageMenu.chestChanged(level, pos);
    }

    public static boolean collectsChainDrops(ServerPlayer player, ServerLevel level, BlockState state,
                                             BlockEntity blockEntity, ItemStack tool) {
        return CHAIN_MINING.collectsDrops(player, level, state, blockEntity, tool);
    }

    public static void onDismount(Entity mount, Entity passenger) {
        MOUNT_PARKING.dismount(mount, passenger);
    }

    public static boolean stopMountWandering(Mob mount) {
        return MOUNT_PARKING.stopWandering(mount);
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

    record SortItemsPayload(int request) implements CustomPacketPayload {
        static final Type<SortItemsPayload> TYPE = new Type<>(Platform.id("sort_chest"));
        static final StreamCodec<RegistryFriendlyByteBuf, SortItemsPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SortItemsPayload::request, SortItemsPayload::new);

        static int backpackIn(int containerId) {
            // Keep existing menu requests unchanged and encode backpack requests as negative values.
            return ~containerId;
        }

        int containerId() {
            return sortsBackpack() ? ~request : request;
        }

        boolean sortsBackpack() {
            return request < 0;
        }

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
