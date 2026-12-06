package com.ninamc.core;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public record Settings(int chainLimit, int treeLimit, String sortKey, String chainKey,
                       GamepadBinding sortGamepad, GamepadBinding chainGamepad,
                       boolean minimapEnabled, GamepadControls gamepadControls,
                       String lightLevelsKey, boolean lightLevelsEnabled, boolean friendlyFireEnabled,
                       boolean furnitureOutlineEnabled) {
    public static final int MAX_CHAIN_LIMIT = 128;
    public static final int MAX_TREE_LIMIT = 256;
    private static final int DEFAULT_CHAIN_LIMIT = 32;
    public static final String DEFAULT_SORT_KEY = "key.keyboard.r";
    public static final String DEFAULT_CHAIN_KEY = "key.keyboard.grave.accent";
    public static final String DEFAULT_LIGHT_LEVELS_KEY = "key.keyboard.f7";
    private static final String DEFAULT_SORT_GAMEPAD = "LEFT_BUMPER+RIGHT_BUMPER";
    private static final String DEFAULT_CHAIN_GAMEPAD = "B";

    public Settings(int chainLimit, String sortKey, String chainKey, GamepadBinding sortGamepad,
                    GamepadBinding chainGamepad, boolean minimapEnabled) {
        this(chainLimit, sortKey, chainKey, sortGamepad, chainGamepad, minimapEnabled, GamepadControls.from(new Properties()));
    }

    public Settings(int chainLimit, String sortKey, String chainKey, GamepadBinding sortGamepad,
                    GamepadBinding chainGamepad, boolean minimapEnabled, GamepadControls gamepadControls) {
        this(chainLimit, legacyTreeLimit(chainLimit), sortKey, chainKey, sortGamepad, chainGamepad,
            minimapEnabled, gamepadControls, DEFAULT_LIGHT_LEVELS_KEY, false, false, false);
    }

    public static Properties defaults() {
        Properties defaults = new Properties();
        defaults.setProperty("chainLimit", Integer.toString(DEFAULT_CHAIN_LIMIT));
        defaults.setProperty("treeLimit", Integer.toString(MAX_TREE_LIMIT));
        defaults.setProperty("sortKey", DEFAULT_SORT_KEY);
        defaults.setProperty("chainKey", DEFAULT_CHAIN_KEY);
        defaults.setProperty("sortGamepad", DEFAULT_SORT_GAMEPAD);
        defaults.setProperty("chainGamepad", DEFAULT_CHAIN_GAMEPAD);
        defaults.setProperty("minimapEnabled", "true");
        defaults.setProperty("lightLevelsKey", DEFAULT_LIGHT_LEVELS_KEY);
        defaults.setProperty("lightLevelsEnabled", "false");
        defaults.setProperty("friendlyFireEnabled", "false");
        defaults.setProperty("furnitureOutlineEnabled", "false");
        return defaults;
    }

    public static Settings from(Properties properties) {
        int chainLimit = readLimit(properties, "chainLimit", DEFAULT_CHAIN_LIMIT, MAX_CHAIN_LIMIT);
        int treeLimit = readLimit(properties, "treeLimit", legacyTreeLimit(chainLimit), MAX_TREE_LIMIT);
        GamepadControls controls = GamepadControls.from(properties);
        var sortBinding = GamepadControls.readBinding(properties, "sortGamepad", DEFAULT_SORT_GAMEPAD, "LEFT_BUMPER+Y");
        if (GamepadControls.hasLegacyLayout(properties) && sortBinding.buttons().equals(Set.of(GamepadButton.RIGHT_THUMB))
                && sortBinding.equals(controls.binding(GamepadControls.Action.SNEAK))) {
            sortBinding = GamepadBinding.parse(DEFAULT_SORT_GAMEPAD);
        }
        return new Settings(
            chainLimit, treeLimit,
            properties.getProperty("sortKey", DEFAULT_SORT_KEY).trim(),
            properties.getProperty("chainKey", DEFAULT_CHAIN_KEY).trim(),
            sortBinding,
            GamepadControls.readBinding(properties, "chainGamepad", DEFAULT_CHAIN_GAMEPAD, "LEFT_BUMPER"),
            !properties.getProperty("minimapEnabled", "true").strip().equalsIgnoreCase("false"),
            controls,
            properties.getProperty("lightLevelsKey", DEFAULT_LIGHT_LEVELS_KEY).trim(),
            "true".equalsIgnoreCase(properties.getProperty("lightLevelsEnabled", "false").strip()),
            "true".equalsIgnoreCase(properties.getProperty("friendlyFireEnabled", "false").strip()),
            "true".equalsIgnoreCase(properties.getProperty("furnitureOutlineEnabled", "false").strip())
        );
    }

    private static int legacyTreeLimit(int chainLimit) {
        return chainLimit == DEFAULT_CHAIN_LIMIT ? MAX_TREE_LIMIT : chainLimit;
    }

    private static int readLimit(Properties properties, String key, int fallback, int max) {
        try {
            return Math.clamp(Integer.parseInt(properties.getProperty(key, Integer.toString(fallback)).trim()), 1, max);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public Properties toProperties() {
        Properties values = new Properties();
        values.setProperty("chainLimit", Integer.toString(chainLimit));
        values.setProperty("treeLimit", Integer.toString(treeLimit));
        values.setProperty("sortKey", sortKey);
        values.setProperty("chainKey", chainKey);
        values.setProperty("sortGamepad", sortGamepad.propertyValue());
        values.setProperty("chainGamepad", chainGamepad.propertyValue());
        values.setProperty("minimapEnabled", Boolean.toString(minimapEnabled));
        values.setProperty("lightLevelsKey", lightLevelsKey);
        values.setProperty("lightLevelsEnabled", Boolean.toString(lightLevelsEnabled));
        values.setProperty("friendlyFireEnabled", Boolean.toString(friendlyFireEnabled));
        values.setProperty("furnitureOutlineEnabled", Boolean.toString(furnitureOutlineEnabled));
        gamepadControls.writeTo(values);
        return values;
    }

    public Settings withLightLevelsEnabled(boolean enabled) {
        return new Settings(chainLimit, treeLimit, sortKey, chainKey, sortGamepad, chainGamepad,
            minimapEnabled, gamepadControls, lightLevelsKey, enabled, friendlyFireEnabled, furnitureOutlineEnabled);
    }

    public enum GamepadButton {
        A, B, X, Y, LEFT_BUMPER, RIGHT_BUMPER, BACK, START, GUIDE,
        LEFT_THUMB, RIGHT_THUMB, DPAD_UP, DPAD_RIGHT, DPAD_DOWN, DPAD_LEFT, LEFT_TRIGGER, RIGHT_TRIGGER
    }

    public record GamepadBinding(Set<GamepadButton> buttons) {
        public GamepadBinding {
            buttons = Set.copyOf(buttons);
        }

        static GamepadBinding parse(String value, String fallback) {
            try {
                return parse(value);
            } catch (IllegalArgumentException invalidBinding) {
                return parse(fallback);
            }
        }

        public static GamepadBinding parse(String value) {
            String normalized = value.trim().toUpperCase(Locale.ROOT);
            EnumSet<GamepadButton> buttons = EnumSet.noneOf(GamepadButton.class);
            if (!normalized.equals("NONE")) {
                for (String part : normalized.split("\\+", -1)) {
                    buttons.add(GamepadButton.valueOf(part.trim()));
                }
            }
            return new GamepadBinding(buttons);
        }

        public String propertyValue() {
            return buttons.isEmpty() ? "NONE" : buttons.stream()
                .sorted().map(GamepadButton::name).collect(Collectors.joining("+"));
        }

        public boolean matches(Predicate<GamepadButton> buttonDown) {
            return !buttons.isEmpty() && buttons.stream().allMatch(buttonDown);
        }
    }
}
