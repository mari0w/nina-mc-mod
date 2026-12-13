package com.ninamc.launcher;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.zip.ZipFile;

final class NinaShaders {
    private static final String PACK = "ComplementaryReimagined_r5.9.3.zip";
    private static final String IRIS = "mods/iris-fabric-1.12.3+mc26.3.jar";
    private static final String SODIUM = "mods/sodium-fabric-0.9.3+mc26.3.jar";
    private static final GameFiles.Download SODIUM_FILE = new GameFiles.Download(SODIUM,
            "https://cdn.modrinth.com/data/AANobbMI/versions/tFcTKXDx/sodium-fabric-0.9.3%2Bmc26.3.jar",
            "818009279d57d8c8c4fa814e685e7c9122f7677f");
    private static final List<GameFiles.Download> FILES = List.of(
            new GameFiles.Download(IRIS,
                    "https://cdn.modrinth.com/data/YL57xq9U/versions/fvZhQOqk/iris-fabric-1.12.3%2Bmc26.3.jar",
                    "49a06bbc38247351712248fcca0609e3e408a7aa"),
            SODIUM_FILE,
            new GameFiles.Download("shaderpacks/" + PACK,
                    "https://cdn.modrinth.com/data/HVnmMxH1/versions/Bqen1mJX/" + PACK,
                    "838139b54cddb56b2e83cd260d8efd960ac536d6"));

    static void install(NinaInstallation installation, GraphicsMode mode) throws IOException, InterruptedException {
        if (!installation.versions().minecraft().equals("26.3")) {
            throw new IOException("这套光影安装配置适用于 Minecraft 26.3。");
        }
        if (mode != GraphicsMode.COMPATIBLE) {
            install(installation.game(), mode, mode == GraphicsMode.SODIUM ? List.of(SODIUM_FILE) : FILES);
        }
    }

    static void install(Path game, GraphicsMode mode, List<GameFiles.Download> files)
            throws IOException, InterruptedException {
        Files.createDirectories(game.resolve("mods"));
        boolean shaders = mode == GraphicsMode.SHADERS;
        if (shaders) {
            Files.createDirectories(game.resolve("shaderpacks"));
        }
        checkInstalledMods(game, shaders);
        var missing = new ArrayList<GameFiles.Download>();
        for (var file : files) {
            Path target = game.resolve(file.path());
            if (Files.notExists(target)) {
                missing.add(file);
            } else if (!GameFiles.matches(target, file.sha1())) {
                throw new IOException("现有文件与所需版本不同，请先检查：" + target.getFileName());
            }
        }

        if (!missing.isEmpty()) {
            download(game, missing);
        }
        if (shaders) {
            configure(game);
        }
    }

    private static void download(Path game, List<GameFiles.Download> files) throws IOException, InterruptedException {
        Path staging = Files.createTempDirectory(game, ".nina-shaders-");
        try {
            for (var file : files) {
                Path name = Path.of(file.path()).getFileName();
                System.out.println("正在下载 " + name + "…");
                try {
                    GameFiles.download(URI.create(file.url()), staging.resolve(name), file, 20_000);
                } catch (IOException failure) {
                    throw new IOException("画面组件下载未完成：" + name + "。请检查网络后重试。", failure);
                }
            }
            for (var file : files) {
                Path target = game.resolve(file.path());
                Files.move(staging.resolve(target.getFileName()), target);
            }
        } finally {
            for (var file : files) {
                Files.deleteIfExists(staging.resolve(Path.of(file.path()).getFileName()));
            }
            Files.delete(staging);
        }
    }

    static void checkInstalledMods(Path game, boolean shaders) throws IOException {
        var expected = Set.of(game.resolve(IRIS), game.resolve(SODIUM));
        var active = shaders ? Set.of("iris", "sodium") : Set.of("sodium");
        try (var mods = Files.list(game.resolve("mods"))) {
            for (Path mod : mods.filter(Files::isRegularFile).filter(path -> !expected.contains(path)).toList()) {
                if (!mod.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                    continue;
                }
                try (var archive = new ZipFile(mod.toFile())) {
                    var metadata = archive.getEntry("fabric.mod.json");
                    if (metadata == null) {
                        continue;
                    }
                    try (var reader = new BufferedReader(new InputStreamReader(
                            archive.getInputStream(metadata), StandardCharsets.UTF_8))) {
                        var id = JsonParser.parseReader(reader).getAsJsonObject().get("id");
                        if (id != null && active.contains(id.getAsString())) {
                            throw new IOException("已安装其他 Iris 或 Sodium 版本，请先检查：" + mod.getFileName());
                        }
                    } catch (JsonParseException | IllegalStateException invalid) {
                        throw new IOException("无法读取模组信息：" + mod.getFileName(), invalid);
                    }
                }
            }
        }
    }

    static void configure(Path game) throws IOException {
        Path pack = game.resolve("shaderpacks").resolve(PACK);
        Path preset = pack.resolveSibling(PACK + ".txt");
        if (Files.notExists(preset)) {
            var properties = new Properties();
            try (var archive = new ZipFile(pack.toFile())) {
                var shaderProperties = archive.getEntry("shaders/shaders.properties");
                if (shaderProperties == null) {
                    throw new IOException("找不到光影包的配置文件。");
                }
                try (var stream = archive.getInputStream(shaderProperties)) {
                    properties.load(stream);
                }
            }
            String potato = properties.getProperty("profile.POTATO");
            if (potato == null || potato.isBlank()) {
                throw new IOException("找不到光影包的 Potato 预设。");
            }
            writeDefault(preset, String.join("\n", potato.strip().split("\\s+")) + "\n");
        }

        Path config = game.resolve("config").resolve("iris.properties");
        Files.createDirectories(config.getParent());
        writeDefault(config, "enableShaders=true\nshaderPack=" + PACK + "\n");
    }

    private static void writeDefault(Path path, String contents) throws IOException {
        try {
            Files.writeString(path, contents, StandardOpenOption.CREATE_NEW);
        } catch (FileAlreadyExistsException existing) {
            if (!Files.isRegularFile(path)) {
                throw existing;
            }
        }
    }
}
