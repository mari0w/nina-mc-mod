import java.awt.AWTEvent;
import java.awt.Toolkit;
import java.awt.event.WindowEvent;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JOptionPane;

public final class LaunchProbe {
    public static void premain(String unused) {
        Path result = Path.of(System.getenv("NINA_LAUNCH_PROBE_RESULT"));
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (event instanceof WindowEvent opened && opened.getID() == WindowEvent.WINDOW_OPENED) {
                String report = switch (opened.getWindow()) {
                    case JFrame frame -> frame.getTitle().equals("Nina")
                        ? "Nina\n" + System.getProperty("java.home") + "\n" + ProcessHandle.current().pid()
                        : "Frame: " + frame.getTitle();
                    case JDialog dialog -> "Dialog: " + dialog.getTitle()
                        + (dialog.getContentPane() instanceof JOptionPane pane ? ": " + pane.getMessage() : "");
                    default -> null;
                };
                if (report != null) {
                    try {
                        Files.writeString(result, report);
                    } catch (java.io.IOException failure) {
                        throw new UncheckedIOException(failure);
                    }
                }
            }
        }, AWTEvent.WINDOW_EVENT_MASK);
    }
}
