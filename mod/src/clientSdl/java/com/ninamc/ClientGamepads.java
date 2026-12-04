package com.ninamc;

import com.ninamc.core.GamepadImpact;
import com.ninamc.core.GamepadInput;
import com.ninamc.core.GamepadInput.Stick;
import com.ninamc.core.Settings.GamepadButton;
import java.nio.IntBuffer;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLGamepad;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLStdinc;

final class ClientGamepads {
    private final Map<Integer, Long> opened = new LinkedHashMap<>();
    private boolean initialized;
    private boolean triedInitialization;
    private long activeGamepad;
    private long rumblingGamepad;

    GamepadInput read() {
        if (!triedInitialization) {
            triedInitialization = true;
            initialized = SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_GAMEPAD);
            if (!initialized) {
                NinaMod.LOGGER.warn("Could not initialize SDL gamepad input");
            }
        }
        if (!initialized) {
            return GamepadInput.EMPTY;
        }

        opened.values().removeIf(handle -> {
            if (SDLGamepad.SDL_GamepadConnected(handle)) {
                return false;
            }
            if (activeGamepad == handle) {
                activeGamepad = 0;
            }
            if (rumblingGamepad == handle) {
                rumblingGamepad = 0;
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

        GamepadInput idle = GamepadInput.EMPTY;
        for (long handle : opened.values()) {
            var buttons = EnumSet.noneOf(GamepadButton.class);
            for (var button : GamepadButton.values()) {
                boolean down = switch (button) {
                    case LEFT_TRIGGER -> axis(handle, SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER) > 0.5f;
                    case RIGHT_TRIGGER -> axis(handle, SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER) > 0.5f;
                    default -> SDLGamepad.SDL_GetGamepadButton(handle, buttonCode(button));
                };
                if (down) {
                    buttons.add(button);
                }
            }
            var sample = new GamepadInput(buttons,
                Stick.filtered(axis(handle, SDLGamepad.SDL_GAMEPAD_AXIS_LEFTX), axis(handle, SDLGamepad.SDL_GAMEPAD_AXIS_LEFTY)),
                Stick.filtered(axis(handle, SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTX), axis(handle, SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTY)));
            if (sample.active()) {
                if (rumblingGamepad != handle) {
                    stopRumble();
                }
                activeGamepad = handle;
                return sample;
            }
            idle = sample;
        }
        return idle;
    }

    static boolean supportsRumble() {
        return true;
    }

    void rumble(GamepadImpact impact) {
        long handle = activeGamepad;
        if (handle == 0 && opened.size() == 1) {
            handle = opened.values().iterator().next();
        }
        if (handle == 0 || !SDLGamepad.SDL_GamepadConnected(handle)) {
            return;
        }
        if (rumblingGamepad != handle) {
            stopRumble();
        }
        if (SDLGamepad.SDL_RumbleGamepad(handle, (short) impact.lowFrequency(),
                (short) impact.highFrequency(), impact.durationMillis())) {
            rumblingGamepad = handle;
        }
    }

    void stopRumble() {
        if (rumblingGamepad != 0 && SDLGamepad.SDL_GamepadConnected(rumblingGamepad)) {
            SDLGamepad.SDL_RumbleGamepad(rumblingGamepad, (short) 0, (short) 0, 0);
        }
        rumblingGamepad = 0;
    }

    private static float axis(long handle, int axis) {
        return SDLGamepad.SDL_GetGamepadAxis(handle, axis) / 32767f;
    }

    static void moveCursor(Minecraft client, double dx, double dy) {
        var window = client.getWindow();
        float x = (float) Math.clamp(client.mouseHandler.xpos() + dx, 0, window.getScreenWidth() - 1);
        float y = (float) Math.clamp(client.mouseHandler.ypos() + dy, 0, window.getScreenHeight() - 1);
        SDLMouse.SDL_WarpMouseInWindow(window.handle(), x, y);
        client.mouseHandler.onMove(window.handle(), x, y, 0, 0);
    }

    static int shortcutKey(int key) {
        return SDLKeyboard.SDL_GetKeyFromScancode(key, (short) 0, false);
    }

    void close() {
        if (initialized) {
            stopRumble();
            opened.values().forEach(SDLGamepad::SDL_CloseGamepad);
            opened.clear();
            activeGamepad = 0;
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
            case LEFT_TRIGGER, RIGHT_TRIGGER -> throw new IllegalArgumentException("Triggers are gamepad axes");
        };
    }
}
