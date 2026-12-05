import java.awt.Color;
import java.awt.Component;
import java.awt.Window;
import java.util.function.Consumer;

import javax.swing.JColorChooser;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * SPELER-20261205-1 (P0, 'tile indicator kleur kiezen crasht de client'): the colour picker of the 78 plugins.
 * JColorChooser.showDialog is MODAL: it blocks the Swing event thread (all game input) until the dialog closes, and a modal
 * dialog that ends up behind the game window looks like a frozen client. This picker is non-modal, stays on top of the
 * client, and never lets an exception escape into the event thread: a failure only logs and keeps the old colour.
 */
final class RspsColorPicker {
    private RspsColorPicker() {
    }

    /** Opens the picker next to {@code parent}; {@code onPick} runs on the Swing thread with the chosen colour (not on cancel). */
    static void pick(final Component parent, final String title, final Color start, final Consumer<Color> onPick) {
        Runnable open = () -> {
            try {
                final JColorChooser chooser = new JColorChooser(start != null ? start : Color.WHITE);
                final JDialog[] holder = new JDialog[1];
                holder[0] = JColorChooser.createDialog(parent, title, false, chooser, e -> {
                    try {
                        onPick.accept(chooser.getColor());
                    } catch (Throwable t) {
                        System.err.println("[colorpicker] apply failed: " + t);
                    }
                }, null);
                JDialog dialog = holder[0];
                // T4 05-12 22:54: JColorChooser's OK/Cancel only HIDE the dialog; every pick left one hidden window behind.
                dialog.addComponentListener(new java.awt.event.ComponentAdapter() {
                    @Override
                    public void componentHidden(java.awt.event.ComponentEvent e) {
                        dialog.dispose();
                    }
                });
                dialog.setAlwaysOnTop(true);
                Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
                dialog.setLocationRelativeTo(owner != null ? owner : parent);
                dialog.setVisible(true);
                dialog.toFront();
            } catch (Throwable t) {
                System.err.println("[colorpicker] open failed: " + t);
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            open.run();
        } else {
            SwingUtilities.invokeLater(open);
        }
    }
}
