package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NinaShadersTest {
    private static final String PACK = "ComplementaryReimagined_r5.9.3.zip";

    @TempDir
    Path temporary;

    @Test
    void setsPotatoOnFreshWindowsAndMacInstances() throws Exception {
        var versions = NinaInstallation.Versions.bundled();
        var windows = NinaInstallation.dataDirectory("Windows 11", temporary.resolve("Roaming AppData").toString(),
                temporary);
        var mac = NinaInstallation.dataDirectory("Mac OS X", null, temporary);
        for (Path root : new Path[]{windows, mac}) {
            Path game = new NinaInstallation(root, versions).game();
            Path pack = game.resolve("shaderpacks").resolve(PACK);
            Files.createDirectories(pack.getParent());
            writeArchive(pack, "shaders/shaders.properties",
                    "profile.POTATO = SHADOW_QUALITY=-1 shadowDistance=64.0\r\nprofile.LOW = SHADOW_QUALITY=0\r\n");

            NinaShaders.configure(game);

            assertEquals("SHADOW_QUALITY=-1\nshadowDistance=64.0\n",
                    Files.readString(pack.resolveSibling(PACK + ".txt")));
            assertEquals("enableShaders=true\nshaderPack=" + PACK + "\n",
                    Files.readString(game.resolve("config/iris.properties")));
        }
    }

    @Test
    void keepsExistingShaderPreferencesWhenRunAgain() throws Exception {
        Path config = temporary.resolve("config/iris.properties");
        Path preset = temporary.resolve("shaderpacks").resolve(PACK + ".txt");
        Files.createDirectories(config.getParent());
        Files.createDirectories(preset.getParent());
        String preferences = "enableShaders=false\r\nshaderPack=AnotherPack.zip\r\n";
        String custom = "BLOOM_STRENGTH=0.15\n";
        Files.writeString(config, preferences);
        Files.writeString(preset, custom);

        NinaShaders.configure(temporary);

        assertEquals(preferences, Files.readString(config));
        assertEquals(custom, Files.readString(preset));
    }

    @Test
    void detectsAlternateModByFabricIdRatherThanItsFilename() throws Exception {
        Path mods = Files.createDirectory(temporary.resolve("mods"));
        Files.writeString(mods.resolve("notes.txt"), "ignored");
        writeArchive(mods.resolve("other.jar"), "fabric.mod.json", "{\"id\":\"other\"}");
        writeArchive(mods.resolve("no-metadata.jar"), "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n");
        NinaShaders.checkInstalledMods(temporary);

        Path alternate = mods.resolve("rendering.JAR");
        writeArchive(alternate, "fabric.mod.json", "{\"id\":\"sodium\"}");
        var error = assertThrows(IOException.class, () -> NinaShaders.checkInstalledMods(temporary));
        assertTrue(error.getMessage().contains("rendering.JAR"));
        assertTrue(Files.exists(alternate));
    }

    @Test
    void reusesVerifiedFilesAndStopsBeforeReplacingMismatchedFiles() throws Exception {
        Path pack = temporary.resolve("shaderpacks").resolve(PACK);
        Files.createDirectories(pack.getParent());
        writeArchive(pack, "shaders/shaders.properties", "profile.POTATO = SHADOW_QUALITY=-1\n");
        byte[] original = Files.readAllBytes(pack);
        String sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(original));
        var file = new GameFiles.Download("shaderpacks/" + PACK, "https://cdn.modrinth.com/unused", sha1);

        NinaShaders.install(temporary, List.of(file));

        assertEquals("SHADOW_QUALITY=-1\n", Files.readString(pack.resolveSibling(PACK + ".txt")));
        assertTrue(Files.isDirectory(temporary.resolve("mods")));
        Files.writeString(pack, "different file");
        assertThrows(IOException.class, () -> NinaShaders.install(temporary, List.of(file)));
        assertEquals("different file", Files.readString(pack));
    }

    @Test
    void requiresTheGameVersionExpectedByThePinnedShaderComponents() {
        var older = new NinaInstallation(temporary, new NinaInstallation.Versions("26.2", "loader", "api", "nina"));
        assertThrows(IOException.class, () -> NinaShaders.install(older));
    }

    private static void writeArchive(Path path, String name, String content) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }
}
