package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NinaInstallationTest {
    @TempDir
    Path temporary;

    @Test
    void keepsTheLegacyCompatibilityChoiceAndPersistsSodiumWithoutEditingShaderSettings() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        Path config = installation.game().resolve("config/iris.properties");
        Files.createDirectories(config.getParent());
        Files.writeString(config, "enableShaders=false\n");
        assertEquals(GraphicsMode.SHADERS, installation.graphicsMode());

        Path preference = temporary.resolve("disable-shader-mods");
        Files.createFile(preference);
        assertEquals(GraphicsMode.COMPATIBLE, installation.graphicsMode());
        installation.saveGraphicsMode(GraphicsMode.SODIUM);
        assertEquals(GraphicsMode.SODIUM, new NinaInstallation(temporary, installation.versions()).graphicsMode());
        installation.saveGraphicsMode(GraphicsMode.COMPATIBLE);
        assertEquals("", Files.readString(preference));
        installation.saveGraphicsMode(GraphicsMode.SHADERS);
        assertFalse(Files.exists(preference));
        assertEquals(GraphicsMode.SHADERS, installation.graphicsMode());
        assertEquals("enableShaders=false\n", Files.readString(config));
    }

    @Test
    void distinguishesDefaultGraphicsBackendFromAnExplicitChoice() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        var options = installation.game().resolve("options.txt");
        Files.createDirectories(options.getParent());
        Files.writeString(options, "lang:zh_cn\n");
        assertTrue(installation.usesDefaultGraphicsBackend());
        Files.writeString(options, "preferredGraphicsBackend:\"default\"\n");
        assertTrue(installation.usesDefaultGraphicsBackend());
        Files.writeString(options, "preferredGraphicsBackend:\"opengl\"\n");
        assertFalse(installation.usesDefaultGraphicsBackend());
    }

    @Test
    void preparesIsolatedInstanceWithTheBundledGameAndMods() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        installation.prepare();

        assertEquals("26.3", installation.versions().minecraft());
        assertEquals("0.20.1", installation.versions().fabricLoader());
        assertEquals("0.168.0+26.3", installation.versions().fabricApi());
        assertTrue(Files.isDirectory(installation.saves()));
        assertEquals("lang:zh_cn\ngamma:1.0\n", Files.readString(installation.game().resolve("options.txt")));
        Path mods = installation.game().resolve("mods");
        try (var installed = Files.list(mods)) {
            assertEquals(Set.of("Nina.jar", "Fabric-API.jar"),
                    installed.map(path -> path.getFileName().toString()).collect(Collectors.toSet()));
        }
        for (String mod : new String[]{"Nina.jar", "Fabric-API.jar"}) {
            try (var expected = getClass().getResourceAsStream("/mods/" + mod)) {
                assertArrayEquals(expected.readAllBytes(), Files.readAllBytes(mods.resolve(mod)));
            }
        }
    }

    @Test
    void preparingAgainKeepsWorldAndSettingsAndRestoresBundledMod() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        installation.prepare();
        Path world = installation.saves().resolve("my-world/level.dat");
        Path config = installation.game().resolve("options.txt");
        Path mod = temporary.resolve("instances/nina/minecraft/mods/Nina.jar");
        Files.createDirectories(world.getParent());
        Files.writeString(world, "world-data");
        String settings = "lang:ja_jp\nmusic:0.2\ngamma:0.35\n";
        Files.writeString(config, settings);
        Files.writeString(mod, "invalid");

        installation.prepare();

        assertEquals("world-data", Files.readString(world));
        assertEquals(settings, Files.readString(config));
        try (var expected = getClass().getResourceAsStream("/mods/Nina.jar")) {
            assertArrayEquals(expected.readAllBytes(), Files.readAllBytes(mod));
        }
    }

    @Test
    void addsDefaultsWhenAnExistingOptionsFileHasNeitherSetting() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        Files.createDirectories(installation.game());
        Path options = installation.game().resolve("options.txt");
        Files.writeString(options, "soundCategory_music:0.25\r\nfullscreen:false");

        installation.prepare();
        installation.prepare();

        assertEquals("soundCategory_music:0.25\r\nfullscreen:false\r\nlang:zh_cn\r\ngamma:1.0\r\n",
                Files.readString(options));
    }

    @Test
    void addsMaximumBrightnessWhenAnExistingOptionsFileOnlyHasLanguage() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        Files.createDirectories(installation.game());
        Path options = installation.game().resolve("options.txt");
        Files.writeString(options, "lang:ja_jp\n");

        installation.prepare();

        assertEquals("lang:ja_jp\ngamma:1.0\n", Files.readString(options));
    }

    @Test
    void choosesTheApplicationDataDirectoryForEachSystem() throws Exception {
        Path appData = temporary.resolve("custom");
        assertEquals(appData.resolve("Nina"),
                NinaInstallation.dataDirectory("Windows 11", appData.toString(), temporary));
        assertEquals(temporary.resolve("AppData/Roaming/Nina"),
                NinaInstallation.dataDirectory("Windows 11", null, temporary));
        assertEquals(temporary.resolve("AppData/Roaming/Nina"),
                NinaInstallation.dataDirectory("Windows 11", "", temporary));
        assertEquals(temporary.resolve("Library/Application Support/Nina"),
                NinaInstallation.dataDirectory("Mac OS X", null, temporary));
        assertEquals(NinaInstallation.Versions.bundled(), NinaInstallation.current().versions());
        var installation = new NinaInstallation(temporary.resolve("Nina"), NinaInstallation.Versions.bundled());
        assertEquals(temporary.resolve(".minecraft"), installation.gameFiles("windows").existingInstallations().getFirst());
        assertEquals(temporary.resolve("minecraft"), installation.gameFiles("osx").existingInstallations().getFirst());
    }

    @Test
    void usesAnOptionalLocalNameWithoutAnAccount() throws Exception {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        assertEquals("Charles", installation.localName("charles"));
        assertEquals("Player", installation.localName("小布"));
        assertThrows(IOException.class, () -> installation.saveName("name with spaces"));
        installation.saveName("Local_123");
        assertEquals("Local_123", installation.localName("charles"));
        Files.writeString(temporary.resolve("player-name.txt"), "invalid name");
        assertEquals("Charles", installation.localName("charles"));
    }

    @Test
    void onlyAcceptsInstalledJavaVersionsThatCanRunMinecraft263() throws IOException {
        var installation = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        assertEquals("javaw.exe", installation.gameJava("windows").getFileName().toString());
        assertFalse(NinaInstallation.supportsGame(temporary));
        Path release = temporary.resolve("release");
        Files.writeString(release, "JAVA_VERSION=\"23.0.1\"\n");
        assertFalse(NinaInstallation.supportsGame(temporary));
        Files.writeString(release, "JAVA_VERSION=\"25.0.2\"\n");
        assertTrue(NinaInstallation.supportsGame(temporary));
        Files.writeString(release, "JAVA_VERSION=\"invalid\"\n");
        assertFalse(NinaInstallation.supportsGame(temporary));
    }
}
