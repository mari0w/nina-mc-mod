package com.ninamc.launcher;

import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

public final class NinaLauncher {
    private NinaLauncher() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UIManager.put("OptionPane.okButtonText", "确定");
            try {
                NinaInstallation installation = NinaInstallation.current();
                String system = GameRuntime.platform(System.getProperty("os.name"));
                GameRuntime runtime = new GameRuntime(installation, installation.gameFiles(system), system);
                new NinaLauncher().show(installation, runtime);
            } catch (IOException | RuntimeException failure) {
                JOptionPane.showMessageDialog(null, failure.getMessage(), "无法打开 Nina", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void show(NinaInstallation installation, GameRuntime runtime) throws IOException {
        JFrame window = new JFrame("Nina");
        window.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        window.setMinimumSize(new Dimension(760, 490));
        var view = new NinaLauncherView(installation.versions(), installation.localName(System.getProperty("user.name")));
        view.updates.addActionListener(event -> checkUpdate(window, view, installation.versions().nina()));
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
        });
        view.play.addActionListener(event -> {
            String playerName = view.player.getText().strip();
            try {
                installation.saveName(playerName);
            } catch (IOException failure) {
                JOptionPane.showMessageDialog(window, failure.getMessage(), "无法保存玩家名", JOptionPane.ERROR_MESSAGE);
                return;
            }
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
                }
            }.execute();
        });

        window.setContentPane(view);
        window.getRootPane().setDefaultButton(view.play);
        window.pack();
        window.setLocationRelativeTo(null);
        window.setVisible(true);
    }

    private void checkUpdate(JFrame window, NinaLauncherView view, String installedVersion) {
        NinaUpdates updates = new NinaUpdates();
        view.setUpdating(true);
        view.status.setText("正在检查更新…");
        new SwingWorker<Optional<NinaUpdates.Release>, Void>() {
            @Override
            protected Optional<NinaUpdates.Release> doInBackground() throws Exception {
                return updates.check(installedVersion);
            }

            @Override
            protected void done() {
                try {
                    var available = get();
                    if (available.isEmpty()) {
                        view.setUpdating(false);
                        view.status.setText("暂未发现新版本。");
                        return;
                    }
                    var release = available.get();
                    view.status.setText("发现 Nina " + release.version() + "。");
                    String[] options = {"更新并重启", "稍后"};
                    int choice = JOptionPane.showOptionDialog(window,
                        "发现 Nina " + release.version() + "。更新会下载新版启动器和内置模组。",
                        "Nina 更新", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                        null, options, options[0]);
                    if (choice == 0) {
                        installUpdate(window, view, updates, release);
                    } else {
                        view.setUpdating(false);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    view.setUpdating(false);
                    view.status.setText("检查更新已中断。");
                } catch (ExecutionException failed) {
                    showUpdateError(window, view, failed.getCause());
                }
            }
        }.execute();
    }

    private void installUpdate(JFrame window, NinaLauncherView view, NinaUpdates updates, NinaUpdates.Release release) {
        view.status.setText("正在下载并校验 Nina " + release.version() + "…");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                var installed = NinaUpdates.runningJar();
                var work = updates.download(installed, release);
                NinaUpdates.startInstaller(installed, work, release.sha256(), ProcessHandle.current().pid());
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
                    view.setUpdating(false);
                    view.status.setText("更新已中断。");
                } catch (ExecutionException failed) {
                    showUpdateError(window, view, failed.getCause());
                }
            }
        }.execute();
    }

    private static void showUpdateError(JFrame window, NinaLauncherView view, Throwable failure) {
        view.setUpdating(false);
        view.status.setText("更新未完成，可以重试。");
        JOptionPane.showMessageDialog(window, failure.getMessage(), "Nina 更新", JOptionPane.ERROR_MESSAGE);
    }
}
