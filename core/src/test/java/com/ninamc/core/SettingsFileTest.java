package com.ninamc.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ninamc.core.Settings.GamepadBinding;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SettingsFileTest {
    @TempDir
    Path directory;

    @Test
    void createsMissingConfigurationWithTheExistingKeyboardAndGamepadDefaults() throws IOException {
        Path file = directory.resolve("config/nina-mc-mod.properties");
        Settings defaults = Settings.from(Settings.defaults());

        assertEquals(defaults, SettingsFile.load(file));
        assertEquals(defaults, SettingsFile.load(file));
        try (var files = Files.list(file.getParent())) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void readsTheOriginalFileAndPersistsEveryEditedValue() throws IOException {
        Path file = directory.resolve("nina-mc-mod.properties");
        Files.writeString(file, """
            chainLimit=10
            sortKey=key.keyboard.f
            chainKey=key.keyboard.left.alt
            sortGamepad=LEFT_BUMPER+X
            chainGamepad=NONE
            minimapFriends=Alex, Nina
            """);

        assertEquals(new Settings(10, "key.keyboard.f", "key.keyboard.left.alt",
            GamepadBinding.parse("LEFT_BUMPER+X"), GamepadBinding.parse("NONE"), true),
            SettingsFile.load(file));

        Settings updated = new Settings(128, "key.keyboard.g", "key.keyboard.v",
            GamepadBinding.parse("NONE"), GamepadBinding.parse("DPad_Up+RIGHT_BUMPER"), false);
        SettingsFile.save(file, updated);

        assertEquals(updated, SettingsFile.load(file));
        assertEquals("RIGHT_BUMPER+DPAD_UP", updated.chainGamepad().propertyValue());
        assertFalse(Files.readString(file).contains("minimapFriends"));
    }

    @Test
    void cleansUpTheTemporaryFileWhenTheDestinationCannotBeReplaced() throws IOException {
        Path destination = Files.createDirectory(directory.resolve("nina-mc-mod.properties"));
        Path existing = Files.writeString(destination.resolve("existing"), "original");
        Settings defaults = Settings.from(Settings.defaults());

        assertThrows(IOException.class, () -> SettingsFile.save(destination, defaults));
        assertEquals("original", Files.readString(existing));
        try (var files = Files.list(directory)) {
            assertEquals(List.of(destination), files.toList());
        }
    }

    @Test
    void loadsExistingSettingsWithRetiredLightingOptions() throws IOException {
        Path file = directory.resolve("nina-mc-mod.properties");
        Files.writeString(file, "minimapEnabled=false\nlightLevelsEnabled=true\nlightLevelsKey=key.keyboard.f6\n"
            + "gamepad.toggle_light_levels=B+DPAD_RIGHT\n");
        Settings existing = SettingsFile.load(file);
        assertFalse(existing.minimapEnabled());
        SettingsFile.save(file, existing);
        assertEquals(existing, SettingsFile.load(file));
        var saved = Files.readString(file);
        assertFalse(saved.contains("lightLevels"));
        assertFalse(saved.contains("toggle_light_levels"));
    }
}
