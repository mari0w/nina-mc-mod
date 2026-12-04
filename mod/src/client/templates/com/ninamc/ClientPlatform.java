package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Player;

final class ClientPlatform {
    private ClientPlatform() {
    }

    static Screen screen(Minecraft client) {
        return ${screenAccess};
    }

    static void setScreen(Minecraft client, Screen screen) {
        ${setScreen};
    }

    static boolean isVanillaFriend(Minecraft client, Player player) {
        return ${vanillaFriendCheck};
    }

    static boolean isKeyDown(Minecraft client, int keyCode) {
        return InputConstants.isKeyDown(${keyDownArguments});
    }

    static boolean isKeyboardKey(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.${keyboardType} && ${keyboardCodeRange};
    }

    static InputConstants.Key keyboardKey(String binding, String fallback) {
        try {
            InputConstants.Key key = InputConstants.getKey(binding);
            if (isKeyboardKey(key)) {
                return key;
            }
        } catch (IllegalArgumentException ignored) {
        }
        NinaMod.LOGGER.warn("Invalid keyboard binding '{}', using the default", binding);
        return InputConstants.getKey(fallback);
    }
}
