import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatNativeWindowBorder;
import rsps.runelite.ColorScheme;
import rsps.runelite.RuneLiteLAF;

import com.jagex.game.runetek6.client.GameShell;

import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuBar;
import javax.swing.JPanel;
import javax.swing.JFrame;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.border.MatteBorder;

/**
 * CLIENT-VENSTER-OSRS (eigenaar 11-12 'mijn client moet precies als osrs' / 'precies t zelfde formaat hoogte zelfde gebruik als osrs
 * runelite'): the client window as RuneLite builds it with its default "Enable custom window chrome" (net.runelite.client.ui.ClientUI,
 * reference\runelite\stretched\ClientUI.java:545-631): a Swing frame in RuneLite's look and feel, FlatLaf's own thin dark title bar
 * (native window border where FlatLaf supports it, else FlatLaf-painted decorations), no AWT menu bar, and a 4 px DARKER_GRAY border
 * around the content while the window is not maximized (applyCustomChromeBorder). Before this the client was a plain AWT frame with
 * the Windows title bar and a "Graphics" menu bar (its one item, the graphics-profile restore, is now on the Stretched Mode page).
 */
public final class RspsWindow {

    private RspsWindow() {
    }

    /** Creates the frame on the event thread; the caller adds the game applet and the sidebar as before. */
    public static Frame create(final String title, final List<Image> icons) throws Exception {
        final JFrame[] made = new JFrame[1];
        Runnable build = () -> {
            try {
                RuneLiteLAF.setup();
            } catch (RuntimeException noLaf) {
                // Swing's own look: the window still works, with the system title bar
            }
            JFrame frame = new JFrame(title);
            frame.setIconImages(icons);
            // AWT Frame default: the CloseWindowListener decides (logout prompt); JFrame would hide the window by itself.
            frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            JRootPane rp = frame.getRootPane();
            if (FlatNativeWindowBorder.isSupported()) {
                rp.putClientProperty(FlatClientProperties.USE_WINDOW_DECORATIONS, true);
            } else {
                frame.setUndecorated(true);
                rp.setWindowDecorationStyle(JRootPane.FRAME);
            }
            frame.addWindowStateListener(event -> applyBorder(frame));
            applyBorder(frame);
            frame.setJMenuBar(titleToolbar());
            made[0] = frame;
        };
        if (SwingUtilities.isEventDispatchThread()) {
            build.run();
        } else {
            SwingUtilities.invokeAndWait(build);
        }
        return made[0];
    }

    /**
     * RuneLite's title toolbar (ClientUI: a JMenuBar with glue + ClientToolbarPanel, embedded by FlatLaf in the title bar; the
     * buttons are 23x23 with a 16x16 icon, no decorations, 4 px apart): the screenshot button and the sidebar button, RuneLite's own
     * icons (screenshot.png, open_rs.png - flipped while the sidebar shows). RuneLite's Discord / account buttons are its own
     * services and stay out.
     */
    private static JMenuBar titleToolbar() {
        JMenuBar bar = new JMenuBar();
        bar.setBorder(BorderFactory.createEmptyBorder());
        bar.add(Box.createGlue());
        JPanel toolbar = new JPanel(new GridLayout(1, 0, 4, 0));
        toolbar.setOpaque(false);
        toolbar.add(button(icon("titlebar-screenshot.png", false), "Screenshot", RspsWindow::screenshot));
        final BufferedImage open = icon("titlebar-sidebar.png", false);
        final BufferedImage close = icon("titlebar-sidebar.png", true);
        final JButton[] sidebar = new JButton[1];
        sidebar[0] = button(close, "Close sidebar", () -> {
            RspsSidebar.toggleShown();
            boolean shown = RspsSidebar.shown();
            sidebar[0].setIcon(new ImageIcon(shown ? close : open));
            sidebar[0].setToolTipText(shown ? "Close sidebar" : "Open sidebar");
        });
        toolbar.add(sidebar[0]);
        // ClientToolbarPanel.revalidateMaxSize: the menu bar's box layout would stretch the grid over the whole title bar.
        toolbar.setMaximumSize(toolbar.getPreferredSize());
        bar.add(toolbar);
        return bar;
    }

    private static JButton button(BufferedImage image, String tooltip, Runnable action) {
        JButton b = new JButton(image == null ? null : new ImageIcon(image));
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setFocusable(false);
        b.setToolTipText(tooltip);
        b.setPreferredSize(new Dimension(23, 23));
        b.addActionListener(e -> action.run());
        return b;
    }

    /** A title-bar icon at RuneLite's 16x16 (ImageUtil.resizeImage), mirrored for the sidebar button's "close" state. */
    private static BufferedImage icon(String name, boolean mirror) {
        try (InputStream in = RspsWindow.class.getResourceAsStream("/rsps/runelite/" + name)) {
            if (in == null) {
                return null;
            }
            BufferedImage src = ImageIO.read(in);
            BufferedImage out = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            if (mirror) {
                g.drawImage(src, 16, 0, -16, 16, null);
            } else {
                g.drawImage(src, 0, 0, 16, 16, null);
            }
            g.dispose();
            return out;
        } catch (IOException e) {
            return null;
        }
    }

    /** RuneLite's screenshot button: the game view as a PNG in the client's screenshots folder, with a chat line saying where. */
    private static void screenshot() {
        java.awt.Canvas canvas = GameShell.canvas;
        if (canvas != null && canvas.isShowing()) {
            RspsBugShot.requestGameScreenshot();
        }
    }

    static void saveScreenshot(BufferedImage image) {
        String message = "Screenshot failed.";
        try {
            if (image != null) {
                String prefs = System.getProperty("rsps.preferencesDir");
                File dir = new File(prefs != null ? new File(prefs) : new File(System.getProperty("user.home"), ".rsps78"), "screenshots");
                java.nio.file.Files.createDirectories(dir.toPath());
                File out = new File(dir, new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date()) + ".png");
                if (ImageIO.write(image, "png", out)) {
                    message = "A screenshot was saved to: " + out.getAbsolutePath();
                }
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[78] screenshot: " + e);
        }
        final String result = message;
        SwingUtilities.invokeLater(() -> chat(result));
    }

    private static void chat(String message) {
        RspsHud.lastNotification = message;
        try {
            ChatHistory.add(0, 0, "", "", "", message);
        } catch (RuntimeException noChat) {
            // Not in game.
        }
    }

    /** RuneLite ClientUI.applyCustomChromeBorder: a 4 px dark border, none while maximized. */
    static void applyBorder(JFrame frame) {
        ((JComponent) frame.getContentPane()).setBorder((frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH
            ? null
            : new MatteBorder(4, 4, 4, 4, ColorScheme.DARKER_GRAY_COLOR));
    }
}
