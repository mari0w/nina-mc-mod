package com.ninamc.core;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public record Settings(int chainLimit, String sortKey, String chainKey,
                       GamepadBinding sortGamepad, GamepadBinding chainGamepad,
                       boolean minimapEnabled, Set<String> minimapFriends) {
    public static final int MAX_CHAIN_LIMIT = 128;
    private static final int DEFAULT_CHAIN_LIMIT = 32;
    public static final String DEFAULT_SORT_KEY = "key.keyboard.r";
    public static final String DEFAULT_CHAIN_KEY = "key.keyboard.grave.accent";
    private static final String DEFAULT_SORT_GAMEPAD = "LEFT_BUMPER+Y";
    private static final String DEFAULT_CHAIN_GAMEPAD = "LEFT_BUMPER";

    public Settings {
        minimapFriends = Set.copyOf(minimapFriends);
    }

    public static Properties defaults() {
        Properties defaults = new Properties();
        defaults.setProperty("chainLimit", Integer.toString(DEFAULT_CHAIN_LIMIT));
        defaults.setProperty("sortKey", DEFAULT_SORT_KEY);
        defaults.setProperty("chainKey", DEFAULT_CHAIN_KEY);
        defaults.setProperty("sortGamepad", DEFAULT_SORT_GAMEPAD);
        defaults.setProperty("chainGamepad", DEFAULT_CHAIN_GAMEPAD);
        defaults.setProperty("minimapEnabled", "true");
        defaults.setProperty("minimapFriends", "");
        return defaults;
    }

    public static Settings from(Properties properties) {
        int chainLimit = DEFAULT_CHAIN_LIMIT;
        try {
            chainLimit = Integer.parseInt(properties.getProperty("chainLimit", Integer.toString(DEFAULT_CHAIN_LIMIT)).trim());
        } catch (NumberFormatException ignored) {
        }
        return new Settings(
            Math.clamp(chainLimit, 1, MAX_CHAIN_LIMIT),
            properties.getProperty("sortKey", DEFAULT_SORT_KEY).trim(),
            properties.getProperty("chainKey", DEFAULT_CHAIN_KEY).trim(),
            GamepadBinding.parse(properties.getProperty("sortGamepad", DEFAULT_SORT_GAMEPAD), DEFAULT_SORT_GAMEPAD),
            GamepadBinding.parse(properties.getProperty("chainGamepad", DEFAULT_CHAIN_GAMEPAD), DEFAULT_CHAIN_GAMEPAD),
            !properties.getProperty("minimapEnabled", "true").strip().equalsIgnoreCase("false"),
            parseFriendNames(properties.getProperty("minimapFriends", ""))
        );
    }

    public Properties toProperties() {
        Properties values = new Properties();
        values.setProperty("chainLimit", Integer.toString(chainLimit));
        values.setProperty("sortKey", sortKey);
        values.setProperty("chainKey", chainKey);
        values.setProperty("sortGamepad", sortGamepad.propertyValue());
        values.setProperty("chainGamepad", chainGamepad.propertyValue());
        values.setProperty("minimapEnabled", Boolean.toString(minimapEnabled));
        values.setProperty("minimapFriends", minimapFriendsText());
        return values;
    }

    public static Set<String> parseFriendNames(String value) {
        return Arrays.stream(value.split(","))
            .map(name -> name.strip().toLowerCase(Locale.ROOT))
            .filter(name -> !name.isEmpty())
            .collect(Collectors.toSet());
    }

    public String minimapFriendsText() {
        return minimapFriends.stream().sorted().collect(Collectors.joining(", "));
    }

    public boolean isMinimapFriend(String playerName) {
        return minimapFriends.contains(playerName.toLowerCase(Locale.ROOT));
    }

    public enum GamepadButton {
        A, B, X, Y, LEFT_BUMPER, RIGHT_BUMPER, BACK, START, GUIDE,
        LEFT_THUMB, RIGHT_THUMB, DPAD_UP, DPAD_RIGHT, DPAD_DOWN, DPAD_LEFT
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
