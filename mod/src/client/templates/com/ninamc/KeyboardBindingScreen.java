package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
${keyEventImport}

abstract class KeyboardBindingScreen extends Screen {
    KeyboardBindingScreen(Component title) {
        super(title);
    }

    @Override
    public boolean keyPressed(${keyEventParameters}) {
        return captureKey(InputConstants.getKey(${inputKeyArguments})) || super.keyPressed(${keyEventArguments});
    }

    abstract boolean captureKey(InputConstants.Key key);
}
