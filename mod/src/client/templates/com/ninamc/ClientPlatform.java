package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
${keyEventImport}
${menuMouseImports}

final class ClientPlatform {
    private ClientPlatform() {
    }

    static Screen screen(Minecraft client) {
        return ${screenAccess};
    }

    static void setScreen(Minecraft client, Screen screen) {
        ${setScreen};
    }

    static boolean isKeyDown(Minecraft client, int keyCode) {
        return InputConstants.isKeyDown(${keyDownArguments});
    }

    static long windowHandle(Window window) {
        return ${windowHandle};
    }

    static void menuKey(Screen screen, int key) {
        ${menuKeyPress};
    }

    static void menuClick(Screen screen, double x, double y, int button) {
        ${menuMouseClick}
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
