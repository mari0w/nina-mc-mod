package com.ninamc;

import com.ninamc.core.Settings;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

final class ClientGamepads {
    NinaClient.Buttons read(Settings settings) {
        boolean sort = false;
        boolean chain = false;
        try (MemoryStack memory = MemoryStack.stackPush()) {
            GLFWGamepadState state = GLFWGamepadState.malloc(memory);
            for (int device = GLFW.GLFW_JOYSTICK_1; device <= GLFW.GLFW_JOYSTICK_LAST; device++) {
                if (GLFW.glfwJoystickIsGamepad(device) && GLFW.glfwGetGamepadState(device, state)) {
                    sort |= settings.sortGamepad().matches(button -> state.buttons(button.ordinal()) == GLFW.GLFW_PRESS);
                    chain |= settings.chainGamepad().matches(button -> state.buttons(button.ordinal()) == GLFW.GLFW_PRESS);
                }
            }
        }
        return new NinaClient.Buttons(sort, chain);
    }

    void close() {
    }
}
