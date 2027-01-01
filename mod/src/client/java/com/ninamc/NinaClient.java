package com.ninamc;

import com.ninamc.core.GamepadImpact;
import com.ninamc.core.GamepadInput;
import com.ninamc.core.InputState;
import com.ninamc.core.Settings;
import com.ninamc.mixin.NinaContainerScreenAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.block.state.BlockState;

public final class NinaClient implements ClientModInitializer {
    private static final NinaController CONTROLLER = new NinaController();
    private static final ClientGamepads GAMEPADS = new ClientGamepads();
    private static final ClientMinimap MINIMAP = new ClientMinimap();
    private static final ClientShowerParticles SHOWERS = new ClientShowerParticles();
    private final InputState input = new InputState();
    private ClientPacketListener harvestConnection;
    private Settings settings;
    private KeyMapping worldsKey;
    private int sortKey;
    private int chainKey;
    private int expressionKey;
    private boolean expressionDown;

    @Override
    public void onInitializeClient() {
        worldsKey = WorldsScreen.register();
        LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> {
            var renderState = context.levelState();
            var outline = renderState.blockOutlineRenderState;
            if (outline != null && !NinaMod.settings().furnitureOutlineEnabled()) {
                var state = context.level().getBlockState(outline.pos());
                if (FurnitureAppearance.Kind.of(state) != null || state.is(XiaobaiBed.BLOCK) || state.is(HospitalBed.BLOCK)) {
                    renderState.blockOutlineRenderState = null;
                }
            }
        });
        EntityRendererRegistry.register(DiningSeat.TYPE, NoopRenderer::new);
        XiaobaiRenderer.register();
        EntityRendererRegistry.register(CampusBall.BASKETBALL, ItemEntityRenderer::new);
        EntityRendererRegistry.register(CampusBall.FOOTBALL, ItemEntityRenderer::new);
        EntityRendererRegistry.register(VenuePanel.TYPE, VenuePanelRenderer::new);
        BabyStrollerRenderer.register();
        GardenSwingRenderer.register();
        RockingChairRenderer.register();
        NurseryBedRenderer.register();
        PlaygroundSlideRenderer.register();
        OfficeChairRenderer.register();
        HospitalTransportRenderer.register();
        TownNpcRenderer.register();
        EntityRendererRegistry.register(CtSeat.TYPE, NoopRenderer::new);
        XrayViewerClient.register();
        HospitalClient.register();
        NightmareGuardRenderer.register();
        EntityRendererRegistry.register(ToiletSeat.TYPE, NoopRenderer::new);
        ClientPlatform.registerWaystoneRendering();
        ClientPlatform.registerShowerParticles();
        ClientPlatform.registerGarlandRenderer();
        ClientPlatform.registerChristmasTreeModels();
        ClientPlatform.registerFestiveTints();
        ClientPlatform.registerShopFixtureTints();
        ShopSignClient.register();
        ShopDisplayClient.register();
        ClientPlatform.registerDecorationCabinetRendering();
        ClientPlatform.registerBabyBlanketRenderer();
        ClientPlatform.registerTelevisionVideo();
        GomokuClient.register();
        PianoScreen.register();
        MenuScreens.register(StorageMenu.TYPE, StorageScreen::new);
        MenuScreens.register(StorageMenu.CABINET_TYPE, StorageScreen::new);
        MenuScreens.register(TrashCanMenu.TYPE, TrashCanScreen::new);
        MenuScreens.register(FoodTruckMenu.TYPE, FoodTruckScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(FurnitureAppearance.Open.TYPE, (payload, context) ->
            ClientPlatform.setScreen(context.client(), new FurnitureAppearanceScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(StoragePackets.Page.TYPE, (payload, context) -> {
            if (ClientPlatform.screen(context.client()) instanceof StorageScreen screen) {
                screen.receive(payload);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(WaystonePackets.Menu.TYPE,
            (payload, context) -> ClientPlatform.setScreen(context.client(), new WaystoneScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(Wardrobe.Open.TYPE,
            (payload, context) -> ClientPlatform.setScreen(context.client(), new WardrobeScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(Wardrobe.Worn.TYPE,
            (payload, context) -> WardrobeClientSkin.receive(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            harvestConnection = null;
            WardrobeClientSkin.clear();
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide() || !ClientPlayNetworking.canSend(CropHarvesting.HeldItemsPayload.TYPE)
                || !CropHarvesting.predictsHarvest(player, level, hand, hit.getBlockPos())) {
                return InteractionResult.PASS;
            }

            var connection = Minecraft.getInstance().getConnection();
            if (connection != harvestConnection) {
                ClientPlayNetworking.send(new CropHarvesting.HeldItemsPayload());
                harvestConnection = connection;
            }
            return InteractionResult.SUCCESS;
        });
        TelevisionColors.register();
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> GAMEPADS.close());
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            MINIMAP.chunkChanged(level, chunk.getPos());
            SHOWERS.chunkLoaded(level, chunk);
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            MINIMAP.chunkChanged(level, chunk.getPos());
            SHOWERS.chunkUnloaded(level, chunk);
        });
        ClientTickEvents.END_CLIENT_TICK.register(SHOWERS::tick);
        MinimapHud hud = new MinimapHud(MINIMAP);
        ClientTickEvents.END_CLIENT_TICK.register(MINIMAP::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(MINIMAP::close);
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, Platform.id("minimap"),
            (graphics, tickDelta) -> hud.render(graphics));
    }

    public static void onClientBlockChanged(ClientLevel level, BlockPos pos, BlockState previous, BlockState current) {
        MINIMAP.blockChanged(level, pos, previous, current);
        SHOWERS.blockChanged(level, pos, previous, current);
    }

    private void tick(Minecraft client) {
        Settings current = NinaMod.settings();
        boolean focused = client.isWindowActive();
        var screen = ClientPlatform.screen(client);
        var pad = focused && (current.gamepadControls().enabled() || screen instanceof NinaGamepadScreen)
            ? GAMEPADS.read() : GamepadInput.EMPTY;
        boolean sortPadDown = current.sortGamepad().matches(pad.buttons()::contains);
        boolean sortingInventory = sortPadDown && client.player != null && sortRequest(client, screen) != null
            && ClientPlayNetworking.canSend(NinaMod.SortItemsPayload.TYPE);
        CONTROLLER.tick(client, current, pad, sortingInventory);
        if (client.player == null || !canRumble(client, current)) {
            GAMEPADS.stopRumble();
        }
        if (current != settings) {
            settings = current;
            sortKey = ClientPlatform.keyboardKey(current.sortKey(), Settings.DEFAULT_SORT_KEY).getValue();
            chainKey = ClientPlatform.keyboardKey(current.chainKey(), Settings.DEFAULT_CHAIN_KEY).getValue();
            expressionKey = ClientPlatform.keyboardKey(current.expressionKey(), Settings.DEFAULT_EXPRESSION_KEY).getValue();
        }
        screen = ClientPlatform.screen(client);

        while (worldsKey.consumeClick()) {
            if (focused && screen == null) {
                WorldsScreen.open(client);
            }
        }
        boolean expressionHeld = ClientPlatform.isKeyDown(client, expressionKey);
        if (expressionHeld && !expressionDown && focused && screen == null && client.player != null) {
            cycleExpression();
        }
        expressionDown = expressionHeld;

        if (!ClientPlayNetworking.canSend(NinaMod.ChainHeldPayload.TYPE)) {
            input.update(false, false, null, false);
            return;
        }
        if (client.player == null) {
            var actions = input.update(false, false, null, false);
            if (actions.chainChange() != null) {
                ClientPlayNetworking.send(new NinaMod.ChainHeldPayload(false));
            }
            return;
        }

        boolean sortDown = focused && (ClientPlatform.isKeyDown(client, sortKey) || sortPadDown);
        boolean chainPadDown = current.chainGamepad().matches(pad.buttons()::contains);
        boolean chainDown = focused && (ClientPlatform.isKeyDown(client, chainKey)
            || chainPadDown);

        InputState.Actions actions = input.update(sortDown, chainDown, sortRequest(client, screen), screen == null);
        if (actions.sortRequest() != null && ClientPlayNetworking.canSend(NinaMod.SortItemsPayload.TYPE)) {
            ClientPlayNetworking.send(new NinaMod.SortItemsPayload(actions.sortRequest()));
        }
        if (actions.chainChange() != null) {
            ClientPlayNetworking.send(new NinaMod.ChainHeldPayload(actions.chainChange()));
        }
    }

    private static Integer sortRequest(Minecraft client, Screen screen) {
        return switch (screen) {
            case ContainerScreen chest when chest.getMenu().getCarried().isEmpty() -> {
                var hovered = ((NinaContainerScreenAccessor) chest).ninaHoveredSlot();
                int containerId = chest.getMenu().containerId;
                yield hovered != null && hovered.container == client.player.getInventory()
                    ? NinaMod.SortItemsPayload.backpackIn(containerId) : containerId;
            }
            case CraftingScreen crafting when crafting.getMenu().getCarried().isEmpty()
                && !(crafting.getFocused() instanceof RecipeBookComponent<?> book && book.isVisible())
                -> NinaMod.SortItemsPayload.backpackIn(crafting.getMenu().containerId);
            case InventoryScreen inventory when inventory.getMenu().getCarried().isEmpty()
                && !(inventory.getFocused() instanceof RecipeBookComponent<?> book && book.isVisible())
                -> inventory.getMenu().containerId;
            case CreativeModeInventoryScreen creative when creative.isInventoryOpen()
                && creative.getMenu().getCarried().isEmpty() -> client.player.inventoryMenu.containerId;
            case null, default -> null;
        };
    }

    static void cycleExpression() {
        if (ClientPlayNetworking.canSend(PlayerExpressions.Cycle.TYPE)) {
            ClientPlayNetworking.send(new PlayerExpressions.Cycle());
        }
    }

    public static boolean controllerHeld(KeyMapping mapping) {
        return CONTROLLER.held(mapping) && Minecraft.getInstance().isWindowActive()
            && ClientPlatform.screen(Minecraft.getInstance()) == null;
    }

    public static boolean controllerSneaking() {
        Minecraft client = Minecraft.getInstance();
        return CONTROLLER.sneaking() && client.isWindowActive() && ClientPlatform.screen(client) == null;
    }

    public static GamepadInput.Stick controllerMovement() {
        Minecraft client = Minecraft.getInstance();
        return client.isWindowActive() && ClientPlatform.screen(client) == null
            ? CONTROLLER.movement() : GamepadInput.EMPTY.move();
    }

    public static void controllerFrame(Minecraft client) {
        CONTROLLER.frame(client);
    }

    public static void controllerDamaged(Minecraft client, ClientboundDamageEventPacket packet) {
        var player = client.player;
        if (player == null || packet.entityId() != player.getId() || !canRumble(client, NinaMod.settings())) {
            return;
        }
        var source = packet.getSource(player.level());
        var impact = GamepadImpact.forDamage(source.is(DamageTypes.FALL) || source.is(DamageTypes.STALAGMITE),
            source.getEntity() != null || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PLAYER_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
        if (impact != GamepadImpact.NONE) {
            GAMEPADS.rumble(impact);
        }
    }

    private static boolean canRumble(Minecraft client, Settings current) {
        return ClientGamepads.supportsRumble() && current.gamepadControls().enabled()
            && current.gamepadControls().rumbleEnabled() && client.isWindowActive();
    }
}
