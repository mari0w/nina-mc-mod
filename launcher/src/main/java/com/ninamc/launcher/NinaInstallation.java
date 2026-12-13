package com.ninamc.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Properties;

record NinaInstallation(Path root, Versions versions) {
    record Versions(String minecraft, String fabricLoader, String fabricApi, String nina) {
        static Versions bundled() throws IOException {
            Properties properties = new Properties();
            try (InputStream bundle = resource("/version.properties")) {
                properties.load(bundle);
            }
            return new Versions(
                    properties.getProperty("minecraft"),
                    properties.getProperty("fabricLoader"),
                    properties.getProperty("fabricApi"),
                    properties.getProperty("nina"));
        }
    }

    static NinaInstallation current() throws IOException {
        return new NinaInstallation(
                dataDirectory(System.getProperty("os.name"), System.getenv("APPDATA"),
                        Path.of(System.getProperty("user.home"))),
                Versions.bundled());
    }

    static Path dataDirectory(String system, String appData, Path home) {
        if (system.startsWith("Windows")) {
            Path base = appData == null || appData.isBlank() ? home.resolve("AppData/Roaming") : Path.of(appData);
            return base.resolve("Nina");
        }
        return home.resolve("Library/Application Support/Nina");
    }

    Path saves() {
        return game().resolve("saves");
    }

    Path game() {
        return root.resolve("instances/nina/minecraft");
    }

    GraphicsMode graphicsMode() throws IOException {
        Path preference = root.resolve("disable-shader-mods");
        if (Files.notExists(preference)) {
            return GraphicsMode.SHADERS;
        }
        return Files.readString(preference).strip().equals("sodium")
                ? GraphicsMode.SODIUM : GraphicsMode.COMPATIBLE;
    }

    void saveGraphicsMode(GraphicsMode mode) throws IOException {
        Path preference = root.resolve("disable-shader-mods");
        if (mode == GraphicsMode.SHADERS) {
            Files.deleteIfExists(preference);
        } else {
            Files.createDirectories(root);
            Files.writeString(preference, mode == GraphicsMode.SODIUM ? "sodium" : "");
        }
    }

    boolean usesDefaultGraphicsBackend() throws IOException {
        return Files.readString(game().resolve("options.txt")).lines()
                .filter(line -> line.startsWith("preferredGraphicsBackend:"))
                .allMatch(line -> line.equals("preferredGraphicsBackend:\"default\""));
    }

    GameFiles gameFiles(String system) {
        if (system.equals("windows")) {
            return new GameFiles(root.resolve("runtime"), List.of(root.resolveSibling(".minecraft")));
        }
        return new GameFiles(root.resolve("runtime"),
                List.of(root.resolveSibling("minecraft"), Path.of("/Applications/.minecraft")));
    }

    void prepare() throws IOException {
        Path mods = game().resolve("mods");
        Files.createDirectories(mods);
        Files.createDirectories(saves());

        for (String file : new String[]{"Nina.jar", "Fabric-API.jar"}) {
            try (InputStream bundledMod = resource("/mods/" + file)) {
                writeChanged(mods.resolve(file), bundledMod.readAllBytes());
            }
        }

        Path options = game().resolve("options.txt");
        String settings = Files.notExists(options) ? "" : Files.readString(options);
        List<String> defaults = new ArrayList<>();
        if (settings.lines().noneMatch(line -> line.startsWith("lang:"))) {
            defaults.add("lang:zh_cn");
        }
        if (settings.lines().noneMatch(line -> line.startsWith("gamma:"))) {
            defaults.add("gamma:1.0");
        }
        if (!defaults.isEmpty()) {
            String separator = settings.contains("\r\n") ? "\r\n" : "\n";
            boolean endsOnNewLine = settings.isEmpty() || settings.endsWith("\n") || settings.endsWith("\r");
            Files.writeString(options, (endsOnNewLine ? "" : separator) + String.join(separator, defaults) + separator,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    String localName(String systemName) throws IOException {
        Path preference = root.resolve("player-name.txt");
        if (Files.isRegularFile(preference)) {
            String savedName = Files.readString(preference).strip();
            if (validName(savedName)) {
                return savedName;
            }
        }
        String plainName = systemName.replaceAll("[^A-Za-z0-9_]", "");
        return validName(plainName) ? Character.toUpperCase(plainName.charAt(0)) + plainName.substring(1) : "Player";
    }

    void saveName(String name) throws IOException {
        if (!validName(name)) {
            throw new IOException("玩家名需要 3 到 16 个英文字母、数字或下划线。");
        }
        Files.createDirectories(root);
        Files.writeString(root.resolve("player-name.txt"), name);
    }

    private static boolean validName(String name) {
        return name.matches("[A-Za-z0-9_]{3,16}");
    }

    Path gameJava(String system) throws IOException {
        String binary = system.equals("windows") ? "javaw.exe" : "java";
        Path current = Path.of(System.getProperty("java.home"));
        if (Runtime.version().feature() >= 25) {
            return current.resolve("bin").resolve(binary);
        }

        List<Path> homes = new ArrayList<>();
        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isBlank()) {
            homes.add(Path.of(javaHome));
        }
        if (system.equals("osx")) {
            for (String prefix : List.of("/opt/homebrew", "/usr/local")) {
                homes.add(Path.of(prefix, "opt/openjdk@25/libexec/openjdk.jdk/Contents/Home"));
            }
        }
        for (Path home : homes) {
            Path java = home.resolve("bin").resolve(binary);
            if (Files.isRegularFile(java) && supportsGame(home)) {
                return java;
            }
        }
        throw new IOException("Minecraft 26.3 需要 Java 25。请使用已安装的 Java 25 打开 Nina.jar。");
    }

    static boolean supportsGame(Path home) throws IOException {
        Path release = home.resolve("release");
        if (!Files.isRegularFile(release)) {
            return false;
        }
        var properties = new Properties();
        try (var input = Files.newInputStream(release)) {
            properties.load(input);
        }
        String version = properties.getProperty("JAVA_VERSION", "").replace("\"", "");
        try {
            return Runtime.Version.parse(version).feature() >= 25;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    Process start(Path java, List<String> arguments) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.addAll(arguments);
        return new ProcessBuilder(command)
                .directory(game().toFile())
                .redirectErrorStream(true)
                .redirectOutput(root.resolve("last-launch.log").toFile())
                .start();
    }

    private static void writeChanged(Path path, byte[] data) throws IOException {
        if (Files.notExists(path) || !Arrays.equals(data, Files.readAllBytes(path))) {
            Files.write(path, data);
        }
    }

    private static InputStream resource(String path) {
        return Objects.requireNonNull(NinaInstallation.class.getResourceAsStream(path), path);
    }
}
