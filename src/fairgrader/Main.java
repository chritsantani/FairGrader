package fairgrader;

import fairgrader.ui.MainFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Application entry point for FairGrader.
 * Applies the native system look and feel and launches the Swing desktop UI.
 */
public final class Main {

    private Main() {
    }

    /**
     * Starts the FairGrader GUI on the Swing Event Dispatch Thread.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default Swing styling if native look and feel is unavailable
        }

        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
