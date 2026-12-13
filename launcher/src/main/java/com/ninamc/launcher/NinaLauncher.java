package com.ninamc.launcher;

import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

public final class NinaLauncher {
    private static final int UPDATE_INTERVAL_MILLIS = 60_000;
    private static final String CHECKING_UPDATE = "正在检查更新…";
    private final NinaUpdates updates;
    private UpdatePhase updatePhase = UpdatePhase.IDLE;
    private boolean showCheckResult;
    private GraphicsMode savedMode;
    private boolean gameRunning;
    private Process runningGame;
    private boolean stoppingGame;
    private PendingUpdate pendingUpdate;

    NinaLauncher(NinaUpdates updates) {
        this.updates = updates;
    }

    public static void main(String[] args) {
        System.setProperty("java.net.useSystemProxies", System.getProperty("java.net.useSystemProxies", "true"));
        if (List.of(args).equals(List.of("--install-shaders"))) {
            try {
                NinaShaders.install(NinaInstallation.current(), GraphicsMode.SHADERS);
                System.out.println("光影已安装。首次使用默认 Potato，进游戏后按 I 调整。");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                System.err.println("光影安装已中断，可以重试。");
                System.exit(1);
            } catch (IOException failure) {
                System.err.println(failure.getMessage());
                System.exit(1);
            }
            return;
        }
        SwingUtilities.invokeLater(() -> {
            UIManager.put("OptionPane.okButtonText", "确定");
            try {
                NinaInstallation installation = NinaInstallation.current();
                String system = GameRuntime.platform(System.getProperty("os.name"));
                GameRuntime runtime = new GameRuntime(installation, installation.gameFiles(system), system);
                new NinaLauncher(new NinaUpdates()).show(installation, runtime,
                        List.of(args).contains(NinaUpdateInstaller.RECOVERY_ARGUMENT));
            } catch (IOException | RuntimeException failure) {
                JOptionPane.showMessageDialog(null, failure.getMessage(), "无法打开 Nina", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    void show(NinaInstallation installation, GameRuntime runtime, boolean recoveringUpdate) throws IOException {
        JFrame window = new JFrame("Nina");
        window.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        window.setMinimumSize(new Dimension(760, 490));
        savedMode = installation.graphicsMode();
        var view = new NinaLauncherView(installation.versions(),
                installation.localName(System.getProperty("user.name")), savedMode);
        String currentVersion = installation.versions().nina();
        Path updateLog = installation.root().resolve("last-update.log");
        var updateTimer = new Timer(UPDATE_INTERVAL_MILLIS,
                event -> checkUpdate(window, view, currentVersion, updateLog, false));
        view.updates.addActionListener(event -> checkUpdate(window, view, currentVersion, updateLog, true));
        view.stopGame.addActionListener(event -> stopGame(window, view));
        view.graphicsMode.addActionListener(event -> {
            var selected = (GraphicsMode) view.graphicsMode.getSelectedItem();
            if (selected == savedMode) {
                return;
            }
            try {
                installation.saveGraphicsMode(selected);
                savedMode = selected;
            } catch (IOException failure) {
                view.graphicsMode.setSelectedItem(savedMode);
                JOptionPane.showMessageDialog(window, failure.getMessage(), "无法保存画面模式", JOptionPane.ERROR_MESSAGE);
            }
        });
        view.saves.addActionListener(event -> {
            try {
                Files.createDirectories(installation.saves());
                Desktop.getDesktop().open(installation.saves().toFile());
            } catch (IOException | RuntimeException failure) {
                JOptionPane.showMessageDialog(window, failure.getMessage(), "无法打开存档目录", JOptionPane.ERROR_MESSAGE);
            }
        });
        window.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (view.play.isEnabled()) {
                    window.dispose();
                } else {
                    window.setState(JFrame.ICONIFIED);
                }
            }

            @Override
            public void windowClosed(WindowEvent event) {
                updateTimer.stop();
                if (pendingUpdate != null) {
                    NinaUpdateInstaller.discard(pendingUpdate.work());
                    pendingUpdate = null;
                }
            }
        });
        view.play.addActionListener(event -> {
            String playerName = view.player.getText().strip();
            try {
                installation.saveName(playerName);
            } catch (IOException failure) {
                JOptionPane.showMessageDialog(window, failure.getMessage(), "无法保存玩家名", JOptionPane.ERROR_MESSAGE);
                return;
            }
            gameRunning = true;
            var mode = (GraphicsMode) view.graphicsMode.getSelectedItem();
            view.setLaunching(true);
            view.status.setText("正在准备游戏…");

            new SwingWorker<Integer, String>() {
                @Override
                protected Integer doInBackground() throws Exception {
                    Process process = runtime.launch(playerName, mode, this::publish);
                    SwingUtilities.invokeLater(() -> {
                        runningGame = process;
                        view.stopGame.setVisible(process.isAlive());
                    });
                    return process.waitFor();
                }

                @Override
                protected void process(List<String> updates) {
                    view.status.setText(updates.getLast());
                }

                @Override
                protected void done() {
                    gameRunning = false;
                    runningGame = null;
                    view.stopGame.setVisible(false);
                    view.stopGame.setEnabled(true);
                    view.setLaunching(false);
                    try {
                        int exitCode = get();
                        if (stoppingGame) {
                            view.status.setText("游戏已结束。黑屏时请选择「兼容 · 原版渲染」重试。");
                        } else {
                            view.status.setText(exitCode == 0 ? "游戏已退出。" : "游戏未能启动。详情见 last-launch.log。");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        view.status.setText("启动已中断。");
                    } catch (ExecutionException failed) {
                        view.status.setText("启动未完成，可以重试。");
                        JOptionPane.showMessageDialog(window, failed.getCause().getMessage(),
                                "无法启动游戏", JOptionPane.ERROR_MESSAGE);
                    }
                    stoppingGame = false;
                    applyPendingUpdate(window, view, updateLog);
                }
            }.execute();
        });

        window.setContentPane(view);
        window.getRootPane().setDefaultButton(view.play);
        window.pack();
        window.setLocationRelativeTo(null);
        window.setVisible(true);
        if (recoveringUpdate) {
            view.showUpdateStatus("上次更新未完成，可以继续游玩或重试。");
            try (var log = Files.newBufferedReader(updateLog)) {
                view.updateStatus.setToolTipText(log.readLine());
            } catch (IOException ignored) {
            }
        } else {
            updateTimer.start();
            checkUpdate(window, view, currentVersion, updateLog, false);
        }
    }

    private void stopGame(JFrame window, NinaLauncherView view) {
        Process process = runningGame;
        if (process == null || !process.isAlive() || stoppingGame) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(window, "要结束 Minecraft 吗？未保存的游戏进度可能丢失。",
                "结束游戏", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.OK_OPTION || runningGame != process || !process.isAlive()) {
            return;
        }
        stoppingGame = true;
        view.stopGame.setEnabled(false);
        view.status.setText("正在结束游戏…");
        process.destroy();
        process.onExit().completeOnTimeout(process, 5, TimeUnit.SECONDS).thenAccept(game -> {
            if (game.isAlive()) {
                game.destroyForcibly();
            }
        });
    }

    private void checkUpdate(JFrame window, NinaLauncherView view, String installedVersion, Path log, boolean interactive) {
        if (!window.isDisplayable()) {
            return;
        }
        if (updatePhase != UpdatePhase.IDLE) {
            if (interactive && updatePhase == UpdatePhase.CHECKING) {
                showCheckResult = true;
                view.showUpdateStatus(CHECKING_UPDATE);
            }
            return;
        }
        showCheckResult = interactive;
        setUpdatePhase(view, UpdatePhase.CHECKING);
        if (interactive) {
            view.showUpdateStatus(CHECKING_UPDATE);
        }
        String newestLocalVersion = pendingUpdate == null ? installedVersion : pendingUpdate.release().version();
        new SwingWorker<Optional<NinaUpdates.Release>, Void>() {
            @Override
            protected Optional<NinaUpdates.Release> doInBackground() throws Exception {
                return interactive ? updates.check(newestLocalVersion) : updates.checkAutomatically(newestLocalVersion);
            }

            @Override
            protected void done() {
                if (!window.isDisplayable()) {
                    return;
                }
                try {
                    var available = get();
                    if (available.isEmpty()) {
                        finishUpdateStep(window, view, log, showCheckResult ? "已是最新版本。" : null);
                        return;
                    }
                    downloadUpdate(window, view, available.get(), log);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    finishUpdateStep(window, view, log, showCheckResult ? "检查更新已中断。" : null);
                } catch (ExecutionException failed) {
                    if (showCheckResult) {
                        showUpdateError(window, view, log, "检查更新失败，可以重试。", failed.getCause());
                    } else {
                        NinaUpdateInstaller.logFailure(log, "自动检查更新失败。", failed.getCause());
                        finishUpdateStep(window, view, log, null);
                    }
                }
            }
        }.execute();
    }

    private void downloadUpdate(JFrame window, NinaLauncherView view, NinaUpdates.Release release, Path log) {
        setUpdatePhase(view, UpdatePhase.DOWNLOADING);
        view.showDownloadProgress(0, release.full().size());
        new SwingWorker<PendingUpdate, DownloadProgress>() {
            @Override
            protected PendingUpdate doInBackground() throws Exception {
                var installed = NinaUpdates.runningJar();
                var work = updates.download(installed, release, (bytes, total) -> publish(new DownloadProgress(bytes, total)));
                return new PendingUpdate(installed, work, release);
            }

            @Override
            protected void process(List<DownloadProgress> progress) {
                var current = progress.getLast();
                view.showDownloadProgress(current.bytes(), current.total());
            }

            @Override
            protected void done() {
                try {
                    var downloaded = get();
                    if (!window.isDisplayable()) {
                        NinaUpdateInstaller.discard(downloaded.work());
                        return;
                    }
                    if (pendingUpdate != null) {
                        NinaUpdateInstaller.discard(pendingUpdate.work());
                    }
                    pendingUpdate = downloaded;
                    finishUpdateStep(window, view, log, null);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    finishUpdateStep(window, view, log, "更新下载已中断。");
                } catch (ExecutionException failed) {
                    showUpdateError(window, view, log, "下载更新失败，点「检查更新」重试。", failed.getCause());
                }
            }
        }.execute();
    }

    private void finishUpdateStep(JFrame window, NinaLauncherView view, Path log, String status) {
        setUpdatePhase(view, UpdatePhase.IDLE);
        if (pendingUpdate != null && gameRunning) {
            view.showUpdateStatus("v" + pendingUpdate.release().version() + " 更新已就绪，退出游戏后会自动应用。");
        } else if (status != null) {
            view.showUpdateStatus(status);
        }
        applyPendingUpdate(window, view, log);
    }

    private void applyPendingUpdate(JFrame window, NinaLauncherView view, Path log) {
        if (pendingUpdate == null || gameRunning || updatePhase != UpdatePhase.IDLE || !window.isDisplayable()) {
            return;
        }
        var update = pendingUpdate;
        pendingUpdate = null;
        setUpdatePhase(view, UpdatePhase.APPLYING);
        view.play.setEnabled(false);
        view.graphicsMode.setEnabled(false);
        view.showUpdateStatus("正在应用更新，Nina 会自动重启…");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                NinaUpdates.startInstaller(update.installed(), update.work(), update.release().full().sha256(),
                        ProcessHandle.current().pid(), log);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    window.dispose();
                    System.exit(0);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    view.play.setEnabled(true);
                    view.graphicsMode.setEnabled(true);
                    showUpdateError(window, view, log, "应用更新已中断，可以重试。", interrupted);
                } catch (ExecutionException failed) {
                    view.play.setEnabled(true);
                    view.graphicsMode.setEnabled(true);
                    showUpdateError(window, view, log, "无法启动更新程序，可以重试。", failed.getCause());
                }
            }
        }.execute();
    }

    private void setUpdatePhase(NinaLauncherView view, UpdatePhase phase) {
        updatePhase = phase;
        view.updates.setText(phase.buttonText);
        if (phase != UpdatePhase.DOWNLOADING) {
            view.hideDownloadProgress();
        }
    }

    private void showUpdateError(JFrame window, NinaLauncherView view, Path log, String message, Throwable failure) {
        NinaUpdateInstaller.logFailure(log, message, failure);
        finishUpdateStep(window, view, log, failure instanceof NinaUpdates.NetworkFailure ? failure.getMessage() : message);
        if (updatePhase == UpdatePhase.IDLE) {
            view.updateStatus.setToolTipText(failure.getMessage());
        }
    }

    private record DownloadProgress(long bytes, long total) {
    }

    private record PendingUpdate(Path installed, Path work, NinaUpdates.Release release) {
    }

    private enum UpdatePhase {
        IDLE("检查更新"),
        CHECKING("检查中…"),
        DOWNLOADING("下载中…"),
        APPLYING("应用中…");

        private final String buttonText;

        UpdatePhase(String buttonText) {
            this.buttonText = buttonText;
        }
    }
}
