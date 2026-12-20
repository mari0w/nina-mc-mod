package com.ninamc.launcher;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.ZipFile;

/** Install the official, unmodified third-party distribution from Modrinth. */
final class NinaAvaritia {
    static final GameFiles.Download DISTRIBUTION = new GameFiles.Download(
            "mods/Re-Avaritia-fabric-26.3-1.4.5.jar",
            "https://cdn.modrinth.com/data/QeB3NRC5/versions/Rkl6MLaO/Re-Avaritia-fabric-26.3-1.4.5.jar",
            "e3ddc4e31ea3a667f2a25f3697fd523375aa2c84");

    private NinaAvaritia() {}

    static void install(NinaInstallation installation) throws IOException, InterruptedException {
        if (!installation.versions().minecraft().equals("26.3")) {
            throw new IOException("无尽贪婪安装配置仅适用于 Minecraft 26.3。");
        }
        install(installation.game(), DISTRIBUTION);
    }

    static void install(Path game, GameFiles.Download distribution) throws IOException, InterruptedException {
        Path mods = game.resolve("mods");
        Files.createDirectories(mods);
        Path target = game.resolve(distribution.path());

        // Never replace another installation or load two copies of the same Fabric mod.
        if (Files.exists(target) && !GameFiles.matches(target, distribution.sha1())) {
            throw conflict(target);
        }

        Path verified = null;
        try (var installed = Files.list(mods)) {
            for (Path candidate : installed.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .toList()) {
                if (!isAvaritia(candidate)) {
                    continue;
                }
                if (verified != null || !GameFiles.matches(candidate, distribution.sha1())) {
                    throw conflict(candidate);
                }
                verified = candidate;
            }
        }
        if (verified != null) {
            return;
        }

        // Keep incomplete downloads outside the mods directory. A failed launch must not
        // open a save without its material registry.
        Path temporary = Files.createTempFile(game, ".nina-avaritia-", ".part");
        try {
            GameFiles.download(URI.create(distribution.url()), temporary, distribution, 20_000);
            if (!isAvaritia(temporary)) {
                throw new IOException("无尽贪婪下载文件的模组 ID 不正确。");
            }
            Files.move(temporary, target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static boolean isAvaritia(Path file) throws IOException {
        try (var jar = new ZipFile(file.toFile())) {
            var metadata = jar.getEntry("fabric.mod.json");
            if (metadata == null) {
                return false;
            }
            try (var reader = new InputStreamReader(jar.getInputStream(metadata), StandardCharsets.UTF_8)) {
                var id = JsonParser.parseReader(reader).getAsJsonObject().get("id");
                return id != null && id.getAsString().equals("avaritia");
            }
        } catch (JsonParseException | IllegalStateException failure) {
            throw new IOException("无法读取模组信息：" + file.getFileName(), failure);
        }
    }

    private static IOException conflict(Path file) {
        return new IOException("已存在不同或重复的无尽贪婪模组，请先检查：" + file.getFileName()
                + "。Nina 不会覆盖它。");
    }
}
