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
    private boolean gameRunning;
    private PendingUpdate pendingUpdate;

    NinaLauncher(NinaUpdates updates) {
        this.updates = updates;
    }

    public static void main(String[] args) {
        System.setProperty("java.net.useSystemProxies", System.getProperty("java.net.useSystemProxies", "true"));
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
        var view = new NinaLauncherView(installation.versions(), installation.localName(System.getProperty("user.name")));
        String currentVersion = installation.versions().nina();
        Path updateLog = installation.root().resolve("last-update.log");
        var updateTimer = new Timer(UPDATE_INTERVAL_MILLIS,
                event -> checkUpdate(window, view, currentVersion, updateLog, false));
        view.updates.addActionListener(event -> checkUpdate(window, view, currentVersion, updateLog, true));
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
            view.setLaunching(true);
            view.status.setText("正在准备游戏…");

            new SwingWorker<Integer, String>() {
                @Override
                protected Integer doInBackground() throws Exception {
                    return runtime.launch(playerName, this::publish).waitFor();
                }

                @Override
                protected void process(List<String> updates) {
                    view.status.setText(updates.getLast());
                }

                @Override
                protected void done() {
                    gameRunning = false;
                    view.setLaunching(false);
                    try {
                        view.status.setText(get() == 0 ? "游戏已退出。" : "游戏未能启动。详情见 last-launch.log。");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        view.status.setText("启动已中断。");
                    } catch (ExecutionException failed) {
                        view.status.setText("启动未完成，可以重试。");
                        JOptionPane.showMessageDialog(window, failed.getCause().getMessage(),
                                "无法启动游戏", JOptionPane.ERROR_MESSAGE);
                    }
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
        new SwingWorker<Optional<NinaUpdates.Release>, Void>() {
            @Override
            protected Optional<NinaUpdates.Release> doInBackground() throws Exception {
                return interactive ? updates.check(installedVersion) : updates.checkAutomatically(installedVersion);
            }

            @Override
            protected void done() {
                if (!window.isDisplayable()) {
                    return;
                }
                try {
                    var available = get();
                    if (available.isEmpty()) {
                        setUpdatePhase(view, UpdatePhase.IDLE);
                        if (showCheckResult) {
                            view.showUpdateStatus("已是最新版本。");
                        }
                        return;
                    }
                    downloadUpdate(window, view, available.get(), log);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    setUpdatePhase(view, UpdatePhase.IDLE);
                    if (showCheckResult) {
                        view.showUpdateStatus("检查更新已中断。");
                    }
                } catch (ExecutionException failed) {
                    if (showCheckResult) {
                        showUpdateError(view, log, "检查更新失败，可以重试。", failed.getCause());
                    } else {
                        setUpdatePhase(view, UpdatePhase.IDLE);
                        NinaUpdateInstaller.logFailure(log, "自动检查更新失败。", failed.getCause());
                    }
                }
            }
        }.execute();
    }

    private void downloadUpdate(JFrame window, NinaLauncherView view, NinaUpdates.Release release, Path log) {
        setUpdatePhase(view, UpdatePhase.DOWNLOADING);
        view.showDownloadProgress(0, release.size());
        new SwingWorker<PendingUpdate, Long>() {
            @Override
            protected PendingUpdate doInBackground() throws Exception {
                var installed = NinaUpdates.runningJar();
                var work = updates.download(installed, release, bytes -> publish(bytes));
                return new PendingUpdate(installed, work, release);
            }

            @Override
            protected void process(List<Long> progress) {
                view.showDownloadProgress(progress.getLast(), release.size());
            }

            @Override
            protected void done() {
                try {
                    var downloaded = get();
                    if (!window.isDisplayable()) {
                        NinaUpdateInstaller.discard(downloaded.work());
                        return;
                    }
                    pendingUpdate = downloaded;
                    if (gameRunning) {
                        setUpdatePhase(view, UpdatePhase.WAITING_FOR_GAME);
                        view.showUpdateStatus("更新已就绪，退出游戏后会自动应用。");
                    }
                    applyPendingUpdate(window, view, log);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    setUpdatePhase(view, UpdatePhase.IDLE);
                    view.showUpdateStatus("更新下载已中断。");
                } catch (ExecutionException failed) {
                    showUpdateError(view, log, "下载更新失败，点「检查更新」重试。", failed.getCause());
                }
            }
        }.execute();
    }

    private void applyPendingUpdate(JFrame window, NinaLauncherView view, Path log) {
        if (pendingUpdate == null || gameRunning || !window.isDisplayable()) {
            return;
        }
        var update = pendingUpdate;
        pendingUpdate = null;
        setUpdatePhase(view, UpdatePhase.APPLYING);
        view.play.setEnabled(false);
        view.showUpdateStatus("正在应用更新，Nina 会自动重启…");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                NinaUpdates.startInstaller(update.installed(), update.work(), update.release().sha256(),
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
                    showUpdateError(view, log, "应用更新已中断，可以重试。", interrupted);
                } catch (ExecutionException failed) {
                    view.play.setEnabled(true);
                    showUpdateError(view, log, "无法启动更新程序，可以重试。", failed.getCause());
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

    private void showUpdateError(NinaLauncherView view, Path log, String message, Throwable failure) {
        setUpdatePhase(view, UpdatePhase.IDLE);
        NinaUpdateInstaller.logFailure(log, message, failure);
        view.showUpdateStatus(failure instanceof NinaUpdates.NetworkFailure ? failure.getMessage() : message);
        view.updateStatus.setToolTipText(failure.getMessage());
    }

    private record PendingUpdate(Path installed, Path work, NinaUpdates.Release release) {
    }

    private enum UpdatePhase {
        IDLE("检查更新"),
        CHECKING("检查中…"),
        DOWNLOADING("下载中…"),
        WAITING_FOR_GAME("更新就绪"),
        APPLYING("应用中…");

        private final String buttonText;

        UpdatePhase(String buttonText) {
            this.buttonText = buttonText;
        }
    }
}
