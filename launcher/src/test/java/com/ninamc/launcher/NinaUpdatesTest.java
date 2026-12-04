package com.ninamc.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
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
        var updates = new NinaUpdates((uri, accept) -> {
            addresses.add(uri);
            if (uri.getHost().equals("api.github.com")) {
                return response(200, null, metadata("v0.10.0", replacement.length, digest).getBytes(StandardCharsets.UTF_8));
            }
            assertEquals("application/octet-stream", accept);
            if (uri.getHost().equals("github.com")) {
                return response(302, CDN, new byte[0]);
            }
            return response(200, null, replacement);
        });
        var release = updates.check("0.9.9").orElseThrow();
        var work = updates.download(installed, release);
        assertEquals("old launcher", Files.readString(installed));
        assertEquals(List.of(
            URI.create("https://api.github.com/repos/mari0w/nina-mc-mod/releases/latest"),
            URI.create("https://github.com/mari0w/nina-mc-mod/releases/download/v0.10.0/Nina.jar"), URI.create(CDN)), addresses);

        NinaUpdateInstaller.install(installed, work, release.sha256());
        NinaUpdateInstaller.discard(work);
        assertArrayEquals(replacement, Files.readAllBytes(installed));
        assertEquals("world data", Files.readString(world));
        assertFalse(Files.exists(work));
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
        var release = new NinaUpdates.Release("0.10.0", 3, VALID_DIGEST);
        for (int status : List.of(301, 302, 307, 308)) {
            var redirects = new NinaUpdates((uri, accept) -> response(status, CDN, new byte[0]));
            assertThrows(IOException.class, () -> redirects.download(installed, release));
        }
        var networkError = new NinaUpdates((uri, accept) -> response(403, null, new byte[0]));
        assertThrows(IOException.class, () -> networkError.download(installed, release));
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

    private void assertBadDownload(Path installed, byte[] bytes, int size, String digest) {
        var updates = new NinaUpdates((uri, accept) -> response(200, null, bytes));
        var release = new NinaUpdates.Release("0.10.0", size, digest);
        assertThrows(IOException.class, () -> updates.download(installed, release));
    }

    private static NinaUpdates checkResponse(int status, String json) {
        return new NinaUpdates((uri, accept) -> {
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
        var manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);
        var bytes = new ByteArrayOutputStream();
        try (var jar = new JarOutputStream(bytes, manifest)) {
            jar.putNextEntry(new JarEntry("version.properties"));
            jar.write(("nina=" + version + "\n").getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
            if (complete) {
                for (String name : List.of("com/ninamc/launcher/NinaLauncher.class", "mods/Nina.jar", "mods/Fabric-API.jar")) {
                    jar.putNextEntry(new JarEntry(name));
                    jar.write(1);
                    jar.closeEntry();
                }
            }
        }
        return bytes.toByteArray();
    }
}
