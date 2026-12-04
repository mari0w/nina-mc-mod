package com.ninamc;

import com.ninamc.core.InputState;
import com.ninamc.core.Settings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

public final class NinaClient implements ClientModInitializer {
    private final InputState input = new InputState();
    private final ClientGamepads gamepads = new ClientGamepads();
    private Settings settings;
    private int sortKey;
    private int chainKey;
    private boolean hasGamepadBindings;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> gamepads.close());
        ClientMinimap minimap = new ClientMinimap();
        MinimapHud hud = new MinimapHud(minimap);
        ClientTickEvents.END_CLIENT_TICK.register(minimap::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(minimap::close);
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, Platform.id("minimap"),
            (graphics, tickDelta) -> hud.render(graphics));
    }

    private void tick(Minecraft client) {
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

        Settings current = NinaMod.settings();
        if (current != settings) {
            settings = current;
            sortKey = ClientPlatform.keyboardKey(current.sortKey(), Settings.DEFAULT_SORT_KEY).getValue();
            chainKey = ClientPlatform.keyboardKey(current.chainKey(), Settings.DEFAULT_CHAIN_KEY).getValue();
            hasGamepadBindings = !current.sortGamepad().buttons().isEmpty() || !current.chainGamepad().buttons().isEmpty();
        }

        boolean focused = client.isWindowActive();
        boolean sortDown = focused && ClientPlatform.isKeyDown(client, sortKey);
        boolean chainDown = focused && ClientPlatform.isKeyDown(client, chainKey);
        if (focused && hasGamepadBindings) {
            Buttons controller = gamepads.read(settings);
            sortDown |= controller.sort();
            chainDown |= controller.chain();
        }

        var screen = ClientPlatform.screen(client);
        Integer chestId = screen instanceof ContainerScreen chest ? chest.getMenu().containerId : null;
        InputState.Actions actions = input.update(sortDown, chainDown, chestId, screen == null);
        if (actions.sortChest() != null && ClientPlayNetworking.canSend(NinaMod.SortChestPayload.TYPE)) {
            ClientPlayNetworking.send(new NinaMod.SortChestPayload(actions.sortChest()));
        }
        if (actions.chainChange() != null) {
            ClientPlayNetworking.send(new NinaMod.ChainHeldPayload(actions.chainChange()));
        }
    }

    record Buttons(boolean sort, boolean chain) {
    }
}
