package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameRuntimeTest {
    @TempDir
    Path temporary;

    @Test
    void launchesWithAnOfflineIdentityAndReusesVerifiedGameFiles() throws Exception {
        var installation = new NinaInstallation(temporary.resolve("Nina with spaces"),
                NinaInstallation.Versions.bundled());
        var runtime = temporary.resolve("runtime");
        var priorInstallation = temporary.resolve("old");
        var files = new GameFiles(runtime, List.of(temporary.resolve("missing"), priorInstallation));

        String versionPath = "versions/26.3/26.3";
        Path client = priorInstallation.resolve(versionPath + ".jar");
        Files.createDirectories(client.getParent());
        String classPath = LaunchProbe.class.getName().replace('.', '/') + ".class";
        try (var jar = new JarOutputStream(Files.newOutputStream(client));
             var probe = getClass().getResourceAsStream("/" + classPath)) {
            jar.putNextEntry(new JarEntry(classPath));
            probe.transferTo(jar);
            jar.closeEntry();
        }
        Path assets = write(priorInstallation, "assets/indexes/test.json", "{\"objects\":{}}");
        Path manifest = write(priorInstallation, versionPath + ".json", """
                {
                  "libraries": [],
                  "arguments": {"jvm":["-cp","${classpath}"], "game":["${auth_player_name}","${auth_access_token}"]},
                  "downloads": {"client":{"url":"unused","sha1":"%s"}},
                  "assetIndex":{"id":"test","url":"unused","sha1":"%s"}
                }
                """.formatted(sha1(client), sha1(assets)));
        write(runtime, "metadata/version-manifest.json", """
                {"versions":[{"id":"other"},{"id":"26.3","url":"unused","sha1":"%s"}]}
                """.formatted(sha1(manifest)));
        write(runtime, "metadata/fabric-26.3-0.20.1.json", """
                {"libraries":[],"arguments":{"jvm":[],"game":[]},"mainClass":"%s"}
                """.formatted(LaunchProbe.class.getName()));
        String system = System.getProperty("os.name").startsWith("Windows") ? "windows" : "osx";
        var launch = new GameRuntime(installation, files, system);
        for (int attempt = 0; attempt < 2; attempt++) {
            Process game = launch.launch("LocalPlayer", message -> {});
            assertTrue(game.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, game.exitValue());
            assertEquals("LocalPlayer:0", Files.readString(installation.root().resolve("last-launch.log")).strip());
        }
        assertFalse(Files.exists(installation.root().resolve("accounts.json")));
        assertFalse(Files.isSameFile(client, runtime.resolve(versionPath + ".jar")));
        assertEquals(sha1(client), sha1(runtime.resolve(versionPath + ".jar")));
    }

    @Test
    void selectsLibrariesAndArgumentsForWindowsAndMac() throws Exception {
        var vanilla = json("""
                {"libraries":[
                  {"downloads":{"artifact":{"path":"common.jar","url":"common","sha1":"abc"}}},
                  {"rules":[{"action":"allow","os":{"name":"windows"}}],
                   "downloads":{"artifact":{"path":"win.jar","url":"win","sha1":"def"}}},
                  {"rules":[{"action":"allow","os":{"name":"osx"}}],
                   "downloads":{"artifact":{"path":"mac.jar","url":"mac","sha1":"ghi"}}}
                ], "arguments":{"jvm":[
                  {"rules":[{"action":"allow","os":{"name":"osx"}}],"value":["-XstartOnFirstThread"]},
                  {"rules":[{"action":"allow","os":{"name":"windows"}}],"value":"-Dwindows=true"},
                  {"rules":[{"action":"allow","os":{"arch":"nina-test-architecture"}}],"value":"-Dunused=true"},
                  {"rules":[{"action":"allow"},{"action":"disallow"}],"value":"-Ddisabled=true"}
                ], "game":["--gameDir","${game_directory}",
                  {"rules":[{"action":"allow","features":{"is_demo_user":true}}],"value":"--demo"}]}}
                """);
        var fabric = json("""
                {"libraries":[
                  {"name":"net.fabricmc:loader:1.0","url":"https://maven.fabricmc.net/"},
                  {"name":"net.fabricmc:test:2","url":"https://maven.fabricmc.net/","sha1":"test"}
                ],"arguments":{"jvm":["-Dloader=true"],"game":[]},"mainClass":"KnotClient"}
                """);
        assertEquals("windows", GameRuntime.platform("Windows 11"));
        assertEquals("osx", GameRuntime.platform("Mac OS X"));
        assertThrows(IOException.class, () -> GameRuntime.platform("Solaris"));
        assertEquals(List.of("libraries/net/fabricmc/loader/1.0/loader-1.0.jar",
                "libraries/net/fabricmc/test/2/test-2.jar", "libraries/common.jar", "libraries/win.jar"),
                GameRuntime.libraries(vanilla, fabric, "windows").stream().map(GameFiles.Download::path).toList());
        assertEquals("libraries/mac.jar", GameRuntime.libraries(vanilla, fabric, "osx").getLast().path());
        var options = Map.of("game_directory", "C:\\Users\\游戏 Data");
        var windows = GameRuntime.launchArguments(vanilla, fabric, "windows", options);
        assertEquals(List.of("-Dwindows=true", "-Dloader=true", "KnotClient", "--gameDir", "C:\\Users\\游戏 Data"),
                windows.subList(1, windows.size()));
        var mac = GameRuntime.launchArguments(vanilla, fabric, "osx", options);
        assertTrue(mac.contains("-XstartOnFirstThread"));
        assertFalse(mac.contains("--demo"));
        assertFalse(mac.contains("-Ddisabled=true"));
        var matchingArchitecture = json("""
                {"arguments":{"jvm":[{"rules":[{"action":"allow","os":{"arch":"%s"}}],"value":"-Dmatched=true"}],"game":[]}}
                """.formatted(System.getProperty("os.arch")));
        assertTrue(GameRuntime.launchArguments(matchingArchitecture, fabric, "osx", Map.of()).contains("-Dmatched=true"));
        assertThrows(IOException.class, () -> GameRuntime.findVersion(json("{\"versions\":[]}"), "missing"));
    }

    @Test
    void assetNamesWithIdenticalContentsOnlyDownloadOnce() {
        var files = GameRuntime.assetDownloads(json("""
                {"objects":{"a":{"hash":"01234"},"b":{"hash":"01234"},"c":{"hash":"45678"}}}
                """));
        assertEquals(List.of("assets/objects/01/01234", "assets/objects/45/45678"),
                files.stream().map(GameFiles.Download::path).toList());
    }

    @Test
    void validatesPathsAndDownloadsBeforeInstallingFiles() throws Exception {
        var files = new GameFiles(temporary.resolve("runtime"), List.of());
        assertEquals("meta.fabricmc.net", GameFiles.downloadUri("https://meta.fabricmc.net/path").getHost());
        assertThrows(IOException.class, () -> GameFiles.downloadUri("https://unknown.example/file"));
        assertThrows(IOException.class, () -> GameFiles.downloadUri("https:relative"));
        assertThrows(IOException.class, () -> GameFiles.downloadUri("http://piston-meta.mojang.com/path"));
        assertThrows(IOException.class, () -> files.install(new GameFiles.Download("../outside", "unused", null)));
        assertThrows(IOException.class, () -> files.install(new GameFiles.Download(".", "unused", null)));
        var bad = new GameFiles.Download("misdirected/file", "https://unknown.example/file", null);
        assertThrows(IOException.class, () -> files.installAll(List.of(bad), status -> {}));
        try (var entries = Files.list(files.root().resolve("misdirected"))) {
            assertEquals(0, entries.count());
        }
        write(files.root(), "empty", "");
        assertThrows(IOException.class, () -> files.install(
                new GameFiles.Download("empty", "https://unknown.example/file", null)));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            if (exchange.getRequestURI().getPath().equals("/ok")) {
                exchange.sendResponseHeaders(200, 4);
                exchange.getResponseBody().write(new byte[]{1, 2, 3, 4});
            } else {
                exchange.sendResponseHeaders(503, -1);
            }
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            Path target = temporary.resolve("download");
            GameFiles.download(URI.create(url + "/ok"), target);
            assertEquals(4, Files.size(target));
            assertThrows(IOException.class, () -> GameFiles.download(URI.create(url + "/bad"), target));
        } finally {
            server.stop(0);
        }
    }

    private static Path write(Path base, String relative, String text) throws IOException {
        Path file = base.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }

    private static String sha1(Path file) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(file)));
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    public static final class LaunchProbe {
        public static void main(String[] arguments) {
            System.out.println(String.join(":", arguments));
        }
    }
}
