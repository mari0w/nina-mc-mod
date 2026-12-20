package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NinaAvaritiaTest {
    @TempDir
    Path temporary;

    private static final String MOD = "mods/avaritia-test.jar";

    @Test
    void checksThePinnedOfficialVersion() {
        var artifact = NinaAvaritia.DISTRIBUTION;
        assertEquals("mods/Re-Avaritia-fabric-26.3-1.4.5.jar", artifact.path());
        assertEquals("https://cdn.modrinth.com/data/QeB3NRC5/versions/Rkl6MLaO/Re-Avaritia-fabric-26.3-1.4.5.jar",
                artifact.url());
        assertEquals("e3ddc4e31ea3a667f2a25f3697fd523375aa2c84", artifact.sha1());
    }

    @Test
    void refusesToInstallOnAnotherMinecraftVersion() {
        var site = new NinaInstallation(temporary, new NinaInstallation.Versions("1.21.8", "0.20.1", "test", "test"));
        assertThrows(IOException.class, () -> NinaAvaritia.install(site));
        assertFalse(Files.exists(site.game()));
    }

    @Test
    void installsOnceAndReusesVerifiedModWithAnyFilename() throws Exception {
        Path game = temporary.resolve("game");
        byte[] content = archive("avaritia");
        var requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/mod", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(200, content.length);
            try (var output = exchange.getResponseBody()) { output.write(content); }
        });
        server.start();
        var file = new GameFiles.Download(MOD, "http://127.0.0.1:" + server.getAddress().getPort() + "/mod", sha1(content));
        try {
            NinaAvaritia.install(game, file);
            assertArrayEquals(content, Files.readAllBytes(game.resolve(MOD)));
            assertEquals(1, requests.get());
        } finally {
            server.stop(0);
        }

        // Offline relaunches are safe, even with renamed official JARs.
        NinaAvaritia.install(game, file);
        Path renamed = game.resolve("mods/renamed.JAR");
        Files.move(game.resolve(MOD), renamed);
        Files.write(game.resolve("mods/unrelated.jar"), archive("other"));
        Files.writeString(game.resolve("mods/notes.txt"), "leave intact");
        NinaAvaritia.install(game, file);
        assertFalse(Files.exists(game.resolve(MOD)));
        assertArrayEquals(content, Files.readAllBytes(renamed));
        assertEquals("leave intact", Files.readString(game.resolve("mods/notes.txt")));
        assertEquals(1, requests.get());

        Files.write(game.resolve(MOD), content);
        assertThrows(IOException.class, () -> NinaAvaritia.install(game, file));
        assertArrayEquals(content, Files.readAllBytes(renamed));
        assertArrayEquals(content, Files.readAllBytes(game.resolve(MOD)));
    }

    @Test
    void refusesOtherVersionWithoutChangingIt() throws Exception {
        Path game = temporary.resolve("game");
        Path other = game.resolve("mods/different.jar");
        Files.createDirectories(other.getParent());
        byte[] existing = archive("avaritia");
        byte[] expected = archive("different");
        Files.write(other, existing);
        var file = new GameFiles.Download(MOD, "unused", sha1(expected));
        assertThrows(IOException.class, () -> NinaAvaritia.install(game, file));
        assertArrayEquals(existing, Files.readAllBytes(other));

        Files.move(other, game.resolve(MOD));
        assertThrows(IOException.class, () -> NinaAvaritia.install(game, file));
        assertArrayEquals(existing, Files.readAllBytes(game.resolve(MOD)));
    }

    @Test
    void rejectsIncompleteOrWrongDownloadsAndLeavesNoPartialJar() throws Exception {
        Path game = temporary.resolve("game");
        byte[] wrong = archive("other");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/mod", exchange -> {
            exchange.sendResponseHeaders(200, wrong.length);
            try (var output = exchange.getResponseBody()) { output.write(wrong); }
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/mod";
        try {
            assertThrows(IOException.class, () -> NinaAvaritia.install(game,
                    new GameFiles.Download(MOD, url, sha1(archive("avaritia")))));
            assertThrows(IOException.class, () -> NinaAvaritia.install(game,
                    new GameFiles.Download(MOD, url, sha1(wrong))));
        } finally {
            server.stop(0);
        }
        assertFalse(Files.exists(game.resolve(MOD)));
        try (var entries = Files.list(game)) {
            assertEquals(1L, entries.count()); // Only the mods directory remains.
        }
    }

    private static byte[] archive(String id) throws IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\"}").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static String sha1(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
    }
}
