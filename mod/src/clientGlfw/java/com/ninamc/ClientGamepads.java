package com.ninamc;

import com.ninamc.core.GamepadImpact;
import com.ninamc.core.GamepadInput;
import com.ninamc.core.GamepadInput.Stick;
import com.ninamc.core.Settings.GamepadButton;
import java.util.EnumSet;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

final class ClientGamepads {
    GamepadInput read() {
        GamepadInput idle = GamepadInput.EMPTY;
        try (MemoryStack memory = MemoryStack.stackPush()) {
            GLFWGamepadState state = GLFWGamepadState.malloc(memory);
            for (int device = GLFW.GLFW_JOYSTICK_1; device <= GLFW.GLFW_JOYSTICK_LAST; device++) {
                if (GLFW.glfwJoystickIsGamepad(device) && GLFW.glfwGetGamepadState(device, state)) {
                    var buttons = EnumSet.noneOf(GamepadButton.class);
                    for (var button : GamepadButton.values()) {
                        boolean down = switch (button) {
                            case LEFT_TRIGGER -> state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER) > 0;
                            case RIGHT_TRIGGER -> state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) > 0;
                            default -> state.buttons(button.ordinal()) == GLFW.GLFW_PRESS;
                        };
                        if (down) {
                            buttons.add(button);
                        }
                    }
                    var sample = new GamepadInput(buttons,
                        Stick.filtered(state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X), state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y)),
                        Stick.filtered(state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X), state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y)));
                    if (sample.active()) {
                        return sample;
                    }
                    idle = sample;
                }
            }
        }
        return idle;
    }

    static void moveCursor(Minecraft client, double dx, double dy) {
        var window = client.getWindow();
        GLFW.glfwSetCursorPos(ClientPlatform.windowHandle(window),
            Math.clamp(client.mouseHandler.xpos() + dx, 0, window.getScreenWidth() - 1),
            Math.clamp(client.mouseHandler.ypos() + dy, 0, window.getScreenHeight() - 1));
    }

    static int shortcutKey(int key) {
        return key;
    }

    static boolean supportsRumble() {
        return false;
    }

    void rumble(GamepadImpact impact) {
    }

    void stopRumble() {
    }

    void close() {
    }
}
