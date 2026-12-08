package com.ninamc.launcher;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import javax.net.ssl.SSLHandshakeException;

final class NinaUpdates {
    private static final String REPOSITORY = "mari0w/nina-mc-mod";
    private static final URI LATEST = URI.create("https://api.github.com/repos/" + REPOSITORY + "/releases/latest");
    private static final URI LATEST_PAGE = URI.create("https://github.com/" + REPOSITORY + "/releases/latest");
    private static final String TAG_PATH = "/" + REPOSITORY + "/releases/tag/v";
    private static final Pattern VERSION = Pattern.compile("(?:0|[1-9][0-9]{0,8})(?:\\.(?:0|[1-9][0-9]{0,8})){2}");
    private static final Pattern SHA256 = Pattern.compile("sha256:[a-f0-9]{64}");
    private static final int METADATA_LIMIT = 512 * 1024;
    private static final Pattern PATCH_NAME = Pattern.compile(NinaPatch.PREFIX + "([a-f0-9]{64})"
        + Pattern.quote(NinaPatch.SUFFIX));
    private static final int CONNECT_TIMEOUT_MILLIS = 7_000;
    private static final int CHECK_READ_TIMEOUT_MILLIS = 8_000;
    private static final int DOWNLOAD_READ_TIMEOUT_MILLIS = 20_000;
    private static final String VERSION_PAGE = "读取发布页";
    private static final String RELEASE_METADATA = "查询版本";
    private static final String DOWNLOAD = "下载更新包";
    private final Transport transport;

    NinaUpdates() {
        this((uri, method, accept) -> fetch(uri, method, accept,
                "application/octet-stream".equals(accept) ? DOWNLOAD_READ_TIMEOUT_MILLIS : CHECK_READ_TIMEOUT_MILLIS));
    }

    NinaUpdates(Transport transport) {
        this.transport = transport;
    }

    Optional<Release> checkAutomatically(String newestLocalVersion) throws IOException, InterruptedException {
        try (var response = request(LATEST_PAGE, "HEAD", "text/html", VERSION_PAGE)) {
            if (response.status() == 404) {
                return Optional.empty();
            }
            if (!redirect(response.status())) {
                throw httpFailure(VERSION_PAGE, LATEST_PAGE.getHost(), response.status());
            }
            String latest = versionFromRedirect(response.location());
            if (Arrays.compare(versionParts(latest), versionParts(newestLocalVersion)) <= 0) {
                return Optional.empty();
            }
        } catch (NetworkFailure pageFailure) {
            try {
                return check(newestLocalVersion);
            } catch (IOException failed) {
                failed.addSuppressed(pageFailure);
                throw failed;
            }
        }
        return check(newestLocalVersion);
    }

    private static String versionFromRedirect(String location) throws IOException {
        URI target;
        try {
            target = LATEST_PAGE.resolve(location);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new IOException("GitHub 返回的最新发布地址无效。", invalid);
        }
        String path = target.getRawPath();
        if (!"https".equals(target.getScheme()) || !LATEST_PAGE.getRawAuthority().equals(target.getRawAuthority())
                || !path.startsWith(TAG_PATH)) {
            throw new IOException("GitHub 返回的最新发布地址无效。");
        }
        return path.substring(TAG_PATH.length());
    }

    Optional<Release> check(String newestLocalVersion) throws IOException, InterruptedException {
        return retryNetwork(() -> checkMetadata(newestLocalVersion));
    }

    private Optional<Release> checkMetadata(String newestLocalVersion) throws IOException, InterruptedException {
        try (var response = request(LATEST, "GET", "application/vnd.github+json", RELEASE_METADATA)) {
            if (response.status() == 404) {
                return Optional.empty();
            }
            checkSuccess(RELEASE_METADATA, LATEST.getHost(), response.status());
            byte[] json;
            try {
                json = response.body().readNBytes(METADATA_LIMIT + 1);
            } catch (IOException failure) {
                throw networkFailure(RELEASE_METADATA, LATEST.getHost(), failure);
            }
            if (json.length > METADATA_LIMIT) {
                throw new IOException("GitHub 返回的更新信息太大。");
            }
            return findUpdate(new String(json, StandardCharsets.UTF_8), newestLocalVersion);
        }
    }

    private static Optional<Release> findUpdate(String json, String newestLocalVersion) throws IOException {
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
        if (Arrays.compare(versionParts(version), versionParts(newestLocalVersion)) <= 0) {
            return Optional.empty();
        }
        if (info.assets != null) {
            for (ReleaseAsset asset : info.assets) {
                if (asset != null && NinaUpdateInstaller.PACKAGE_NAME.equals(asset.name) && "uploaded".equals(asset.state)) {
                    if (asset.size <= 0 || asset.size > NinaPatch.MAX_PACKAGE_SIZE
                            || asset.digest == null || !SHA256.matcher(asset.digest).matches()) {
                        throw new IOException("更新包的大小或 SHA-256 校验值无效。");
                    }
                    return Optional.of(new Release(version, asset.download(), findPatch(info.assets, asset.size)));
                }
            }
        }
        throw new IOException("GitHub 上的最新版本缺少 Nina.jar。");
    }

    private static Patch findPatch(List<ReleaseAsset> assets, long fullSize) {
        for (var asset : assets) {
            if (asset == null || asset.name == null || !"uploaded".equals(asset.state) || asset.size <= 0
                    || asset.size >= fullSize || asset.digest == null || !SHA256.matcher(asset.digest).matches()) {
                continue;
            }
            var name = PATCH_NAME.matcher(asset.name);
            if (name.matches()) {
                return new Patch(asset.download(), name.group(1));
            }
        }
        return null;
    }

    private static int[] versionParts(String version) throws IOException {
        if (!VERSION.matcher(version).matches()) {
            throw new IOException("Nina 版本号无效。");
        }
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    Path download(Path installed, Release release, Progress progress) throws IOException, InterruptedException {
        Path work = Files.createTempDirectory(installed.getParent(), NinaUpdateInstaller.WORK_PREFIX);
        Path staged = work.resolve(NinaUpdateInstaller.PACKAGE_NAME);
        try {
            if (!stagePatch(installed, release, progress, staged)) {
                retryNetwork(() -> {
                    downloadAsset(staged, release.version, release.full, progress);
                    verifyLauncher(staged, release.version);
                    return staged;
                });
            }
            return work;
        } catch (IOException | InterruptedException | RuntimeException failure) {
            NinaUpdateInstaller.discard(work);
            throw failure;
        }
    }

    private boolean stagePatch(Path installed, Release release, Progress progress, Path staged) throws InterruptedException {
        Patch patch = release.patch;
        if (patch == null) {
            return false;
        }
        try {
            if (!NinaUpdateInstaller.sha256(installed).equals(patch.baseSha256)) {
                return false;
            }
            Path downloaded = staged.resolveSibling("delta.patch.gz");
            try {
                downloadAsset(downloaded, release.version, patch.asset, progress);
                NinaPatch.apply(installed, downloaded, staged, (int) release.full.size);
                verifyDigest(staged, release.full.sha256);
                verifyLauncher(staged, release.version);
                return true;
            } finally {
                Files.deleteIfExists(downloaded);
            }
        } catch (IOException invalidPatch) {
            return false;
        }
    }

    private void downloadAsset(Path file, String version, Asset asset, Progress progress)
            throws IOException, InterruptedException {
        URI address = URI.create("https://github.com/" + REPOSITORY + "/releases/download/v" + version + "/" + asset.name);
        for (int redirects = 0; redirects <= 3; redirects++) {
            try (var response = request(address, "GET", "application/octet-stream", DOWNLOAD)) {
                if (redirect(response.status())) {
                    address = assetRedirect(response.location());
                    continue;
                }
                checkSuccess(DOWNLOAD, address.getHost(), response.status());
                saveVerified(response.body(), file, asset, progress, address.getHost());
                return;
            }
        }
        throw new IOException("GitHub 返回的更新下载地址重定向次数太多。");
    }

    private static boolean redirect(int status) {
        return status == 301 || status == 302 || status == 307 || status == 308;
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

    private static void saveVerified(InputStream input, Path file, Asset asset, Progress progress, String host)
            throws IOException {
        long written = 0;
        int reportedPercent = 0;
        progress.accept(0, asset.size);
        try (var output = Files.newOutputStream(file)) {
            byte[] buffer = new byte[8192];
            for (int count; (count = readPackage(input, buffer, host)) != -1;) {
                written += count;
                if (written > asset.size) {
                    throw new IOException("更新包的大小与发布信息不符。");
                }
                output.write(buffer, 0, count);
                int percent = (int) (100 * written / asset.size);
                if (percent != reportedPercent) {
                    progress.accept(written, asset.size);
                    reportedPercent = percent;
                }
            }
        }
        if (written != asset.size) {
            throw new NetworkFailure("更新包提前中断（" + host + "）。", true);
        }
        verifyDigest(file, asset.sha256);
    }

    private static void verifyDigest(Path file, String expected) throws IOException {
        if (!NinaUpdateInstaller.sha256(file).equals(expected)) {
            throw new IOException("更新包的 SHA-256 校验失败。");
        }
    }

    private static void verifyLauncher(Path file, String expectedVersion) throws IOException {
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
            if (!expectedVersion.equals(properties.getProperty("nina"))) {
                throw new IOException("更新包版本跟 GitHub 的版本标签不一致。");
            }
        }
    }

    private static int readPackage(InputStream input, byte[] buffer, String host) throws IOException {
        try {
            return input.read(buffer);
        } catch (IOException failure) {
            throw networkFailure(DOWNLOAD, host, failure);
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

    static Process startInstaller(Path installed, Path work, String digest, long ownerPid, Path log) throws IOException {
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
                Long.toString(ownerPid), installed.toString(), work.toString(), digest, log.toString(),
                ProcessHandle.current().info().command().orElse(""))
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException | RuntimeException failure) {
            NinaUpdateInstaller.discard(work);
            throw failure;
        }
    }

    private Response request(URI uri, String method, String accept, String stage) throws IOException, InterruptedException {
        try {
            return transport.request(uri, method, accept);
        } catch (IOException failure) {
            throw networkFailure(stage, uri.getHost(), failure);
        }
    }

    private static <T> T retryNetwork(NetworkOperation<T> operation) throws IOException, InterruptedException {
        try {
            return operation.run();
        } catch (NetworkFailure first) {
            if (!first.retryable) {
                throw first;
            }
            try {
                return operation.run();
            } catch (IOException failed) {
                failed.addSuppressed(first);
                throw failed;
            }
        }
    }

    private static void checkSuccess(String stage, String host, int status) throws IOException {
        if (status != 200) {
            throw httpFailure(stage, host, status);
        }
    }

    private static NetworkFailure httpFailure(String stage, String host, int status) {
        return new NetworkFailure(stage + "失败（" + host + "，HTTP " + status + "）。", status >= 500 && status < 600);
    }

    private static NetworkFailure networkFailure(String stage, String host, IOException failure) {
        return switch (failure) {
            case SocketTimeoutException timeout -> new NetworkFailure(stage + "超时（" + host + "）。", true);
            case UnknownHostException dns -> new NetworkFailure(stage + "时无法解析域名（" + host + "）。", true);
            case SSLHandshakeException tls -> new NetworkFailure(stage + "时 TLS 握手失败（" + host + "）。", false);
            default -> new NetworkFailure(stage + "时连接中断（" + host + "，"
                    + failure.getClass().getSimpleName() + "）。", true);
        };
    }

    static Response fetch(URI uri, String method, String accept, int readTimeoutMillis) throws IOException {
        var connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        connection.setReadTimeout(readTimeoutMillis);
        connection.setRequestMethod(method);
        connection.setRequestProperty("Accept", accept);
        connection.setRequestProperty("User-Agent", "Nina-Launcher");
        try {
            int status = connection.getResponseCode();
            InputStream body = status == 200 && !"HEAD".equals(method) ? connection.getInputStream() : InputStream.nullInputStream();
            return new Response(status, connection.getHeaderField("Location"), new FilterInputStream(body) {
                @Override
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        connection.disconnect();
                    }
                }
            });
        } catch (IOException | RuntimeException failure) {
            connection.disconnect();
            throw failure;
        }
    }

    interface Transport {
        Response request(URI uri, String method, String accept) throws IOException, InterruptedException;
    }

    private interface NetworkOperation<T> {
        T run() throws IOException, InterruptedException;
    }

    static final class NetworkFailure extends IOException {
        private static final long serialVersionUID = 1L;
        private final boolean retryable;

        private NetworkFailure(String message, boolean retryable) {
            super(message);
            this.retryable = retryable;
        }
    }

    record Response(int status, String location, InputStream body) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            body.close();
        }
    }

    interface Progress {
        void accept(long bytes, long total);
    }

    record Release(String version, Asset full, Patch patch) {
    }

    record Asset(String name, long size, String sha256) {
    }

    record Patch(Asset asset, String baseSha256) {
    }

    private record ReleaseInfo(@SerializedName("tag_name") String tag, boolean draft, boolean prerelease,
                               List<ReleaseAsset> assets) {
    }

    private record ReleaseAsset(String name, String state, long size, String digest) {
        Asset download() {
            return new Asset(name, size, digest.substring("sha256:".length()));
        }
    }
}
