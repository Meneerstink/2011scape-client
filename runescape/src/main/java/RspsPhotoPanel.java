import rsps.runelite.ColorScheme;
import rsps.runelite.FontManager;
import javax.swing.*;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * FOTOBOTS 13/14: Photo Studio as its own window (owner 05-12: 'het is nu klein en moet een apart tooltje zijn').
 * Every button sends `hud photo <action>`; the server answers `photoroster|` + one `photobot|` per bot + one `photopreset|`
 * per gear preset, and the window redraws. Large buttons, the bots side by side in two columns, optional 'keep on top'.
 */
final class RspsPhotoPanel {
    private static final String[] OVERHEADS = {
        "Overhead: off",
        "Protect from Melee", "Protect from Missiles", "Protect from Magic", "Smite", "Retribution",
        "Deflect Melee", "Deflect Missiles", "Deflect Magic", "Soul Split", "Wrath (curses)",
        "Dampen Melee", "Dampen Ranged", "Dampen Magic", "Purge", "Wrath (ruinous)",
    };
    private static final String[] SLOTS = {
        "Head", "Cape", "Neck", "Weapon", "Body", "Shield", "Legs", "Hands", "Feet", "Ring", "Ammo",
    };
    private static final Color ORANGE = new Color(255, 152, 31);
    private static final Color YELLOW = new Color(255, 200, 0);
    private static final int ROW = 30;

    private static final class Row {
        final int index, hp, max, eat;
        final String name, weapon;
        Row(String[] f) {
            index = Integer.parseInt(f[0]);
            name = f[1];
            hp = Integer.parseInt(f[2]);
            max = Integer.parseInt(f[3]);
            eat = Integer.parseInt(f[4]);
            weapon = f.length > 5 ? f[5] : "";
            if (index <= 0 || index >= 2048) throw new IllegalArgumentException("bad index");
        }
    }

    private static volatile List<Row> rows = new ArrayList<Row>();
    private static volatile String[] presets = new String[0];
    private static volatile boolean dirty;
    private static JFrame frame;   // EDT only
    private static JPanel scene, cards;
    private static JLabel title;

    /** Game thread: `photoroster|` starts a new list. */
    static void handleRoster(String rest) {
        rows = new ArrayList<Row>();
        presets = new String[0];
        changed();
    }

    static void handleBot(String rest) {
        try {
            Row row = new Row(rest.split(":", -1));
            List<Row> next = new ArrayList<Row>(rows);
            if (next.size() >= 7) return;
            next.add(row);
            rows = next;
        } catch (RuntimeException e) {
            return;
        }
        changed();
    }

    static void handlePreset(String rest) {
        if (rest.isEmpty() || presets.length >= 40) return;
        String[] next = java.util.Arrays.copyOf(presets, presets.length + 1);
        next[presets.length] = rest;
        presets = next;
        changed();
    }

    /** One redraw for a burst of messages (roster + 7 bots + presets arrive in the same cycle). */
    private static void changed() {
        if (dirty) return;
        dirty = true;
        SwingUtilities.invokeLater(() -> {
            dirty = false;
            if (frame != null) {
                rebuild();
                testShot();
            }
        });
    }

    /** Test clients only (-Drsps.testHook): the window paints itself to logs/photostudio.png, as evidence for the scenario. */
    private static void testShot() {
        if (System.getProperty("rsps.testHook") == null || frame == null) return;
        SwingUtilities.invokeLater(() -> {
            if (frame == null) return;
            JComponent root = (JComponent) frame.getContentPane();
            root.validate();
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
                Math.max(1, root.getWidth()), Math.max(1, root.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = img.createGraphics();
            root.printAll(g);
            g.dispose();
            try {
                java.io.File dir = new java.io.File("logs");
                dir.mkdirs();
                javax.imageio.ImageIO.write(img, "png", new java.io.File(dir, "photostudio.png"));
            } catch (java.io.IOException ignored) {
            }
        });
    }

    /** Old sidebar route: nothing to release, the window lives on its own. */
    static void release() {
    }

    /** Logout or studio gone: close the window (any thread). */
    static void closeWindow() {
        SwingUtilities.invokeLater(() -> {
            if (frame != null) {
                frame.dispose();
                frame = null;
            }
        });
    }

    /** Opens (or brings back) the Photo Studio window. EDT. */
    static void openWindow() {
        if (!RspsHud.photoStudioAvailable()) return;
        if (frame != null) {
            frame.setState(JFrame.NORMAL);
            frame.toFront();
            send("roster");
            return;
        }
        frame = new JFrame("78 Photo Studio");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                frame = null;
            }
        });
        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setBackground(ColorScheme.DARK_GRAY_COLOR);
        root.setBorder(new EmptyBorder(10, 10, 10, 10));

        title = new JLabel("Photo Studio");
        title.setFont(FontManager.getRunescapeBoldFont().deriveFont(18f));
        title.setForeground(ORANGE);
        JCheckBox onTop = new JCheckBox("Keep on top");
        onTop.setFont(FontManager.getRunescapeFont());
        onTop.setForeground(Color.WHITE);
        onTop.setBackground(ColorScheme.DARK_GRAY_COLOR);
        onTop.setFocusPainted(false);
        onTop.addActionListener(e -> frame.setAlwaysOnTop(onTop.isSelected()));
        JPanel head = new JPanel(new BorderLayout());
        head.setBackground(ColorScheme.DARK_GRAY_COLOR);
        head.add(title, BorderLayout.WEST);
        head.add(onTop, BorderLayout.EAST);

        scene = new JPanel(new GridLayout(2, 5, 6, 6));
        scene.setBackground(ColorScheme.DARK_GRAY_COLOR);
        scene.add(button("Spawn 1", "Spawn one photo bot next to you", () -> send("spawn 1")));
        scene.add(button("Spawn all 7", "Fill the scene up to seven bots", () -> send("spawn 7")));
        scene.add(button("Place all", "Click a tile in the game for each bot, one after the other", () -> send("placeall")));
        scene.add(button("Bring here", "Put every bot around you", () -> send("bring")));
        scene.add(button("Refresh", "Update HP and weapons", () -> send("roster")));
        scene.add(button("All face me", "Every bot stops and looks at you", () -> send("faceall")));
        scene.add(button("Stop all fights", "Every bot stops fighting", () -> send("stopall")));
        scene.add(new JLabel(""));
        scene.add(new JLabel(""));
        JButton clear = button("Remove all", "Remove every photo bot", () -> {
            int ok = JOptionPane.showConfirmDialog(frame, "Remove all photo bots?", "Photo Studio", JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) send("clear");
        });
        clear.setForeground(new Color(255, 110, 110));
        scene.add(clear);

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setBackground(ColorScheme.DARK_GRAY_COLOR);
        top.add(head, BorderLayout.NORTH);
        top.add(scene, BorderLayout.CENTER);

        cards = new JPanel(new GridLayout(0, 2, 8, 8));
        cards.setBackground(ColorScheme.DARK_GRAY_COLOR);
        JPanel cardsWrap = new JPanel(new BorderLayout());
        cardsWrap.setBackground(ColorScheme.DARK_GRAY_COLOR);
        cardsWrap.add(cards, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(cardsWrap);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);

        root.add(top, BorderLayout.NORTH);
        root.add(scroll, BorderLayout.CENTER);
        frame.setContentPane(root);
        frame.setSize(820, 720);
        frame.setMinimumSize(new Dimension(560, 420));
        frame.setLocationByPlatform(true);
        rebuild();
        frame.setVisible(true);
        send("roster");
    }

    private static void send(String action) {
        if (RspsHud.photoStudioAvailable()) RspsHud.command("hud photo " + action);
    }

    private static JButton button(String text, String tip, Runnable action) {
        JButton b = RspsScriptTools.button(text);
        b.setFont(FontManager.getRunescapeFont());
        b.setToolTipText(tip);
        b.setPreferredSize(new Dimension(90, ROW));
        b.setMinimumSize(new Dimension(0, ROW));
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, ROW));
        b.addActionListener(e -> action.run());
        return b;
    }

    private static JComboBox<String> combo(String[] values) {
        JComboBox<String> c = RspsScriptTools.combo(values);
        c.setFont(FontManager.getRunescapeFont());
        c.setPreferredSize(new Dimension(90, ROW));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, ROW));
        c.setMaximumRowCount(16);
        return c;
    }

    private static JLabel label(String text, Font font, Color color) {
        JLabel l = RspsScriptTools.label(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    private static JPanel grid(int cols, Component... parts) {
        JPanel p = new JPanel(new GridLayout(0, cols, 4, 4));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (Component c : parts) p.add(c);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }

    private static void rebuild() {
        List<Row> current = rows;
        title.setText("Photo Studio   " + current.size() + "/7 bots");
        cards.removeAll();
        for (Row r : current) cards.add(card(r));
        if (current.isEmpty()) {
            cards.add(label("No bots yet: press Spawn 1 or Spawn all 7.", FontManager.getRunescapeFont(), Color.WHITE));
        }
        cards.revalidate();
        cards.repaint();
    }

    private static JPanel card(Row r) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        card.setBorder(new CompoundBorder(new LineBorder(new Color(70, 70, 70)), new EmptyBorder(8, 8, 8, 8)));
        String bot = "bot " + r.index + " ";

        card.add(label(r.name, FontManager.getRunescapeBoldFont().deriveFont(16f), YELLOW));
        card.add(label("HP " + r.hp + "/" + r.max, FontManager.getRunescapeFont(), Color.WHITE));
        card.add(label(r.weapon, FontManager.getRunescapeFont(), new Color(200, 200, 200)));
        card.add(Box.createVerticalStrut(6));
        card.add(grid(3,
            button("Place", "Then click a tile in the game", () -> send(bot + "place")),
            button("Face me", "Stop and look at you", () -> send(bot + "face")),
            button("Stop", "Stop fighting", () -> send(bot + "stop")),
            button("Attack...", "Choose a target in the game", () -> send(bot + "attack")),
            button("Copy my gear", "Wear exactly what you wear", () -> send(bot + "copy")),
            button("Remove", "Remove this bot", () -> send(bot + "remove"))));
        card.add(Box.createVerticalStrut(6));

        String[] presetNames = presets;
        String[] presetItems = new String[presetNames.length + 1];
        presetItems[0] = "Gear preset...";
        System.arraycopy(presetNames, 0, presetItems, 1, presetNames.length);
        JComboBox<String> preset = combo(presetItems);
        preset.addActionListener(e -> {
            int i = preset.getSelectedIndex();
            if (i > 0) send(bot + "preset " + (i - 1));
        });
        JComboBox<String> overhead = combo(OVERHEADS);
        overhead.addActionListener(e -> {
            int i = overhead.getSelectedIndex();
            if (i == 0) send(bot + "overhead -1 -1");
            else send(bot + "overhead " + ((i - 1) / 5) + " " + ((i - 1) % 5));
        });
        card.add(grid(2, preset, overhead));
        card.add(Box.createVerticalStrut(4));

        String[] slotItems = new String[SLOTS.length + 1];
        slotItems[0] = "Slot...";
        System.arraycopy(SLOTS, 0, slotItems, 1, SLOTS.length);
        JComboBox<String> slot = combo(slotItems);
        JButton find = button("Find item", "Type an item name in the game for this slot", () -> {
            int i = slot.getSelectedIndex();
            if (i > 0) send(bot + "search " + (i - 1));
        });
        JButton off = button("Take off", "Empty this slot", () -> {
            int i = slot.getSelectedIndex();
            if (i > 0) send(bot + "unequip " + (i - 1));
        });
        card.add(grid(3, slot, find, off));
        card.add(Box.createVerticalStrut(4));

        JTextField eat = RspsScriptTools.field();
        eat.setFont(FontManager.getRunescapeFont());
        eat.setText(String.valueOf(r.eat));
        JButton setEat = button("Set", "Eats a shark below this HP (0 = never)", () -> {
            try {
                send(bot + "eat " + Integer.parseInt(eat.getText().trim()));
            } catch (NumberFormatException ignored) {
            }
        });
        card.add(grid(3, label("Eat below HP", FontManager.getRunescapeFont(), Color.WHITE), eat, setEat));
        return card;
    }
}
