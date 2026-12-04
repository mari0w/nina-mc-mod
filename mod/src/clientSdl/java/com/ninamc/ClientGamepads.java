package com.ninamc;

import com.ninamc.core.Settings;
import com.ninamc.core.Settings.GamepadButton;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.sdl.SDLGamepad;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLStdinc;

final class ClientGamepads {
    private final Map<Integer, Long> opened = new HashMap<>();
    private boolean initialized;
    private boolean triedInitialization;

    NinaClient.Buttons read(Settings settings) {
        if (!triedInitialization) {
            triedInitialization = true;
            initialized = SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_GAMEPAD);
            if (!initialized) {
                NinaMod.LOGGER.warn("Could not initialize SDL gamepad input");
            }
        }
        if (!initialized) {
            return new NinaClient.Buttons(false, false);
        }

        opened.values().removeIf(handle -> {
            if (SDLGamepad.SDL_GamepadConnected(handle)) {
                return false;
            }
            SDLGamepad.SDL_CloseGamepad(handle);
            return true;
        });

        IntBuffer devices = SDLGamepad.SDL_GetGamepads();
        if (devices != null) {
            try {
                for (int index = 0; index < devices.limit(); index++) {
                    opened.computeIfAbsent(devices.get(index), device -> {
                        long handle = SDLGamepad.SDL_OpenGamepad(device);
                        return handle == 0 ? null : handle;
                    });
                }
            } finally {
                SDLStdinc.SDL_free(devices);
            }
        }

        boolean sort = false;
        boolean chain = false;
        for (long handle : opened.values()) {
            sort |= settings.sortGamepad().matches(button -> SDLGamepad.SDL_GetGamepadButton(handle, buttonCode(button)));
            chain |= settings.chainGamepad().matches(button -> SDLGamepad.SDL_GetGamepadButton(handle, buttonCode(button)));
        }
        return new NinaClient.Buttons(sort, chain);
    }

    void close() {
        if (initialized) {
            opened.values().forEach(SDLGamepad::SDL_CloseGamepad);
            opened.clear();
            SDLInit.SDL_QuitSubSystem(SDLInit.SDL_INIT_GAMEPAD);
            initialized = false;
        }
    }

    private static int buttonCode(GamepadButton button) {
        return switch (button) {
            case A -> SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH;
            case B -> SDLGamepad.SDL_GAMEPAD_BUTTON_EAST;
            case X -> SDLGamepad.SDL_GAMEPAD_BUTTON_WEST;
            case Y -> SDLGamepad.SDL_GAMEPAD_BUTTON_NORTH;
            case LEFT_BUMPER -> SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_SHOULDER;
            case RIGHT_BUMPER -> SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER;
            case BACK -> SDLGamepad.SDL_GAMEPAD_BUTTON_BACK;
            case START -> SDLGamepad.SDL_GAMEPAD_BUTTON_START;
            case GUIDE -> SDLGamepad.SDL_GAMEPAD_BUTTON_GUIDE;
            case LEFT_THUMB -> SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_STICK;
            case RIGHT_THUMB -> SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_STICK;
            case DPAD_UP -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_UP;
            case DPAD_RIGHT -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_RIGHT;
            case DPAD_DOWN -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_DOWN;
            case DPAD_LEFT -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_LEFT;
        };
    }
}
