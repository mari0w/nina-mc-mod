package com.ninamc.core;

import com.ninamc.core.Settings.GamepadBinding;
import com.ninamc.core.Settings.GamepadButton;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public record GamepadControls(boolean enabled, boolean rumbleEnabled, Map<Action, GamepadBinding> bindings) {
    public GamepadControls {
        bindings = Map.copyOf(bindings);
    }

    public static GamepadControls from(Properties properties) {
        var bindings = new EnumMap<Action, GamepadBinding>(Action.class);
        for (Action action : Action.values()) {
            bindings.put(action, GamepadBinding.parse(
                properties.getProperty(action.property(), action.standard), action.standard));
        }
        return new GamepadControls(defaultOn(properties, "gamepad.enabled"),
            defaultOn(properties, "gamepad.rumble"), bindings);
    }

    private static boolean defaultOn(Properties properties, String key) {
        return !"false".equalsIgnoreCase(properties.getProperty(key, "true").strip());
    }

    public void writeTo(Properties properties) {
        properties.setProperty("gamepad.enabled", Boolean.toString(enabled));
        properties.setProperty("gamepad.rumble", Boolean.toString(rumbleEnabled));
        for (Action action : Action.values()) {
            properties.setProperty(action.property(), binding(action).propertyValue());
        }
    }

    public GamepadBinding binding(Action action) {
        return bindings.get(action);
    }

    public boolean down(Action action, Set<GamepadButton> held) {
        var binding = binding(action);
        if (!binding.matches(held::contains)) {
            return false;
        }
        for (var other : bindings.values()) {
            if (other.buttons().size() > binding.buttons().size()
                    && other.buttons().containsAll(binding.buttons()) && other.matches(held::contains)) {
                return false;
            }
        }
        return true;
    }

    public enum Action {
        JUMP("A"), ATTACK("RIGHT_TRIGGER"), USE("LEFT_TRIGGER"), INVENTORY("Y"),
        SPRINT("LEFT_THUMB"), SNEAK("RIGHT_THUMB"), PREVIOUS_SLOT("LEFT_BUMPER"), NEXT_SLOT("RIGHT_BUMPER"),
        SWAP_HANDS("X"), DROP("B"), PAUSE("START"), PICK_BLOCK("DPAD_LEFT"), CHAT("DPAD_RIGHT"),
        PERSPECTIVE("DPAD_UP+Y");

        private final String standard;

        Action(String standard) {
            this.standard = standard;
        }

        public String property() {
            return "gamepad." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
