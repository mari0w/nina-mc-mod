package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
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
        NinaShaders.checkInstalledMods(temporary, true);

        Path alternate = mods.resolve("rendering.JAR");
        writeArchive(alternate, "fabric.mod.json", "{\"id\":\"sodium\"}");
        var error = assertThrows(IOException.class, () -> NinaShaders.checkInstalledMods(temporary, true));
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

        NinaShaders.install(temporary, GraphicsMode.SHADERS, List.of(file));

        assertEquals("SHADOW_QUALITY=-1\n", Files.readString(pack.resolveSibling(PACK + ".txt")));
        assertTrue(Files.isDirectory(temporary.resolve("mods")));
        Files.writeString(pack, "different file");
        assertThrows(IOException.class, () -> NinaShaders.install(temporary, GraphicsMode.SHADERS, List.of(file)));
        assertEquals("different file", Files.readString(pack));
    }

    @Test
    void sodiumOnlyChecksTheRendererWithoutInstallingOrEditingShaders() throws Exception {
        Path renderer = temporary.resolve("mods/sodium-fabric-0.9.3+mc26.3.jar");
        Files.createDirectories(renderer.getParent());
        writeArchive(renderer, "fabric.mod.json", "{\"id\":\"sodium\"}");
        writeArchive(renderer.resolveSibling("alternate-iris.jar"), "fabric.mod.json", "{\"id\":\"iris\"}");
        String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(renderer)));
        var file = new GameFiles.Download("mods/" + renderer.getFileName(), "unused", checksum);
        NinaShaders.install(temporary, GraphicsMode.SODIUM, List.of(file));
        assertTrue(Files.notExists(temporary.resolve("shaderpacks")));
        assertTrue(Files.notExists(temporary.resolve("config/iris.properties")));
        assertThrows(IOException.class, () -> NinaShaders.checkInstalledMods(temporary, true));
        writeArchive(renderer.resolveSibling("another.jar"), "fabric.mod.json", "{\"id\":\"sodium\"}");
        assertThrows(IOException.class, () -> NinaShaders.install(temporary, GraphicsMode.SODIUM, List.of(file)));
    }

    @Test
    void installsOnlyVerifiedSodiumAndReusesItOffline() throws Exception {
        Path source = temporary.resolve("download.jar");
        writeArchive(source, "fabric.mod.json", "{\"id\":\"sodium\"}");
        byte[] content = Files.readAllBytes(source);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/renderer", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, content.length);
                exchange.getResponseBody().write(content);
            }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/renderer";
        String path = "mods/sodium-fabric-0.9.3+mc26.3.jar";
        String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(content));
        var renderer = new GameFiles.Download(path, url, checksum);
        try {
            var invalid = new GameFiles.Download(path, url, "0".repeat(40));
            assertThrows(IOException.class, () -> NinaShaders.install(temporary, GraphicsMode.SODIUM, List.of(invalid)));
            assertTrue(Files.notExists(temporary.resolve(path)));
            NinaShaders.install(temporary, GraphicsMode.SODIUM, List.of(renderer));
        } finally {
            server.stop(0);
        }
        NinaShaders.install(temporary, GraphicsMode.SODIUM, List.of(renderer));
        assertEquals(-1L, Files.mismatch(source, temporary.resolve(path)));
        assertTrue(Files.notExists(temporary.resolve("shaderpacks")));
        try (var entries = Files.list(temporary)) {
            assertTrue(entries.noneMatch(file -> file.getFileName().toString().startsWith(".nina-shaders-")));
        }
    }

    @Test
    void compatibilityModeDoesNotPrepareComponents() throws Exception {
        var site = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        NinaShaders.install(site, GraphicsMode.COMPATIBLE);
        assertTrue(Files.notExists(site.game()));
    }

    @Test
    void requiresTheGameVersionExpectedByThePinnedShaderComponents() {
        var older = new NinaInstallation(temporary, new NinaInstallation.Versions("26.2", "loader", "api", "nina"));
        assertThrows(IOException.class, () -> NinaShaders.install(older, GraphicsMode.SHADERS));
    }

    private static void writeArchive(Path path, String name, String content) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }
}
