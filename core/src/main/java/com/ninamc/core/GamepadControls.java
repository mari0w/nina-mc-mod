package com.ninamc.core;

import com.ninamc.core.Settings.GamepadBinding;
import com.ninamc.core.Settings.GamepadButton;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public record GamepadControls(boolean enabled, boolean rumbleEnabled, Map<Action, GamepadBinding> bindings) {
    private static final String LAYOUT_PROPERTY = "gamepad.layout";
    private static final String CURRENT_LAYOUT = "controlify-v2";

    public GamepadControls {
        bindings = Map.copyOf(bindings);
    }

    public static GamepadControls from(Properties properties) {
        var bindings = new EnumMap<Action, GamepadBinding>(Action.class);
        for (Action action : Action.values()) {
            bindings.put(action, readBinding(properties, action.property(), action.standard, action.legacy));
        }
        return new GamepadControls(defaultOn(properties, "gamepad.enabled"),
            defaultOn(properties, "gamepad.rumble"), bindings);
    }

    private static boolean defaultOn(Properties properties, String key) {
        return !"false".equalsIgnoreCase(properties.getProperty(key, "true").strip());
    }

    public void writeTo(Properties properties) {
        properties.setProperty(LAYOUT_PROPERTY, CURRENT_LAYOUT);
        properties.setProperty("gamepad.enabled", Boolean.toString(enabled));
        properties.setProperty("gamepad.rumble", Boolean.toString(rumbleEnabled));
        for (Action action : Action.values()) {
            properties.setProperty(action.property(), binding(action).propertyValue());
        }
    }

    public GamepadBinding binding(Action action) {
        return bindings.get(action);
    }

    static boolean hasLegacyLayout(Properties properties) {
        String layout = properties.getProperty(LAYOUT_PROPERTY);
        return layout == null || layout.equals("controlify");
    }

    static GamepadBinding readBinding(Properties properties, String key, String standard, String legacy) {
        var binding = GamepadBinding.parse(properties.getProperty(key, standard), standard);
        if (legacy != null && !properties.containsKey(LAYOUT_PROPERTY) && binding.equals(GamepadBinding.parse(legacy))) {
            return GamepadBinding.parse(standard);
        }
        return binding;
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
        SWAP_HANDS("X"), DROP("DPAD_DOWN", "B"), PAUSE("START"), PICK_BLOCK("DPAD_LEFT"),
        CHAT("DPAD_UP", "DPAD_RIGHT"), PERSPECTIVE("BACK", "DPAD_UP+Y"),
        TOGGLE_LIGHT_LEVELS("B+DPAD_RIGHT"), CUSTOMIZE_FURNITURE("DPAD_RIGHT");

        private final String standard;
        private final String legacy;

        Action(String standard) {
            this(standard, null);
        }

        Action(String standard, String legacy) {
            this.standard = standard;
            this.legacy = legacy;
        }

        public String property() {
            return "gamepad." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
