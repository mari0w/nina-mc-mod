package com.ninamc.launcher;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.UIManager;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public final class NinaUpdateInstaller {
    static final String PACKAGE_NAME = "Nina.jar";
    static final String WORK_PREFIX = ".nina-update-";
    static final String RECOVERY_ARGUMENT = "--nina-update-recovery";

    private NinaUpdateInstaller() {
    }

    public static void main(String[] args) {
        Path installed = Path.of(args[1]);
        Path work = Path.of(args[2]);
        Path log = Path.of(args[4]);
        try {
            checkPaths(installed, work);
        } catch (IOException invalid) {
            showError(log, "无法使用更新目录。", invalid);
            return;
        }
        boolean ownerExited = false;
        try {
            var owner = ProcessHandle.of(Long.parseLong(args[0]));
            if (owner.isPresent()) {
                owner.get().onExit().get(25, TimeUnit.SECONDS);
            }
            ownerExited = true;
            install(installed, work, args[3]);
        } catch (Exception failure) {
            Path staged = work.resolve(PACKAGE_NAME);
            String recovery = "";
            if (verified(staged, args[3])) {
                recovery = "\n已保留通过校验的更新包：\n" + staged;
            } else {
                discard(work);
            }
            String details = (ownerExited ? "替换启动器" : "等待当前 Nina 退出") + "失败，原启动器仍可打开。";
            if (failure instanceof FileSystemException) {
                details += "\n请确认没有其他 Nina 正在使用该文件，并检查安装目录的写入权限。";
            }
            details += recovery;
            logFailure(log, details, failure);
            if (ownerExited) {
                try {
                    restart(installed, args[5], true);
                    return;
                } catch (IOException | RuntimeException restartFailure) {
                    failure.addSuppressed(restartFailure);
                }
            }
            showError(log, details, failure);
            return;
        }
        discard(work);
        try {
            restart(installed, args[5], false);
        } catch (Exception failure) {
            showError(log, "Nina 已更新。自动重启失败，可以双击原来的 Nina 图标或 JAR 重新打开。", failure);
        }
    }

    static void install(Path installed, Path work, String digest) throws IOException {
        checkPaths(installed, work);
        Path staged = work.resolve(PACKAGE_NAME);
        if (!Files.isRegularFile(staged, NOFOLLOW_LINKS) || !sha256(staged).equals(digest)) {
            throw new IOException("更新包的 SHA-256 校验失败。");
        }
        for (int retry = 0; ; retry++) {
            try {
                Files.move(staged, installed, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AtomicMoveNotSupportedException unsupported) {
                throw new IOException("当前安装位置不支持安全替换。", unsupported);
            } catch (FileSystemException busy) {
                if (retry == 16 || busy instanceof NoSuchFileException) {
                    throw busy;
                }
                try {
                    Thread.sleep(250);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("等待文件释放时被中断。", interrupted);
                }
            }
        }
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

    static List<String> restartCommand(Path installed, String originalCommand) {
        Path parent = installed.getParent();
        Path executable = parent.resolveSibling("Nina.exe");
        if (installed.endsWith(PACKAGE_NAME) && parent.endsWith("app")
                && executable.equals(Path.of(originalCommand)) && Files.isRegularFile(executable, NOFOLLOW_LINKS)) {
            return List.of(executable.toString());
        }
        return List.of(javaCommand(), "-jar", installed.toString());
    }

    private static void restart(Path installed, String originalCommand, boolean recovering) throws IOException {
        var command = new ArrayList<>(restartCommand(installed, originalCommand));
        if (recovering) {
            command.add(RECOVERY_ARGUMENT);
        }
        new ProcessBuilder(command).directory(installed.getParent().toFile())
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }

    static void discard(Path work) {
        try (var files = Files.walk(work)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (IOException ignored) {
        }
    }

    private static boolean verified(Path staged, String digest) {
        try {
            return Files.isRegularFile(staged, NOFOLLOW_LINKS) && sha256(staged).equals(digest);
        } catch (IOException ignored) {
            return false;
        }
    }

    static void logFailure(Path log, String status, Throwable failure) {
        var trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace));
        try {
            Files.createDirectories(log.getParent());
            Files.writeString(log, status + "\n" + trace);
        } catch (IOException ignored) {
        }
    }

    private static void showError(Path log, String status, Exception failure) {
        logFailure(log, status, failure);
        UIManager.put("OptionPane.okButtonText", "确定");
        String reason = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        var detail = new JTextArea(status + "\n" + reason, 5, 44);
        detail.setEditable(false);
        detail.setLineWrap(true);
        detail.setWrapStyleWord(true);
        detail.setOpaque(false);
        JOptionPane.showMessageDialog(null, detail, "Nina 更新", JOptionPane.ERROR_MESSAGE);
    }
}
