package com.ninamc.core;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class SettingsFile {
    private SettingsFile() {
    }

    public static Settings load(Path file) throws IOException {
        if (Files.notExists(file)) {
            Settings defaults = Settings.from(Settings.defaults());
            save(file, defaults);
            return defaults;
        }

        Properties values = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            values.load(reader);
        }
        return Settings.from(values);
    }

    public static void save(Path file, Settings settings) throws IOException {
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "nina-settings-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary)) {
                settings.toProperties().store(writer, "Nina");
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
