package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NinaUpdatesTest {
    private static final String VALID_DIGEST = "a".repeat(64);
    private static final String CDN = "https://release-assets.githubusercontent.com/example/path";

    @TempDir
    Path temp;

    @Test
    void comparesReleaseVersionsNumericallyAndUsesOnlyPublishedReleases() throws Exception {
        var updates = checkResponse(200, metadata("v0.10.0", 100, VALID_DIGEST));
        assertEquals("0.10.0", updates.check("0.9.9").orElseThrow().version());
        assertTrue(updates.check("0.10.0").isEmpty());
        assertTrue(updates.check("0.10.1").isEmpty());
        assertTrue(checkResponse(404, "{}").check("0.9.9").isEmpty());
        assertTrue(checkResponse(200, "{\"draft\":true}").check("0.9.9").isEmpty());
        assertTrue(checkResponse(200, "{\"prerelease\":true}").check("0.9.9").isEmpty());
    }

    @Test
    void automaticChecksOnlyRequestHeadersWhenTheInstalledVersionIsCurrent() throws Exception {
        var requests = new ArrayList<String>();
        var updates = new NinaUpdates((uri, method, accept) -> {
            requests.add(method + " " + uri);
            assertEquals("text/html", accept);
            return response(302, "/mari0w/nina-mc-mod/releases/tag/v0.10.5", new byte[0]);
        });

        assertTrue(updates.checkAutomatically("0.10.5").isEmpty());
        assertEquals(List.of("HEAD https://github.com/mari0w/nina-mc-mod/releases/latest"), requests);
    }

    @Test
    void automaticChecksUseVerifiedReleaseMetadataWhenTheTagIsNewer() throws Exception {
        var requests = new ArrayList<String>();
        var updates = new NinaUpdates((uri, method, accept) -> {
            requests.add(method + " " + uri);
            if (method.equals("HEAD")) {
                return response(302, "https://github.com/mari0w/nina-mc-mod/releases/tag/v0.10.6", new byte[0]);
            }
            return response(200, null, metadata("v0.10.6", 100, VALID_DIGEST).getBytes(StandardCharsets.UTF_8));
        });

        assertEquals("0.10.6", updates.checkAutomatically("0.10.5").orElseThrow().version());
        assertEquals(List.of("HEAD https://github.com/mari0w/nina-mc-mod/releases/latest",
            "GET https://api.github.com/repos/mari0w/nina-mc-mod/releases/latest"), requests);
    }

    @Test
    void automaticCheckFallsBackToTheApiAndRetriesItsTimedOutResponse() throws Exception {
        var requests = new ArrayList<String>();
        var updates = new NinaUpdates((uri, method, accept) -> {
            requests.add(method + " " + uri.getHost());
            if (requests.size() == 1) {
                throw new SocketTimeoutException("release page timed out");
            }
            if (requests.size() == 2) {
                return new NinaUpdates.Response(200, null, new java.io.InputStream() {
                    @Override
                    public int read() throws IOException {
                        throw new SocketTimeoutException("metadata body timed out");
                    }
                });
            }
            return response(200, null, metadata("v0.10.6", 100, VALID_DIGEST).getBytes(StandardCharsets.UTF_8));
        });

        assertEquals("0.10.6", updates.checkAutomatically("0.10.5").orElseThrow().version());
        assertEquals(List.of("HEAD github.com", "GET api.github.com", "GET api.github.com"), requests);
    }

    @Test
    void persistentFailuresNameTheStageAndDoNotRepeatARejectedApiRequest() {
        var count = new AtomicInteger();
        var updates = new NinaUpdates((uri, method, accept) -> {
            count.incrementAndGet();
            if ("HEAD".equals(method)) {
                throw new java.net.UnknownHostException("underlying proxy address");
            }
            return response(429, null, new byte[0]);
        });

        var failed = assertThrows(IOException.class, () -> updates.checkAutomatically("0.10.5"));
        assertEquals(2, count.get());
        assertTrue(failed.getMessage().contains("查询版本失败（api.github.com，HTTP 429）"));
        assertTrue(failed.getSuppressed()[0].getMessage().contains("无法解析域名（github.com）"));
        assertFalse(failed.getSuppressed()[0].getMessage().contains("underlying proxy address"));
    }

    @Test
    void automaticChecksRejectRedirectsOutsideTheOfficialVersionTags() throws Exception {
        var withoutRelease = new NinaUpdates((uri, method, accept) -> response(404, null, new byte[0]));
        assertTrue(withoutRelease.checkAutomatically("0.10.5").isEmpty());
        var unavailable = new NinaUpdates((uri, method, accept) -> response(429, null, new byte[0]));
        assertThrows(IOException.class, () -> unavailable.checkAutomatically("0.10.5"));
        for (String location : Arrays.asList(null, "[bad", "http://github.com/mari0w/nina-mc-mod/releases/tag/v0.10.6",
                "https://other.example/mari0w/nina-mc-mod/releases/tag/v0.10.6",
                "https://github.com/other/repo/releases/tag/v0.10.6", "/mari0w/nina-mc-mod/releases/tag/vbad")) {
            var updates = new NinaUpdates((uri, method, accept) -> response(302, location, new byte[0]));
            assertThrows(IOException.class, () -> updates.checkAutomatically("0.10.5"));
        }
    }

    @Test
    void rejectsUnsupportedResponsesAndInvalidReleaseMetadata() {
        for (var invalid : List.of("[]", "null", "{}", "{\"tag_name\":\"release\"}",
            metadata("v0.010.0", 100, VALID_DIGEST), metadata("v0.10.0", 0, VALID_DIGEST),
            metadata("v0.10.0", 100_000_000, VALID_DIGEST), metadata("v0.10.0", 100, "wrong"),
            metadata("v0.10.0", 100, VALID_DIGEST).replace("Nina.jar", "source.zip"),
            metadata("v0.10.0", 100, VALID_DIGEST).replace("uploaded", "new"),
            metadata("v0.10.0", 100, VALID_DIGEST).replace("\"sha256:" + VALID_DIGEST + "\"", "null"),
            "{\"tag_name\":\"v0.10.0\",\"assets\":[null]}",
            "{\"tag_name\":\"v0.10.0\"}", " ".repeat(512 * 1024 + 1))) {
            assertThrows(IOException.class, () -> checkResponse(200, invalid).check("0.9.9"));
        }
        assertThrows(IOException.class, () -> checkResponse(403, "{}").check("0.9.9"));
        assertThrows(IOException.class, () -> checkResponse(200, metadata("v0.10.0", 100, VALID_DIGEST)).check("0.9"));
    }

    @Test
    void verifiesAndAtomicallyInstallsTheSameJarWithBothMods() throws Exception {
        Path root = temp.toRealPath();
        Path installed = Files.writeString(root.resolve("我的 Nina.jar"), "old launcher");
        Path world = Files.writeString(root.resolve("level.dat"), "world data");
        byte[] replacement = jar("0.10.0", "com.ninamc.launcher.NinaLauncher", true);
        String digest = digest(replacement);
        var addresses = new ArrayList<URI>();
        var progress = new ArrayList<Long>();
        var updates = new NinaUpdates((uri, method, accept) -> {
            addresses.add(uri);
            if (uri.getHost().equals("api.github.com")) {
                return response(200, null, metadata("v0.10.0", replacement.length, digest).getBytes(StandardCharsets.UTF_8));
            }
            assertEquals("application/octet-stream", accept);
            if (uri.getHost().equals("github.com")) {
                return response(302, CDN, new byte[0]);
            }
            return new NinaUpdates.Response(200, null, new ByteArrayInputStream(replacement) {
                @Override
                public int read(byte[] buffer, int offset, int length) {
                    return super.read(buffer, offset, Math.min(length, 17));
                }
            });
        });
        var release = updates.check("0.9.9").orElseThrow();
        var work = updates.download(installed, release, (bytes, total) -> progress.add(bytes));
        assertEquals(0L, progress.getFirst());
        assertEquals((long) replacement.length, progress.getLast());
        assertTrue(progress.subList(1, progress.size() - 1).stream().anyMatch(size -> size > 0 && size < replacement.length));
        assertEquals("old launcher", Files.readString(installed));
        assertEquals(List.of(
            URI.create("https://api.github.com/repos/mari0w/nina-mc-mod/releases/latest"),
            URI.create("https://github.com/mari0w/nina-mc-mod/releases/download/v0.10.0/Nina.jar"), URI.create(CDN)), addresses);

        NinaUpdateInstaller.install(installed, work, release.full().sha256());
        NinaUpdateInstaller.discard(work);
        assertArrayEquals(replacement, Files.readAllBytes(installed));
        assertEquals("world data", Files.readString(world));
        assertFalse(Files.exists(work));
    }

    @Test
    void downloadsOnlyTheMatchingPatchAndInstallsTheExactLauncher() throws Exception {
        var fixture = patchFixture();
        var requests = new ArrayList<String>();
        var updates = patchUpdate(fixture, requests, response(302, CDN, new byte[0]));
        var release = updates.check("0.9.9").orElseThrow();
        var totals = new ArrayList<Long>();
        Path work = updates.download(fixture.installed, release, (bytes, total) -> totals.add(total));

        assertEquals(List.of("metadata", fixture.patchName, "CDN"), requests);
        assertTrue(totals.stream().allMatch(total -> total == fixture.patch.length));
        assertEquals(fixture.baseDigest, NinaUpdateInstaller.sha256(fixture.installed));
        assertArrayEquals(fixture.full, Files.readAllBytes(work.resolve("Nina.jar")));
        NinaUpdateInstaller.install(fixture.installed, work, release.full().sha256());
        assertArrayEquals(fixture.full, Files.readAllBytes(fixture.installed));
        NinaUpdateInstaller.discard(work);
    }

    @Test
    void skipsThePatchWhenTheInstalledBytesDifferFromThePreviousRelease() throws Exception {
        var fixture = patchFixture();
        Files.writeString(fixture.installed, "older or modified launcher");
        var requests = new ArrayList<String>();
        var updates = patchUpdate(fixture, requests, response(200, null, fixture.patch));
        Path work = updates.download(fixture.installed, updates.check("0.9.8").orElseThrow(), (bytes, total) -> {});

        assertEquals(List.of("metadata", "Nina.jar"), requests);
        assertArrayEquals(fixture.full, Files.readAllBytes(work.resolve("Nina.jar")));
        assertEquals("older or modified launcher", Files.readString(fixture.installed));
        NinaUpdateInstaller.discard(work);
    }

    @Test
    void unavailableInterruptedAndCorruptPatchesFallBackToTheFullDownload() throws Exception {
        var fixture = patchFixture();
        byte[] corrupt = fixture.patch.clone();
        corrupt[corrupt.length - 1] ^= 1;
        for (var failed : List.of(response(404, null, new byte[0]),
                response(200, null, Arrays.copyOf(fixture.patch, 16)), response(200, null, corrupt),
                new NinaUpdates.Response(200, null, new java.io.InputStream() {
                    @Override
                    public int read() throws IOException {
                        throw new SocketTimeoutException("patch transport timed out");
                    }
                }))) {
            var requests = new ArrayList<String>();
            var totals = new ArrayList<Long>();
            var updates = patchUpdate(fixture, requests, failed);
            Path work = updates.download(fixture.installed, updates.check("0.9.9").orElseThrow(),
                (bytes, total) -> totals.add(total));
            assertEquals(List.of("metadata", fixture.patchName, "Nina.jar"), requests);
            assertEquals((long) fixture.full.length, totals.getLast());
            assertArrayEquals(fixture.full, Files.readAllBytes(work.resolve("Nina.jar")));
            assertEquals(fixture.baseDigest, NinaUpdateInstaller.sha256(fixture.installed));
            assertFalse(Files.exists(work.resolve("delta.patch.gz")));
            NinaUpdateInstaller.discard(work);
        }
    }

    @Test
    void aVerifiedPatchForDifferentTargetBytesFallsBack() throws Exception {
        var fixture = patchFixture();
        byte[] otherFull = fixture.full.clone();
        // A ZIP comment can be changed without affecting the launcher's entries or its size.
        otherFull[otherFull.length - 1] ^= 1;
        var different = new PatchFixture(fixture.installed, otherFull, fixture.patch, fixture.patchName, fixture.baseDigest);
        var requests = new ArrayList<String>();
        var updates = patchUpdate(different, requests, response(200, null, different.patch));
        var release = updates.check("0.9.9").orElseThrow();
        Path work = updates.download(different.installed, release, (bytes, total) -> {});

        assertEquals(List.of("metadata", fixture.patchName, "Nina.jar"), requests);
        assertArrayEquals(otherFull, Files.readAllBytes(work.resolve("Nina.jar")));
        NinaUpdateInstaller.discard(work);
    }

    @Test
    void invalidPatchAssetsDoNotPreventFullUpdates() throws Exception {
        var fixture = patchFixture();
        String metadata = patchMetadata(fixture);
        for (var invalid : List.of(metadata.replace(fixture.patchName, "random.patch.gz"),
                metadata.replace("sha256:" + digest(fixture.patch), "invalid"),
                metadata.replace("\"size\":" + fixture.patch.length, "\"size\":0"),
                metadata.replace("\"size\":" + fixture.patch.length, "\"size\":" + fixture.full.length))) {
            var release = checkResponse(200, invalid).check("0.9.9").orElseThrow();
            assertTrue(release.patch() == null);
            assertEquals(fixture.full.length, release.full().size());
        }
    }

    private PatchFixture patchFixture() throws Exception {
        Path root = temp.toRealPath();
        byte[] oldMod = new byte[170_000];
        new Random(97).nextBytes(oldMod);
        byte[] newMod = oldMod.clone();
        Arrays.fill(newMod, 740, 1450, (byte) 11);
        Path installed = Files.write(root.resolve("installed.jar"),
            jar("0.9.9", "com.ninamc.launcher.NinaLauncher", true, oldMod));
        byte[] full = jar("0.10.0", "com.ninamc.launcher.NinaLauncher", true, newMod);
        Path replacement = Files.write(root.resolve("replacement.jar"), full);
        Path patch = NinaPatch.create(installed, replacement, root.resolve("assets"));
        assertNotNull(patch);
        return new PatchFixture(installed, full, Files.readAllBytes(patch), patch.getFileName().toString(),
            NinaUpdateInstaller.sha256(installed));
    }

    private static NinaUpdates patchUpdate(PatchFixture fixture, List<String> requests, NinaUpdates.Response patchResponse)
            throws Exception {
        byte[] json = patchMetadata(fixture).getBytes(StandardCharsets.UTF_8);
        return new NinaUpdates((uri, method, accept) -> {
            if (uri.getHost().equals("api.github.com")) {
                requests.add("metadata");
                return response(200, null, json);
            }
            if (uri.toString().equals(CDN)) {
                requests.add("CDN");
                return response(200, null, fixture.patch);
            }
            String asset = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
            requests.add(asset);
            assertTrue(uri.getPath().contains("/v0.10.0/"));
            if (asset.equals(fixture.patchName)) {
                return patchResponse;
            }
            assertEquals("Nina.jar", asset);
            return response(200, null, fixture.full);
        });
    }

    private static String patchMetadata(PatchFixture fixture) throws Exception {
        return """
            {"tag_name":"v0.10.0","assets":[
            {"name":"Nina.jar","state":"uploaded","size":%d,"digest":"sha256:%s"},
            {"name":"%s","state":"uploaded","size":%d,"digest":"sha256:%s"}]}
            """.formatted(fixture.full.length, digest(fixture.full), fixture.patchName, fixture.patch.length,
                digest(fixture.patch));
    }

    private record PatchFixture(Path installed, byte[] full, byte[] patch, String patchName, String baseDigest) {
    }

    @Test
    void rejectsIncompleteOrWrongPackagesAndLeavesTheInstalledJarUsable() throws Exception {
        Path installed = Files.writeString(temp.resolve("Nina.jar"), "old launcher");
        byte[] valid = jar("0.10.0", "com.ninamc.launcher.NinaLauncher", true);
        assertBadDownload(installed, valid, valid.length + 1, digest(valid));
        assertBadDownload(installed, valid, valid.length - 1, digest(valid));
        assertBadDownload(installed, valid, valid.length, VALID_DIGEST);
        for (byte[] invalid : List.of(jar("0.10.1", "com.ninamc.launcher.NinaLauncher", true),
            jar("0.10.0", "different.Main", true), jar("0.10.0", "com.ninamc.launcher.NinaLauncher", false),
            "not a jar".getBytes(StandardCharsets.UTF_8))) {
            assertBadDownload(installed, invalid, invalid.length, digest(invalid));
        }
        assertEquals("old launcher", Files.readString(installed));
        try (var entries = Files.list(temp)) {
            assertEquals(List.of(installed), entries.toList());
        }
    }

    @Test
    void retriesAnInterruptedDownloadWithAFreshRedirectWithoutInstallingAPartialJar() throws Exception {
        Path installed = Files.writeString(temp.resolve("Nina.jar"), "original");
        byte[] replacement = jar("0.10.0", "com.ninamc.launcher.NinaLauncher", true);
        var release = fullRelease("0.10.0", replacement.length, digest(replacement));
        var requests = new ArrayList<String>();
        var updates = new NinaUpdates((uri, method, accept) -> {
            requests.add(uri.toString());
            if (uri.getHost().equals("github.com")) {
                return response(302, CDN + "?attempt=" + requests.size(), new byte[0]);
            }
            return response(200, null, requests.size() == 2 ? Arrays.copyOf(replacement, 24) : replacement);
        });

        var progress = new ArrayList<Long>();
        Path work = updates.download(installed, release, (bytes, total) -> progress.add(bytes));
        assertArrayEquals(replacement, Files.readAllBytes(work.resolve("Nina.jar")));
        assertEquals("original", Files.readString(installed));
        assertEquals(List.of(0L, 24L, 0L, (long) replacement.length), progress);
        assertEquals(List.of("https://github.com/mari0w/nina-mc-mod/releases/download/v0.10.0/Nina.jar",
            CDN + "?attempt=1", "https://github.com/mari0w/nina-mc-mod/releases/download/v0.10.0/Nina.jar",
            CDN + "?attempt=3"), requests);
    }

    @Test
    void onlyFollowsGitHubAssetRedirectsAndLimitsTheirCount() throws Exception {
        assertEquals(URI.create(CDN), NinaUpdates.assetRedirect(CDN));
        assertEquals("objects.githubusercontent.com",
            NinaUpdates.assetRedirect("https://objects.githubusercontent.com:443/asset").getHost());
        for (String bad : List.of("file:///tmp/Nina.jar", "http://release-assets.githubusercontent.com/file",
            "https://release-assets.githubusercontent.com:8080/file", "https://user@release-assets.githubusercontent.com/file",
            "https://release-assets.githubusercontent.com/file#fragment", "https://release-assets.githubusercontent.com.evil.test/file",
            "https://github.com/anything", "%invalid", "/relative")) {
            assertThrows(IOException.class, () -> NinaUpdates.assetRedirect(bad));
        }
        assertThrows(IOException.class, () -> NinaUpdates.assetRedirect(null));
        Path installed = Files.writeString(temp.resolve("Nina.jar"), "original");
        var release = fullRelease("0.10.0", 3, VALID_DIGEST);
        for (int status : List.of(301, 302, 307, 308)) {
            var redirects = new NinaUpdates((uri, method, accept) -> response(status, CDN, new byte[0]));
            assertThrows(IOException.class, () -> redirects.download(installed, release, (bytes, total) -> {}));
        }
        var networkError = new NinaUpdates((uri, method, accept) -> response(403, null, new byte[0]));
        assertThrows(IOException.class, () -> networkError.download(installed, release, (bytes, total) -> {}));
        assertEquals("original", Files.readString(installed));
    }

    @Test
    void checksTheStagedHashAgainBeforeReplacingTheRunningJar() throws Exception {
        Path root = temp.toRealPath();
        Path installed = Files.writeString(root.resolve("Nina.jar"), "original");
        Path work = Files.createTempDirectory(root, NinaUpdateInstaller.WORK_PREFIX);
        Path staged = Files.writeString(work.resolve("Nina.jar"), "tampered");
        assertThrows(IOException.class, () -> NinaUpdateInstaller.install(installed, work, VALID_DIGEST));
        Files.delete(staged);
        assertThrows(IOException.class, () -> NinaUpdateInstaller.install(installed, work, VALID_DIGEST));
        assertThrows(IOException.class, () -> NinaUpdateInstaller.install(installed, root, VALID_DIGEST));
        assertThrows(IOException.class, () -> NinaUpdateInstaller.install(root.resolve("missing.jar"), work, VALID_DIGEST));
        assertEquals("original", Files.readString(installed));
    }

    @Test
    void aStalledResponseBodyTimesOutAndRemovesTheIncompleteDownload() throws Exception {
        var finished = new CountDownLatch(1);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var requests = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(requests);
        server.createContext("/head", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders("HEAD".equals(exchange.getRequestMethod()) ? 200 : 405, -1);
            }
        });
        server.createContext("/redirect", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().set("Location", "/stall");
                exchange.sendResponseHeaders(302, -1);
            }
        });
        server.createContext("/stall", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 2);
                exchange.getResponseBody().write(1);
                exchange.getResponseBody().flush();
                try {
                    finished.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        server.start();
        try {
            Path installed = Files.writeString(temp.resolve("Nina.jar"), "original");
            var origin = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            try (var response = NinaUpdates.fetch(origin.resolve("/head"), "HEAD", "text/html", 500)) {
                assertEquals(200, response.status());
                assertEquals(-1, response.body().read());
            }
            try (var response = NinaUpdates.fetch(origin.resolve("/redirect"), "GET", "application/octet-stream", 500)) {
                assertEquals(302, response.status());
                assertEquals("/stall", response.location());
            }
            var uri = origin.resolve("/stall");
            var updates = new NinaUpdates((ignored, method, accept) -> NinaUpdates.fetch(uri, method, accept, 500));
            var progress = new ArrayList<Long>();
            var release = fullRelease("0.10.0", 2, VALID_DIGEST);
            var failure = assertThrows(NinaUpdates.NetworkFailure.class,
                () -> updates.download(installed, release, (bytes, total) -> progress.add(bytes)));

            assertTrue(failure.getMessage().contains("下载更新包超时（github.com）"));
            assertEquals(1, failure.getSuppressed().length);
            assertEquals(List.of(0L, 1L, 0L, 1L), progress);
            assertEquals("original", Files.readString(installed));
            try (var entries = Files.list(temp)) {
                assertEquals(List.of(installed), entries.toList());
            }
        } finally {
            finished.countDown();
            server.stop(0);
            requests.close();
        }
    }

    @Test
    void reopensTheNativeEntryPointOnlyWhenItWasTheRunningExecutable() throws IOException {
        Path root = temp.toRealPath();
        Path wrapper = Files.writeString(root.resolve("Nina.exe"), "test wrapper");
        Path app = Files.createDirectory(root.resolve("app"));
        Path installed = app.resolve("Nina.jar");
        assertEquals(List.of(wrapper.toString()), NinaUpdateInstaller.restartCommand(installed, wrapper.toString()));
        assertEquals(List.of(NinaUpdateInstaller.javaCommand(), "-jar", installed.toString()),
            NinaUpdateInstaller.restartCommand(installed, ""));
        Files.delete(wrapper);
        assertEquals(List.of(NinaUpdateInstaller.javaCommand(), "-jar", installed.toString()),
            NinaUpdateInstaller.restartCommand(installed, wrapper.toString()));
    }

    @Test
    void appliesTheUpdateAndStartsTheReplacementWhenTheLaunchingProcessHasExited() throws Exception {
        Path root = temp.toRealPath();
        Path installed = Files.writeString(root.resolve("Nina.jar"), "original");
        Path work = Files.createTempDirectory(root, NinaUpdateInstaller.WORK_PREFIX);
        Path staged = work.resolve("Nina.jar");
        writeRestartProbe(staged);
        String digest = NinaUpdateInstaller.sha256(staged);

        Path log = root.resolve("last-update.log");
        NinaUpdateInstaller.main(new String[]{Long.toString(exitedProcess()), installed.toString(), work.toString(),
            digest, log.toString(), ""});

        assertEquals(digest, NinaUpdateInstaller.sha256(installed));
        assertEquals("started", awaitRestart(root));
        assertFalse(Files.exists(work));
        assertFalse(Files.exists(log));
    }

    @Test
    void rejectsACorruptedDownloadAndReopensTheCurrentVersionInRecoveryMode() throws Exception {
        Path root = temp.toRealPath();
        Path installed = root.resolve("Nina.jar");
        writeRestartProbe(installed);
        String original = NinaUpdateInstaller.sha256(installed);
        Path work = Files.createTempDirectory(root, NinaUpdateInstaller.WORK_PREFIX);
        Files.writeString(work.resolve("Nina.jar"), "corrupted");
        Path log = root.resolve("last-update.log");

        NinaUpdateInstaller.main(new String[]{Long.toString(exitedProcess()), installed.toString(), work.toString(),
            VALID_DIGEST, log.toString(), ""});

        assertEquals(original, NinaUpdateInstaller.sha256(installed));
        assertEquals("started " + NinaUpdateInstaller.RECOVERY_ARGUMENT, awaitRestart(root));
        assertFalse(Files.exists(work));
        assertTrue(Files.readString(log).contains("SHA-256"));
    }

    private void writeRestartProbe(Path target) throws IOException {
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, RestartProbe.class.getName());
        String entry = RestartProbe.class.getName().replace('.', '/') + ".class";
        try (var jar = new JarOutputStream(Files.newOutputStream(target), manifest);
             var probe = getClass().getResourceAsStream("/" + entry)) {
            jar.putNextEntry(new JarEntry(entry));
            probe.transferTo(jar);
            jar.closeEntry();
        }
    }

    private static long exitedProcess() throws IOException, InterruptedException {
        var exited = new ProcessBuilder(NinaUpdateInstaller.javaCommand(), "-version")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        assertTrue(exited.waitFor(10, TimeUnit.SECONDS));
        return exited.pid();
    }

    private static String awaitRestart(Path root) throws IOException, InterruptedException {
        Path marker = root.resolve("new-launcher-started");
        for (int attempt = 0; attempt < 80; attempt++) {
            if (Files.exists(marker) && Files.size(marker) > 0) {
                return Files.readString(marker);
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Replacement launcher did not start");
    }

    public static final class RestartProbe {
        public static void main(String[] args) throws IOException {
            Files.writeString(Path.of("new-launcher-started"), args.length == 0 ? "started" : "started " + args[0]);
        }
    }

    private void assertBadDownload(Path installed, byte[] bytes, int size, String digest) {
        var updates = new NinaUpdates((uri, method, accept) -> response(200, null, bytes));
        var release = fullRelease("0.10.0", size, digest);
        assertThrows(IOException.class, () -> updates.download(installed, release, (downloaded, total) -> {}));
    }

    private static NinaUpdates.Release fullRelease(String version, long size, String digest) {
        return new NinaUpdates.Release(version, new NinaUpdates.Asset("Nina.jar", size, digest), null);
    }

    private static NinaUpdates checkResponse(int status, String json) {
        return new NinaUpdates((uri, method, accept) -> {
            assertEquals("application/vnd.github+json", accept);
            return response(status, null, json.getBytes(StandardCharsets.UTF_8));
        });
    }

    private static NinaUpdates.Response response(int status, String redirect, byte[] bytes) {
        return new NinaUpdates.Response(status, redirect, new ByteArrayInputStream(bytes));
    }

    private static String metadata(String tag, long size, String digest) {
        return """
            {"tag_name":"%s","assets":[{"name":"Nina.jar","state":"uploaded","size":%d,"digest":"sha256:%s"}]}
            """.formatted(tag, size, digest);
    }

    private static String digest(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static byte[] jar(String version, String mainClass, boolean complete) throws IOException {
        return jar(version, mainClass, complete, new byte[]{1});
    }

    private static byte[] jar(String version, String mainClass, boolean complete, byte[] mod) throws IOException {
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);
        var bytes = new ByteArrayOutputStream();
        try (var jar = new JarOutputStream(bytes, manifest)) {
            jar.setComment("Nina test launcher");
            jar.putNextEntry(new JarEntry("version.properties"));
            jar.write(("nina=" + version + "\n").getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
            if (complete) {
                for (String name : List.of("com/ninamc/launcher/NinaLauncher.class", "mods/Nina.jar", "mods/Fabric-API.jar")) {
                    jar.putNextEntry(new JarEntry(name));
                    jar.write(name.equals("mods/Nina.jar") ? mod : new byte[]{1});
                    jar.closeEntry();
                }
            }
        }
        return bytes.toByteArray();
    }
}
