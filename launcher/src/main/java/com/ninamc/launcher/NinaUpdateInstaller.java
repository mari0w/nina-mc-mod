package com.ninamc.launcher;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;
import javax.swing.JOptionPane;
import javax.swing.UIManager;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public final class NinaUpdateInstaller {
    static final String PACKAGE_NAME = "Nina.jar";
    static final String WORK_PREFIX = ".nina-update-";

    private NinaUpdateInstaller() {
    }

    public static void main(String[] args) {
        Path installed = Path.of(args[1]);
        Path work = Path.of(args[2]);
        try {
            checkPaths(installed, work);
        } catch (IOException invalid) {
            showError(invalid);
            return;
        }
        try {
            var owner = ProcessHandle.of(Long.parseLong(args[0]));
            if (owner.isPresent()) {
                owner.get().onExit().get(45, TimeUnit.SECONDS);
            }
            install(installed, work, args[3]);
            new ProcessBuilder(javaCommand(), "-jar", installed.toString())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (Exception failure) {
            showError(failure);
        } finally {
            discard(work);
        }
    }

    static void install(Path installed, Path work, String digest) throws IOException {
        checkPaths(installed, work);
        Path staged = work.resolve(PACKAGE_NAME);
        if (!Files.isRegularFile(staged, NOFOLLOW_LINKS) || !sha256(staged).equals(digest)) {
            throw new IOException("更新包的 SHA-256 校验失败。");
        }
        Files.move(staged, installed, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void checkPaths(Path installed, Path work) throws IOException {
        if (!Files.isRegularFile(installed, NOFOLLOW_LINKS)
            || !Files.isDirectory(work, NOFOLLOW_LINKS)
            || !installed.toRealPath().equals(installed)
            || !work.toRealPath().equals(work)
            || !work.getFileName().toString().startsWith(WORK_PREFIX)
            || !work.getParent().equals(installed.getParent())) {
            throw new IOException("更新目录无效。请把 Nina.jar 放在本机可写目录后重试。");
        }
    }

    static String sha256(Path file) throws IOException {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            try (var input = new DigestInputStream(Files.newInputStream(file), hash)) {
                input.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    static String javaCommand() {
        String name = System.getProperty("os.name").startsWith("Windows") ? "javaw.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", name).toString();
    }

    static void discard(Path work) {
        try (var files = Files.walk(work)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (IOException ignored) {
        }
    }

    private static void showError(Exception failure) {
        UIManager.put("OptionPane.okButtonText", "确定");
        JOptionPane.showMessageDialog(null,
            "更新未能完成。请关闭其他 Nina 窗口后，再打开 Nina.jar 重试。\n" + failure.getMessage(),
            "Nina 更新", JOptionPane.ERROR_MESSAGE);
    }
}
