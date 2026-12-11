import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatNativeWindowBorder;
import rsps.runelite.ColorScheme;
import rsps.runelite.RuneLiteLAF;

import java.awt.Frame;
import java.awt.Image;
import java.util.List;
import javax.swing.JComponent;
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
            made[0] = frame;
        };
        if (SwingUtilities.isEventDispatchThread()) {
            build.run();
        } else {
            SwingUtilities.invokeAndWait(build);
        }
        return made[0];
    }

    /** RuneLite ClientUI.applyCustomChromeBorder: a 4 px dark border, none while maximized. */
    static void applyBorder(JFrame frame) {
        ((JComponent) frame.getContentPane()).setBorder((frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH
            ? null
            : new MatteBorder(4, 4, 4, 4, ColorScheme.DARKER_GRAY_COLOR));
    }
}
