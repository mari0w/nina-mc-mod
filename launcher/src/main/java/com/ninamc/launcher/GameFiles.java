package com.ninamc.launcher;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

record GameFiles(Path root, List<Path> existingInstallations) {
    private static final Set<String> DOWNLOAD_HOSTS = Set.of(
            "piston-meta.mojang.com", "piston-data.mojang.com", "libraries.minecraft.net",
            "resources.download.minecraft.net", "meta.fabricmc.net", "maven.fabricmc.net");
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    record Download(String path, String url, String sha1) {
    }

    JsonObject json(Download file) throws IOException, InterruptedException {
        return readJson(install(file));
    }

    static JsonObject readJson(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    void installAll(List<Download> downloads, Consumer<String> status) throws IOException, InterruptedException {
        var remaining = new java.util.concurrent.atomic.AtomicInteger(downloads.size());
        try (var workers = Executors.newFixedThreadPool(12)) {
            var jobs = downloads.stream().<Callable<Path>>map(download -> () -> {
                Path path = install(download);
                int left = remaining.decrementAndGet();
                if (left % 100 == 0) {
                    status.accept("正在检查或下载游戏文件，剩余 " + left + " 项。");
                }
                return path;
            }).toList();
            for (var job : workers.invokeAll(jobs)) {
                try {
                    job.get();
                } catch (ExecutionException failed) {
                    throw new IOException(failed.getCause().getMessage(), failed.getCause());
                }
            }
        }
    }

    Path install(Download file) throws IOException, InterruptedException {
        Path target = within(root, file.path());
        if (matches(target, file.sha1())) {
            return target;
        }
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), ".nina-", ".part");
        try {
            boolean reused = false;
            if (file.sha1() != null) {
                for (Path installation : existingInstallations) {
                    Path candidate = within(installation, file.path());
                    if (matches(candidate, file.sha1())) {
                        Files.copy(candidate, temporary, StandardCopyOption.REPLACE_EXISTING);
                        reused = true;
                        break;
                    }
                }
            }
            if (!reused) {
                download(downloadUri(file.url()), temporary);
            }
            if (!matches(temporary, file.sha1())) {
                throw new IOException("游戏下载校验失败：" + target.getFileName());
            }
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static URI downloadUri(String address) throws IOException {
        URI uri = URI.create(address);
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !DOWNLOAD_HOSTS.contains(uri.getHost())) {
            throw new IOException("下载地址不属于 Minecraft 或 Fabric。");
        }
        return uri;
    }

    private static Path within(Path root, String relativePath) throws IOException {
        Path path = root.resolve(relativePath).normalize();
        if (!path.startsWith(root) || path.equals(root)) {
            throw new IOException("下载文件的目标路径无效。");
        }
        return path;
    }

    private static boolean matches(Path file, String sha1) throws IOException {
        if (!Files.isRegularFile(file)) {
            return false;
        }
        if (sha1 == null) {
            return Files.size(file) > 0;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (var input = new DigestInputStream(Files.newInputStream(file), digest)) {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest()).equals(sha1);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    static void download(URI source, Path target) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(source).timeout(Duration.ofMinutes(2)).build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofFile(target));
        if (response.statusCode() != 200) {
            throw new IOException("游戏下载失败，HTTP " + response.statusCode() + "：" + source.getHost());
        }
    }
}
