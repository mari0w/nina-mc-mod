package com.ninamc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.ninamc.mixin.NinaContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.${containerClickType};
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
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

    static void actionBar(Minecraft client, Component message) {
        ${actionBar};
    }

    static void registerFestiveTints() {
        ${festiveTints}
    }

    static void registerShopFixtureTints() {
        ${shopFixtureTints}
    }

    static void registerDecorationCabinetRendering() {
        ${decorationCabinetRendering}
    }

    static void registerChristmasTreeModels() {
        ${christmasTreeModelResolver}
    }

    static void registerGarlandRenderer() {
        ${garlandClientRenderer}
    }

    static void registerBabyBlanketRenderer() {
        ${blanketClientRenderer}
    }

    static void registerTelevisionVideo() {
        ${televisionVideoRenderer}
    }

    static void registerShowerParticles() {
        ${showerClientParticles}
    }

    static void registerWaystoneRendering() {
        ${waystoneRenderLayer}
    }

    static int lightDampening(BlockState from, BlockState to, Direction direction) {
        return Math.max(1, LightEngine.${lightDampeningInto}(from, to, direction, to.${lightDampening}()));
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

    static void quickMove(NinaContainerScreenAccessor screen, Slot slot) {
        screen.ninaClickSlot(slot, slot.index, InputConstants.MOUSE_BUTTON_LEFT, ${containerClickType}.QUICK_MOVE);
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
