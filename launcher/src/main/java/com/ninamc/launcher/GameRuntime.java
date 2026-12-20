package com.ninamc.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record GameRuntime(NinaInstallation installation, GameFiles files, String system) {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");
    private static final String VERSION_LIST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    static String platform(String system) throws IOException {
        if (system.startsWith("Windows")) {
            return "windows";
        }
        if (system.startsWith("Mac")) {
            return "osx";
        }
        throw new IOException("Nina 支持 Windows 和 macOS。");
    }

    @FunctionalInterface
    interface MaterialInstaller {
        void install(NinaInstallation installation) throws IOException, InterruptedException;
    }

    Process launch(String playerName, GraphicsMode mode, Consumer<String> status) throws IOException, InterruptedException {
        return launch(playerName, mode, status, NinaAvaritia::install);
    }

    Process launch(String playerName, GraphicsMode mode, Consumer<String> status, MaterialInstaller materials)
            throws IOException, InterruptedException {
        Path java = installation.gameJava(system);
        installation.prepare();
        status.accept("正在检查无尽贪婪材料模组…");
        // Unlike optional shaders, the material mod is part of the world's item registry.
        // Stop on error rather than silently loading the world without it.
        materials.install(installation);
        String shaderWarning = "";
        if (mode != GraphicsMode.COMPATIBLE) {
            status.accept(mode == GraphicsMode.SODIUM ? "正在检查 Sodium…" : "正在检查光影组件…");
            try {
                NinaShaders.install(installation, mode);
            } catch (IOException failure) {
                shaderWarning = "画面组件未就绪，改用兼容模式。";
                mode = GraphicsMode.COMPATIBLE;
                status.accept(shaderWarning + failure.getMessage());
            }
        }
        String minecraft = installation.versions().minecraft();
        String loader = installation.versions().fabricLoader();
        Path versionPath = Path.of("versions", minecraft, minecraft + ".json");
        Path cachedVersion = files.root().resolve(versionPath);
        JsonObject vanilla;
        if (Files.isRegularFile(cachedVersion)) {
            vanilla = GameFiles.readJson(cachedVersion);
        } else {
            var versionList = files.json(new GameFiles.Download("metadata/version-manifest.json", VERSION_LIST, null));
            JsonObject version = findVersion(versionList, minecraft);
            vanilla = files.json(new GameFiles.Download(versionPath.toString(), string(version, "url"),
                    string(version, "sha1")));
        }
        var fabric = files.json(new GameFiles.Download("metadata/fabric-" + minecraft + "-" + loader + ".json",
                "https://meta.fabricmc.net/v2/versions/loader/" + minecraft + "/" + loader + "/profile/json", null));

        var downloads = new ArrayList<GameFiles.Download>();
        var classpath = new ArrayList<String>();
        List<GameFiles.Download> libraries = libraries(vanilla, fabric, system);
        var client = vanilla.getAsJsonObject("downloads").getAsJsonObject("client");
        downloads.addAll(libraries);
        downloads.add(mojangDownload("versions/" + minecraft + "/" + minecraft + ".jar", client));
        for (var jar : downloads) {
            classpath.add(files.root().resolve(jar.path()).toString());
        }

        JsonObject assetIndex = vanilla.getAsJsonObject("assetIndex");
        String assetId = string(assetIndex, "id");
        var assets = files.json(mojangDownload("assets/indexes/" + assetId + ".json", assetIndex));
        downloads.addAll(assetDownloads(assets));
        files.installAll(downloads, status);

        Path natives = installation.game().resolve("natives");
        Files.createDirectories(natives);
        Map<String, String> values = launchValues(installation, files.root(), natives, assetId, classpath, playerName);
        var arguments = launchArguments(vanilla, fabric, system, values);
        configureGraphics(arguments, mode, system, System.getProperty("os.arch"), installation);
        status.accept(shaderWarning + "正在打开 Minecraft，进入「单人游戏」后选择世界。");
        return installation.start(java, arguments);
    }

    static void configureGraphics(List<String> arguments, GraphicsMode mode, String system,
                                  String architecture, NinaInstallation installation) throws IOException {
        if (mode == GraphicsMode.COMPATIBLE) {
            arguments.addFirst("-Dfabric.debug.disableModIds=iris,sodium");
            if (system.equals("osx")) {
                arguments.addAll(List.of("--graphicsBackend", "opengl"));
            }
            return;
        }
        if (mode == GraphicsMode.SODIUM) {
            arguments.addFirst("-Dfabric.debug.disableModIds=iris");
        }
        if (system.equals("osx") && List.of("arm64", "aarch64").contains(architecture)
                && installation.usesDefaultGraphicsBackend()) {
            arguments.addAll(List.of("--graphicsBackend", "vulkan"));
        }
    }

    static JsonObject findVersion(JsonObject manifest, String version) throws IOException {
        for (JsonElement entry : manifest.getAsJsonArray("versions")) {
            JsonObject candidate = entry.getAsJsonObject();
            if (string(candidate, "id").equals(version)) {
                return candidate;
            }
        }
        throw new IOException("没有找到 Minecraft " + version + " 的下载信息。");
    }

    static List<GameFiles.Download> libraries(JsonObject vanilla, JsonObject fabric, String system) {
        var files = new ArrayList<GameFiles.Download>();
        for (JsonElement entry : fabric.getAsJsonArray("libraries")) {
            JsonObject library = entry.getAsJsonObject();
            String[] parts = string(library, "name").split(":");
            String path = parts[0].replace('.', '/') + "/" + parts[1] + "/" + parts[2]
                    + "/" + parts[1] + "-" + parts[2] + ".jar";
            String sha1 = library.has("sha1") ? string(library, "sha1") : null;
            files.add(new GameFiles.Download("libraries/" + path, string(library, "url") + path, sha1));
        }
        for (JsonElement entry : vanilla.getAsJsonArray("libraries")) {
            JsonObject library = entry.getAsJsonObject();
            if (allowed(library, system)) {
                JsonObject artifact = library.getAsJsonObject("downloads").getAsJsonObject("artifact");
                files.add(mojangDownload("libraries/" + string(artifact, "path"), artifact));
            }
        }
        return files;
    }

    static List<GameFiles.Download> assetDownloads(JsonObject assets) {
        var downloads = new LinkedHashMap<String, GameFiles.Download>();
        for (var entry : assets.getAsJsonObject("objects").entrySet()) {
            String hash = string(entry.getValue().getAsJsonObject(), "hash");
            String name = hash.substring(0, 2) + "/" + hash;
            downloads.putIfAbsent(hash, new GameFiles.Download("assets/objects/" + name,
                    "https://resources.download.minecraft.net/" + name, hash));
        }
        return new ArrayList<>(downloads.values());
    }

    private static GameFiles.Download mojangDownload(String path, JsonObject artifact) {
        return new GameFiles.Download(path, string(artifact, "url"), string(artifact, "sha1"));
    }

    static Map<String, String> launchValues(NinaInstallation installation, Path runtime, Path natives,
                                           String assetId, List<String> classpath, String playerName) {
        return Map.ofEntries(
                Map.entry("natives_directory", natives.toString()),
                Map.entry("classpath", String.join(File.pathSeparator, classpath)),
                Map.entry("launcher_name", "Nina"),
                Map.entry("launcher_version", installation.versions().nina()),
                Map.entry("auth_player_name", playerName),
                Map.entry("version_name", installation.versions().minecraft()),
                Map.entry("game_directory", installation.game().toString()),
                Map.entry("assets_root", runtime.resolve("assets").toString()),
                Map.entry("assets_index_name", assetId),
                Map.entry("auth_uuid", UUID.nameUUIDFromBytes(("OfflinePlayer:" + playerName)
                        .getBytes(StandardCharsets.UTF_8)).toString().replace("-", "")),
                Map.entry("auth_access_token", "0"),
                Map.entry("clientid", ""),
                Map.entry("auth_xuid", ""),
                Map.entry("version_type", "release"));
    }

    static List<String> launchArguments(JsonObject vanilla, JsonObject fabric, String system, Map<String, String> values) {
        var result = new ArrayList<String>();
        long memoryMiB = ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory
                .getOperatingSystemMXBean()).getTotalMemorySize() / (1024 * 1024);
        result.add("-Xmx" + (memoryMiB >= 8192 ? "4096m" : "2048m"));
        appendArguments(result, vanilla.getAsJsonObject("arguments").getAsJsonArray("jvm"), system, values);
        appendArguments(result, fabric.getAsJsonObject("arguments").getAsJsonArray("jvm"), system, values);
        result.add(string(fabric, "mainClass"));
        appendArguments(result, vanilla.getAsJsonObject("arguments").getAsJsonArray("game"), system, values);
        appendArguments(result, fabric.getAsJsonObject("arguments").getAsJsonArray("game"), system, values);
        return result;
    }

    private static void appendArguments(List<String> result, JsonArray entries, String system, Map<String, String> values) {
        for (JsonElement entry : entries) {
            if (entry.isJsonPrimitive()) {
                result.add(substitute(entry.getAsString(), values));
            } else if (allowed(entry.getAsJsonObject(), system)) {
                JsonElement value = entry.getAsJsonObject().get("value");
                if (value.isJsonArray()) {
                    for (JsonElement argument : value.getAsJsonArray()) {
                        result.add(substitute(argument.getAsString(), values));
                    }
                } else {
                    result.add(substitute(value.getAsString(), values));
                }
            }
        }
    }

    private static String substitute(String argument, Map<String, String> values) {
        return PLACEHOLDER.matcher(argument).replaceAll(match -> Matcher.quoteReplacement(
                Objects.requireNonNull(values.get(match.group(1)), match.group(1))));
    }

    private static boolean allowed(JsonObject object, String system) {
        if (!object.has("rules")) {
            return true;
        }
        boolean allowed = false;
        for (JsonElement entry : object.getAsJsonArray("rules")) {
            JsonObject rule = entry.getAsJsonObject();
            if (rule.has("features")) {
                continue;
            }
            JsonObject os = rule.getAsJsonObject("os");
            if (os != null && ((os.has("name") && !string(os, "name").equals(system))
                    || (os.has("arch") && !string(os, "arch").equals(System.getProperty("os.arch"))))) {
                continue;
            }
            allowed = "allow".equals(string(rule, "action"));
        }
        return allowed;
    }

    private static String string(JsonObject object, String key) {
        return object.get(key).getAsString();
    }
}
