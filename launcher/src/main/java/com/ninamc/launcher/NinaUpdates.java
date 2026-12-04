package com.ninamc.launcher;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

final class NinaUpdates {
    private static final String REPOSITORY = "mari0w/nina-mc-mod";
    private static final URI LATEST = URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases/latest");
    private static final Pattern VERSION = Pattern.compile("(?:0|[1-9][0-9]{0,8})(?:\\.(?:0|[1-9][0-9]{0,8})){2}");
    private static final Pattern SHA256 = Pattern.compile("sha256:[a-f0-9]{64}");
    private static final int METADATA_LIMIT = 512 * 1024;
    private static final int PACKAGE_LIMIT = 64 * 1024 * 1024;
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(12)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final Transport transport;

    NinaUpdates() {
        this(NinaUpdates::fetch);
    }

    NinaUpdates(Transport transport) {
        this.transport = transport;
    }

    Optional<Release> check(String installedVersion) throws IOException, InterruptedException {
        try (var response = transport.get(LATEST, "application/vnd.github+json")) {
            if (response.status() == 404) {
                return Optional.empty();
            }
            checkSuccess(response.status());
            byte[] json = response.body().readNBytes(METADATA_LIMIT + 1);
            if (json.length > METADATA_LIMIT) {
                throw new IOException("GitHub 返回的更新信息太大。");
            }
            return findUpdate(new String(json, StandardCharsets.UTF_8), installedVersion);
        }
    }

    private static Optional<Release> findUpdate(String json, String installedVersion) throws IOException {
        ReleaseInfo info;
        try {
            info = new Gson().fromJson(json, ReleaseInfo.class);
        } catch (JsonParseException invalid) {
            throw new IOException("GitHub 返回的更新信息无法读取。", invalid);
        }
        if (info == null) {
            throw new IOException("GitHub 返回的更新信息为空。");
        }
        if (info.draft || info.prerelease) {
            return Optional.empty();
        }
        if (info.tag == null || !info.tag.startsWith("v")) {
            throw new IOException("GitHub 的版本标签无效。");
        }
        String version = info.tag.substring(1);
        if (Arrays.compare(versionParts(version), versionParts(installedVersion)) <= 0) {
            return Optional.empty();
        }
        if (info.assets != null) {
            for (ReleaseAsset asset : info.assets) {
                if (asset != null && NinaUpdateInstaller.PACKAGE_NAME.equals(asset.name) && "uploaded".equals(asset.state)) {
                    if (asset.size <= 0 || asset.size > PACKAGE_LIMIT
                            || asset.digest == null || !SHA256.matcher(asset.digest).matches()) {
                        throw new IOException("更新包的大小或 SHA-256 校验值无效。");
                    }
                    return Optional.of(new Release(version, asset.size, asset.digest.substring("sha256:".length())));
                }
            }
        }
        throw new IOException("GitHub 上的最新版本缺少 Nina.jar。");
    }

    private static int[] versionParts(String version) throws IOException {
        if (!VERSION.matcher(version).matches()) {
            throw new IOException("Nina 版本号无效。");
        }
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    Path download(Path installed, Release release) throws IOException, InterruptedException {
        Path work = Files.createTempDirectory(installed.getParent(), NinaUpdateInstaller.WORK_PREFIX);
        Path staged = work.resolve(NinaUpdateInstaller.PACKAGE_NAME);
        try {
            URI request = URI.create("https://github.com/" + REPOSITORY + "/releases/download/v"
                + release.version() + "/" + NinaUpdateInstaller.PACKAGE_NAME);
            for (int redirects = 0; redirects <= 3; redirects++) {
                try (var response = transport.get(request, "application/octet-stream")) {
                    if (response.status() == 301 || response.status() == 302
                        || response.status() == 307 || response.status() == 308) {
                        request = assetRedirect(response.location());
                        continue;
                    }
                    checkSuccess(response.status());
                    saveVerified(response.body(), staged, release);
                    return work;
                }
            }
            throw new IOException("GitHub 的更新下载地址重定向次数太多。");
        } catch (IOException | InterruptedException | RuntimeException failure) {
            NinaUpdateInstaller.discard(work);
            throw failure;
        }
    }

    static URI assetRedirect(String location) throws IOException {
        try {
            URI uri = new URI(location);
            if ("https".equals(uri.getScheme()) && uri.getUserInfo() == null && uri.getFragment() == null
                && (uri.getPort() == -1 || uri.getPort() == 443)
                && ("release-assets.githubusercontent.com".equals(uri.getHost())
                    || "objects.githubusercontent.com".equals(uri.getHost()))) {
                return uri;
            }
        } catch (URISyntaxException | NullPointerException invalid) {
            throw new IOException("GitHub 返回的更新下载地址无效。", invalid);
        }
        throw new IOException("更新下载地址不属于 GitHub Releases。");
    }

    private static void saveVerified(InputStream input, Path file, Release release) throws IOException {
        long written = 0;
        try (var output = Files.newOutputStream(file)) {
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1;) {
                written += count;
                if (written > release.size()) {
                    throw new IOException("更新包的大小与发布信息不符。");
                }
                output.write(buffer, 0, count);
            }
        }
        if (written != release.size()) {
            throw new IOException("更新包的大小与发布信息不符。");
        }
        if (!NinaUpdateInstaller.sha256(file).equals(release.sha256())) {
            throw new IOException("更新包的 SHA-256 校验失败。");
        }
        try (var jar = new JarFile(file.toFile())) {
            var version = jar.getJarEntry("version.properties");
            var manifest = jar.getManifest();
            if (version == null || version.getSize() > 4096 || manifest == null
                || !NinaLauncher.class.getName().equals(manifest.getMainAttributes().getValue("Main-Class"))
                || jar.getJarEntry(NinaLauncher.class.getName().replace('.', '/') + ".class") == null
                || jar.getJarEntry("mods/Nina.jar") == null || jar.getJarEntry("mods/Fabric-API.jar") == null) {
                throw new IOException("更新包不是完整的 Nina 启动器。");
            }
            Properties properties = new Properties();
            try (var contents = jar.getInputStream(version)) {
                properties.load(contents);
            }
            if (!release.version().equals(properties.getProperty("nina"))) {
                throw new IOException("更新包版本跟 GitHub 的版本标签不一致。");
            }
        }
    }

    static Path runningJar() throws IOException {
        try {
            Path file = Path.of(NinaLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
            if (Files.isRegularFile(file) && file.getFileName().toString().endsWith(".jar")) {
                return file;
            }
        } catch (URISyntaxException invalid) {
            throw new IOException("找不到正在运行的 Nina.jar。", invalid);
        }
        throw new IOException("请从 Nina.jar 打开启动器后再安装更新。");
    }

    static Process startInstaller(Path installed, Path work, String digest, long ownerPid) throws IOException {
        String type = NinaUpdateInstaller.class.getName();
        String resource = type.replace('.', '/') + ".class";
        Path helper = work.resolve(resource);
        try (var program = NinaUpdates.class.getResourceAsStream("/" + resource)) {
            if (program == null) {
                throw new IOException("启动器缺少更新程序。");
            }
            Files.createDirectories(helper.getParent());
            Files.copy(program, helper);
            return new ProcessBuilder(NinaUpdateInstaller.javaCommand(), "-cp", work.toString(), type,
                Long.toString(ownerPid), installed.toString(), work.toString(), digest)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException | RuntimeException failure) {
            NinaUpdateInstaller.discard(work);
            throw failure;
        }
    }

    private static void checkSuccess(int status) throws IOException {
        if (status != 200) {
            throw new IOException("GitHub 请求失败，HTTP " + status + "。");
        }
    }

    private static Response fetch(URI uri, String accept) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).header("Accept", accept)
            .header("User-Agent", "Nina-Launcher").build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        return new Response(response.statusCode(), response.headers().firstValue("Location").orElse(null), response.body());
    }

    interface Transport {
        Response get(URI uri, String accept) throws IOException, InterruptedException;
    }

    record Response(int status, String location, InputStream body) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            body.close();
        }
    }

    record Release(String version, long size, String sha256) {
    }

    private record ReleaseInfo(@SerializedName("tag_name") String tag, boolean draft, boolean prerelease,
                               List<ReleaseAsset> assets) {
    }

    private record ReleaseAsset(String name, String state, long size, String digest) {
    }
}
