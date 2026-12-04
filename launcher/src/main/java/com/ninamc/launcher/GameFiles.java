package com.ninamc.launcher;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

record GameFiles(Path root, List<Path> existingInstallations) {
    private static final Set<String> DOWNLOAD_HOSTS = Set.of(
            "piston-meta.mojang.com", "piston-data.mojang.com", "libraries.minecraft.net",
            "resources.download.minecraft.net", "meta.fabricmc.net", "maven.fabricmc.net");
    private static final int DOWNLOAD_ATTEMPTS = 3;
    private static final int READ_TIMEOUT_MILLIS = 20_000;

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
        status.accept("正在检查或下载游戏文件，共 " + downloads.size() + " 项。");
        try (var workers = Executors.newFixedThreadPool(12)) {
            var completions = new ExecutorCompletionService<Path>(workers);
            for (var download : downloads) {
                completions.submit(() -> install(download));
            }
            try {
                for (int left = downloads.size() - 1; left >= 0; left--) {
                    completions.take().get();
                    if (left < 10 || left % 25 == 0) {
                        status.accept("正在检查或下载游戏文件，剩余 " + left + " 项。");
                    }
                }
            } catch (ExecutionException failed) {
                throw new IOException(failed.getCause().getMessage(), failed.getCause());
            } finally {
                workers.shutdownNow();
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
                download(downloadUri(file.url()), temporary, file, READ_TIMEOUT_MILLIS);
            } else if (!matches(temporary, file.sha1())) {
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

    static void download(URI source, Path target, Download file, int readTimeoutMillis)
            throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try {
                downloadOnce(source, target, file.sha1(), readTimeoutMillis);
                return;
            } catch (IOException failed) {
                if (attempt == DOWNLOAD_ATTEMPTS) {
                    throw new IOException("游戏下载未完成：" + file.path() + "\n下载来源：" + source.getHost()
                            + "\n请检查网络后再点「开始游戏」。已校验通过的文件会保留。", failed);
                }
                Thread.sleep(250L * attempt);
            }
        }
    }

    private static void downloadOnce(URI source, Path target, String sha1, int readTimeoutMillis)
            throws IOException, InterruptedException {
        var connection = (HttpURLConnection) source.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(readTimeoutMillis);
        boolean verified = false;
        try {
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new IOException("游戏下载失败，HTTP " + status + "。");
            }
            long expectedBytes = connection.getContentLengthLong();
            long written = 0;
            try (var input = connection.getInputStream(); var output = Files.newOutputStream(target)) {
                byte[] buffer = new byte[8192];
                for (int count; (count = input.read(buffer)) != -1;) {
                    if (Thread.interrupted()) {
                        throw new InterruptedException("游戏下载已中断。");
                    }
                    output.write(buffer, 0, count);
                    written += count;
                }
            }
            if ((expectedBytes >= 0 && written != expectedBytes) || !matches(target, sha1)) {
                throw new IOException("下载内容不完整或校验失败。");
            }
            verified = true;
        } finally {
            if (!verified) {
                connection.disconnect();
            }
        }
    }
}
