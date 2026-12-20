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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
        var statuses = new ArrayList<String>();
        var materialChecks = new AtomicInteger();
        GameRuntime.MaterialInstaller materials = site -> {
            assertTrue(Files.isRegularFile(site.game().resolve("mods/Nina.jar")));
            assertTrue(Files.isRegularFile(site.game().resolve("mods/Fabric-API.jar")));
            materialChecks.incrementAndGet();
        };
        for (var mode : List.of(GraphicsMode.COMPATIBLE, GraphicsMode.SHADERS, GraphicsMode.SODIUM)) {
            if (mode != GraphicsMode.COMPATIBLE) {
                String id = mode == GraphicsMode.SHADERS ? "iris" : "sodium";
                Path other = installation.game().resolve("mods/another-" + id + ".jar");
                try (var jar = new JarOutputStream(Files.newOutputStream(other))) {
                    jar.putNextEntry(new JarEntry("fabric.mod.json"));
                    jar.write("{\"id\":\"%s\"}".formatted(id).getBytes(StandardCharsets.UTF_8));
                    jar.closeEntry();
                }
            }
            Process game = launch.launch("LocalPlayer", mode, statuses::add, materials);
            assertTrue(game.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, game.exitValue());
            var result = Files.readString(installation.root().resolve("last-launch.log")).strip();
            String expected = "LocalPlayer:0";
            if (system.equals("osx")) {
                expected += ":--graphicsBackend:opengl";
            }
            assertEquals(expected + ":iris,sodium", result);
        }
        assertEquals(3, materialChecks.get());
        assertTrue(statuses.stream().anyMatch(status -> status.contains("无尽贪婪")));
        assertTrue(statuses.stream().anyMatch(status -> status.contains("another-iris.jar")));
        assertTrue(statuses.stream().anyMatch(status -> status.contains("another-sodium.jar")));
        assertTrue(Files.isRegularFile(installation.game().resolve("mods/another-iris.jar")));
        assertTrue(Files.isRegularFile(installation.game().resolve("mods/another-sodium.jar")));
        assertFalse(Files.exists(installation.root().resolve("accounts.json")));
        assertFalse(Files.isSameFile(client, runtime.resolve(versionPath + ".jar")));
        assertEquals(sha1(client), sha1(runtime.resolve(versionPath + ".jar")));
    }

    @Test
    void failsClosedWhenMaterialsAreUnavailable() throws Exception {
        var site = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        var runtime = new GameRuntime(site, new GameFiles(temporary.resolve("runtime"), List.of()),
                System.getProperty("os.name").startsWith("Windows") ? "windows" : "osx");
        var error = assertThrows(IOException.class, () -> runtime.launch("LocalPlayer",
                GraphicsMode.COMPATIBLE, status -> {}, ignored -> { throw new IOException("materials unavailable"); }));
        assertEquals("materials unavailable", error.getMessage());
        assertFalse(Files.exists(site.root().resolve("last-launch.log")));
    }

    @Test
    void graphicsModesRespectTheBackendAndLoadOnlyRequestedMods() throws Exception {
        var site = new NinaInstallation(temporary, NinaInstallation.Versions.bundled());
        Path options = site.game().resolve("options.txt");
        Files.createDirectories(options.getParent());
        Files.writeString(options, "lang:zh_cn\n");
        String iris = "-Dfabric.debug.disableModIds=iris";
        assertEquals(List.of(iris, "--graphicsBackend", "vulkan"),
                graphics(site, GraphicsMode.SODIUM, "osx", "aarch64"));
        assertEquals(List.of("--graphicsBackend", "vulkan"),
                graphics(site, GraphicsMode.SHADERS, "osx", "arm64"));
        assertEquals(List.of(iris), graphics(site, GraphicsMode.SODIUM, "windows", "amd64"));
        assertEquals(List.of(), graphics(site, GraphicsMode.SHADERS, "osx", "x86_64"));
        assertEquals(List.of(iris + ",sodium"), graphics(site, GraphicsMode.COMPATIBLE, "windows", "amd64"));
        assertEquals(List.of(iris + ",sodium", "--graphicsBackend", "opengl"),
                graphics(site, GraphicsMode.COMPATIBLE, "osx", "arm64"));
        Files.writeString(options, "preferredGraphicsBackend:\"opengl\"\n");
        assertEquals(List.of(iris), graphics(site, GraphicsMode.SODIUM, "osx", "arm64"));
        assertEquals(List.of(), graphics(site, GraphicsMode.SHADERS, "osx", "aarch64"));
    }

    private List<String> graphics(NinaInstallation site, GraphicsMode mode, String system, String arch)
            throws IOException {
        var args = new ArrayList<String>();
        GameRuntime.configureGraphics(args, mode, system, arch, site);
        return args;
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
    }

    @Test
    void reportsDownloadFailureAfterThreeAttemptsAndDoesNotFollowRedirects() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var attempts = new AtomicInteger();
        var redirected = new AtomicInteger();
        server.createContext("/", exchange -> {
            attempts.incrementAndGet();
            exchange.getResponseHeaders().set("Location", "/other");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.createContext("/other", exchange -> {
            redirected.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            Path target = temporary.resolve("download");
            URI source = localDownload(server);
            var download = new GameFiles.Download("assets/objects/example", source.toString(), null);
            var failure = assertThrows(IOException.class, () -> GameFiles.download(source, target, download, 2_000));
            assertTrue(failure.getMessage().contains(download.path()));
            assertTrue(failure.getMessage().contains("已校验通过的文件会保留"));
            assertTrue(failure.getCause().getMessage().contains("HTTP 302"));
            assertEquals(3, attempts.get());
            assertEquals(0, redirected.get());
            assertFalse(Files.exists(target));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void retriesAnIncompleteBodyAndADigestMismatch() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var attempts = new AtomicInteger();
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 4);
                exchange.getResponseBody().write(switch (attempts.incrementAndGet()) {
                    case 1 -> new byte[]{1, 2};
                    case 2 -> new byte[]{9, 8, 7, 6};
                    default -> new byte[]{1, 2, 3, 4};
                });
            }
        });
        server.start();
        try {
            Path expected = temporary.resolve("expected");
            Files.write(expected, new byte[]{1, 2, 3, 4});
            Path target = temporary.resolve("download");
            URI source = localDownload(server);
            var download = new GameFiles.Download("assets/objects/example", source.toString(), sha1(expected));
            GameFiles.download(source, target, download, 2_000);
            assertEquals(3, attempts.get());
            assertEquals(-1, Files.mismatch(expected, target));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void retriesWhenAnOpenResponseStopsSendingData() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var attempts = new AtomicInteger();
        var finishFirstResponse = new CountDownLatch(1);
        try (var handlers = Executors.newVirtualThreadPerTaskExecutor()) {
            server.setExecutor(handlers);
            server.createContext("/", exchange -> {
                try (exchange) {
                    exchange.sendResponseHeaders(200, 4);
                    if (attempts.incrementAndGet() == 1) {
                        exchange.getResponseBody().write(9);
                        exchange.getResponseBody().flush();
                        try {
                            finishFirstResponse.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        }
                    } else {
                        exchange.getResponseBody().write(new byte[]{1, 2, 3, 4});
                    }
                }
            });
            server.start();
            try {
                URI source = localDownload(server);
                Path target = temporary.resolve("download");
                var download = new GameFiles.Download("metadata/example", source.toString(), null);
                GameFiles.download(source, target, download, 1_000);
                assertEquals(2, attempts.get());
                assertEquals(4, Files.size(target));
                assertEquals(1, Files.readAllBytes(target)[0]);
            } finally {
                finishFirstResponse.countDown();
                server.stop(0);
            }
        }
    }

    @Test
    void reportsProgressDownToZeroWhileReusingCachedFiles() throws Exception {
        var files = new GameFiles(temporary.resolve("runtime"), List.of());
        var downloads = new ArrayList<GameFiles.Download>();
        for (int index = 0; index < 30; index++) {
            String path = "assets/" + index;
            Path cached = write(files.root(), path, "cached");
            downloads.add(new GameFiles.Download(path, "unused", sha1(cached)));
        }
        var progress = new ArrayList<String>();
        files.installAll(downloads, progress::add);
        assertTrue(progress.getFirst().contains("共 30 项"));
        assertTrue(progress.get(1).contains("剩余 25 项"));
        assertTrue(progress.getLast().contains("剩余 0 项"));
    }

    private static URI localDownload(HttpServer server) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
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
            String disabled = System.getProperty("fabric.debug.disableModIds");
            System.out.println(String.join(":", arguments) + (disabled == null ? "" : ":" + disabled));
        }
    }
}
