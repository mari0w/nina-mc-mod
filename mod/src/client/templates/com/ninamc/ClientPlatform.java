package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class ClientPlatform {
    private ClientPlatform() {
    }

    static Screen screen(Minecraft client) {
        return ${screenAccess};
    }

    static boolean isKeyDown(Minecraft client, int keyCode) {
        return InputConstants.isKeyDown(${keyDownArguments});
    }

    static boolean isKeyboardKey(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.${keyboardType} && ${keyboardCodeRange};
    }
}
