package com.ninamc.launcher;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.LinearGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import javax.swing.plaf.basic.BasicProgressBarUI;
import javax.swing.plaf.basic.BasicTextFieldUI;

final class NinaLauncherView extends JPanel {
    private static final Color BACKGROUND = new Color(0x101D20);
    private static final Color FOOTER = new Color(0x132326);
    private static final Color TEXT = new Color(0xF4F8ED);
    private static final Color SECONDARY = new Color(0xB0C3BF);
    private static final Color OUTLINE = new Color(0x3D5658);
    private static final Color MINT = new Color(0xC7EF9E);
    private static final Color INK = new Color(0x172717);
    private static final Color TRANSPARENT = new Color(0, 0, 0, 0);
    private static final int FORM_WIDTH = 314;

    private final BufferedImage landscape;
    final JTextField player;
    final JLabel status;
    final JLabel updateStatus;
    final JButton play;
    final JButton saves;
    final JButton updates;
    final JButton stopGame;
    final JComboBox<GraphicsMode> graphicsMode;
    private final JProgressBar downloadProgress = new JProgressBar();

    NinaLauncherView(NinaInstallation.Versions versions, String localName, GraphicsMode mode) throws IOException {
        try (var file = getClass().getResourceAsStream("/art/valley.jpg")) {
            if (file == null) {
                throw new IOException("缺少 Nina 启动页背景。");
            }
            landscape = ImageIO.read(file);
        }
        setLayout(new BorderLayout());
        setBackground(BACKGROUND);
        setPreferredSize(new Dimension(1040, 594));

        var families = Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        String uiFamily = families.contains("PingFang SC") ? "PingFang SC"
                : families.contains("Microsoft YaHei UI") ? "Microsoft YaHei UI" : Font.DIALOG;
        Font ui = new Font(uiFamily, Font.PLAIN, 14);
        String titleFamily = families.contains("Avenir Next") ? "Avenir Next"
                : families.contains("Segoe UI") ? "Segoe UI" : Font.DIALOG;
        Font titleFont = new Font(titleFamily, Font.BOLD, 86).deriveFont(Map.of(TextAttribute.TRACKING, -0.045f));

        JLabel title = label("Nina", titleFont, TEXT);
        JLabel version = label("Minecraft Java " + versions.minecraft(), ui.deriveFont(Font.BOLD, 16f), SECONDARY);
        JLabel playerLabel = label("本地玩家名", ui.deriveFont(Font.BOLD, 13f), TEXT);
        player = new PlayerField(localName, ui.deriveFont(16f));
        playerLabel.setLabelFor(player);
        play = new ActionButton("开始游戏", Symbol.PLAY, ui.deriveFont(Font.BOLD, 16f), true);
        status = label("首次启动会下载缺少的游戏文件", ui.deriveFont(12f), SECONDARY);
        updateStatus = label("", ui.deriveFont(12f), TEXT);
        updateStatus.setBorder(BorderFactory.createEmptyBorder(10, 0, 6, 0));
        updateStatus.setVisible(false);
        saves = new ActionButton("打开存档目录", Symbol.FOLDER, ui.deriveFont(13f), false);
        updates = new ActionButton("检查更新", null, ui.deriveFont(13f), false);
        stopGame = new ActionButton("结束游戏", null, ui.deriveFont(13f), false);
        stopGame.setVisible(false);
        UIManager.put("ComboBox.disabledBackground", FOOTER);
        UIManager.put("ComboBox.disabledForeground", SECONDARY);
        graphicsMode = new JComboBox<>(GraphicsMode.values());
        graphicsMode.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                var arrow = new ActionButton("▾", null, ui.deriveFont(15f), false);
                squareButton = false;
                arrow.setPreferredSize(new Dimension(27, 24));
                arrow.setBorder(BorderFactory.createEmptyBorder());
                arrow.setFocusable(false);
                return arrow;
            }
        });
        graphicsMode.setSelectedItem(mode);
        graphicsMode.setBackground(FOOTER);
        graphicsMode.setForeground(TEXT);
        graphicsMode.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(OUTLINE), BorderFactory.createEmptyBorder(0, 8, 0, 0)));
        graphicsMode.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        graphicsMode.setFont(ui.deriveFont(13f));
        graphicsMode.getAccessibleContext().setAccessibleName("画面模式");
        graphicsMode.setToolTipText("流畅模式保留 Sodium 并关闭光影，遇到黑屏可选兼容模式");

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(title);
        form.add(version);
        form.add(Box.createVerticalStrut(32));
        form.add(playerLabel);
        form.add(Box.createVerticalStrut(9));
        form.add(player);
        form.add(Box.createVerticalStrut(16));
        form.add(play);
        form.add(Box.createVerticalStrut(12));
        form.add(status);
        form.add(updateStatus);
        downloadProgress.setUI(new BasicProgressBarUI() {
            @Override
            protected void paintDeterminate(Graphics graphics, JComponent component) {
                var g = antialiased(graphics);
                int width = component.getWidth();
                int height = component.getHeight();
                g.setColor(OUTLINE);
                g.fillRoundRect(0, 0, width, height, height, height);
                g.setColor(MINT);
                g.fillRoundRect(0, 0, width * downloadProgress.getValue() / 100, height, height, height);
                g.dispose();
            }
        });
        downloadProgress.setAlignmentX(Component.LEFT_ALIGNMENT);
        downloadProgress.setOpaque(false);
        downloadProgress.setBorderPainted(false);
        downloadProgress.setPreferredSize(new Dimension(FORM_WIDTH, 7));
        downloadProgress.setMaximumSize(downloadProgress.getPreferredSize());
        downloadProgress.setVisible(false);
        form.add(downloadProgress);

        JPanel body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(22, 58, 24, 28));
        var placement = new GridBagConstraints();
        placement.weightx = 1;
        placement.anchor = GridBagConstraints.WEST;
        body.add(form, placement);
        add(body, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBackground(FOOTER);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x2C4142)),
                BorderFactory.createEmptyBorder(11, 58, 11, 48)));
        footer.add(label("Nina " + versions.nina() + "   ·   Fabric " + versions.fabricLoader(),
                ui.deriveFont(12f), SECONDARY), BorderLayout.LINE_START);
        var actions = Box.createHorizontalBox();
        actions.add(updates);
        actions.add(Box.createHorizontalStrut(6));
        actions.add(graphicsMode);
        actions.add(Box.createHorizontalStrut(6));
        actions.add(saves);
        actions.add(Box.createHorizontalStrut(6));
        actions.add(stopGame);
        footer.add(actions, BorderLayout.LINE_END);
        add(footer, BorderLayout.SOUTH);
    }

    private static JLabel label(String text, Font font, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font);
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    void setLaunching(boolean launching) {
        play.setEnabled(!launching);
        player.setEnabled(!launching);
        graphicsMode.setEnabled(!launching);
        play.setText(launching ? "正在启动…" : "开始游戏");
    }

    void hideDownloadProgress() {
        downloadProgress.setVisible(false);
    }

    void showDownloadProgress(long downloaded, long total) {
        int percent = (int) (downloaded * 100 / total);
        downloadProgress.setValue(percent);
        downloadProgress.setVisible(true);
        showUpdateStatus(downloaded == total ? "下载完成，正在校验更新包…"
                : "正在下载更新 " + sizeText(downloaded) + " / " + sizeText(total) + "  ·  " + percent + "%");
    }

    private static String sizeText(long bytes) {
        return String.format(Locale.ROOT, "%.2f MB", bytes / 1_000_000.0);
    }

    void showUpdateStatus(String message) {
        updateStatus.setText(message);
        updateStatus.setToolTipText(null);
        updateStatus.setVisible(true);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        int width = getWidth();
        int height = getHeight();
        int artLeft = (int) (width * 0.26);
        double ratio = Math.max((double) (width - artLeft) / landscape.getWidth(),
                (double) height / landscape.getHeight());
        int artWidth = (int) Math.ceil(ratio * landscape.getWidth());
        int artHeight = (int) Math.ceil(ratio * landscape.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.clipRect(artLeft, 0, width - artLeft, height);
        g.drawImage(landscape, width - artWidth, (height - artHeight) / 2, artWidth, artHeight, null);
        g.setPaint(new LinearGradientPaint(artLeft, 0, Math.max(artLeft + 1, width * 0.62f), 0,
                new float[]{0f, 0.34f, 0.7f, 1f},
                new Color[]{BACKGROUND, new Color(16, 29, 32, 242), new Color(16, 29, 32, 118), TRANSPARENT}));
        g.fillRect(artLeft, 0, width - artLeft, height);
        g.dispose();
    }

    private static Graphics2D antialiased(Graphics graphics) {
        var g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return g;
    }

    private static final class PlayerField extends JTextField {
        PlayerField(String text, Font font) {
            super(text);
            setUI(new BasicTextFieldUI());
            setFont(font);
            setOpaque(false);
            setForeground(TEXT);
            setCaretColor(TEXT);
            setSelectionColor(new Color(0x456B58));
            setSelectedTextColor(TEXT);
            setDisabledTextColor(SECONDARY);
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            Dimension size = new Dimension(FORM_WIDTH, 47);
            setPreferredSize(size);
            setMaximumSize(size);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            var g = antialiased(graphics);
            g.setColor(new Color(0x203235));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            g.setColor(isFocusOwner() ? MINT : OUTLINE);
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class ActionButton extends JButton {
        private final boolean primary;

        ActionButton(String text, Icon icon, Font font, boolean primary) {
            super(text, icon);
            this.primary = primary;
            setUI(new BasicButtonUI() {
                @Override
                protected void paintText(Graphics graphics, AbstractButton button, Rectangle bounds, String value) {
                    if (button.isEnabled()) {
                        super.paintText(graphics, button, bounds, value);
                        return;
                    }
                    graphics.setColor(button.getForeground());
                    BasicGraphicsUtils.drawStringUnderlineCharAt(button, (Graphics2D) graphics, value,
                            button.getDisplayedMnemonicIndex(), bounds.x, bounds.y + graphics.getFontMetrics().getAscent());
                }
            });
            setFont(font);
            setForeground(primary ? INK : TEXT);
            setBackground(primary ? MINT : FOOTER);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setIconTextGap(9);
            setBorder(BorderFactory.createEmptyBorder(9, 13, 9, 13));
            if (primary) {
                Dimension size = new Dimension(FORM_WIDTH, 53);
                setPreferredSize(size);
                setMaximumSize(size);
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            var g = antialiased(graphics);
            if (primary) {
                Color fill = !isEnabled() ? new Color(0x8FB37B)
                        : getModel().isPressed() ? new Color(0xA7DA85)
                        : getModel().isRollover() ? new Color(0xD9F8B9) : MINT;
                g.setColor(fill);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            } else if (getModel().isRollover() || isFocusOwner()) {
                g.setColor(new Color(0x263C3E));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            }
            if (isFocusOwner()) {
                g.setColor(primary ? INK : MINT);
                g.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, 10, 10);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private enum Symbol implements Icon {
        PLAY, FOLDER;

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            var g = antialiased(graphics);
            g.translate(x, y);
            g.setColor(component.getForeground());
            var path = new Path2D.Float();
            if (this == PLAY) {
                path.moveTo(5, 2.5);
                path.lineTo(14, 8);
                path.lineTo(5, 13.5);
                path.closePath();
                g.fill(path);
            } else {
                path.moveTo(1.5, 12.5);
                path.lineTo(1.5, 3.5);
                path.lineTo(6, 3.5);
                path.lineTo(8, 5.5);
                path.lineTo(14.5, 5.5);
                path.lineTo(14.5, 12.5);
                path.closePath();
                g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(path);
            }
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    }
}
