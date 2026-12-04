package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.ninamc.core.InputState;
import com.ninamc.core.Settings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;

public final class NinaClient implements ClientModInitializer {
    private final InputState input = new InputState();
    private final Settings settings = NinaMod.SETTINGS;
    private final ClientGamepads gamepads = new ClientGamepads();
    private final int sortKey = readKey(settings.sortKey(), InputConstants.KEY_R);
    private final int chainKey = readKey(settings.chainKey(), InputConstants.KEY_GRAVE);
    private final boolean hasGamepadBindings = !settings.sortGamepad().buttons().isEmpty()
        || !settings.chainGamepad().buttons().isEmpty();

    @Override
    public void onInitializeClient() {
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> gamepads.close());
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

    private static int readKey(String binding, int fallback) {
        try {
            InputConstants.Key key = InputConstants.getKey(binding);
            if (ClientPlatform.isKeyboardKey(key)) {
                return key.getValue();
            }
        } catch (IllegalArgumentException ignored) {
        }
        NinaMod.LOGGER.warn("Invalid keyboard binding '{}', using the default", binding);
        return fallback;
    }

    record Buttons(boolean sort, boolean chain) {
    }
}
