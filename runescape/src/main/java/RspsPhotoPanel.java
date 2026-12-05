import rsps.runelite.ColorScheme;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * FOTOBOTS punt 13 (owner 05-12: 'het paneel met echte knoppen is belangrijk'): Photo Studio as a sidebar panel with real
 * buttons. Every button sends `hud photo <action>`; the server answers with `photoroster|rows|presets` and the panel redraws.
 */
final class RspsPhotoPanel extends JPanel {
    private static final String[] OVERHEADS = {
        "Overhead: off",
        "Protect from Melee", "Protect from Missiles", "Protect from Magic", "Smite", "Retribution",
        "Deflect Melee", "Deflect Missiles", "Deflect Magic", "Soul Split", "Wrath (curses)",
        "Dampen Melee", "Dampen Ranged", "Dampen Magic", "Purge", "Wrath (ruinous)",
    };
    private static final String[] SLOTS = {
        "Head", "Cape", "Neck", "Weapon", "Body", "Shield", "Legs", "Hands", "Feet", "Ring", "Ammo",
    };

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
    private static volatile Runnable listener;

    /** Game thread: `photoroster|` starts a new list; then `photobot|idx:name:hp:max:eat:weapon` and `photopreset|name`, one each. */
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

    private static void changed() {
        Runnable l = listener;
        if (l != null) SwingUtilities.invokeLater(l);
    }

    static void release() {
        listener = null;
    }

    private final Runnable back;
    private final JPanel body = new JPanel();

    RspsPhotoPanel(Runnable back) {
        this.back = back;
        setLayout(new BorderLayout());
        setBackground(ColorScheme.DARK_GRAY_COLOR);
        setBorder(new EmptyBorder(6, 6, 6, 6));
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBackground(ColorScheme.DARK_GRAY_COLOR);
        add(body, BorderLayout.NORTH);
        listener = this::rebuild;
        rebuild();
        send("roster");
    }

    private static void send(String action) {
        if (RspsHud.photoStudioAvailable()) RspsHud.command("hud photo " + action);
    }

    private static JButton button(String text, String tip, Runnable action) {
        JButton b = RspsScriptTools.button(text);
        b.setToolTipText(tip);
        b.addActionListener(e -> action.run());
        return b;
    }

    private static JPanel grid(int cols, Component... parts) {
        JPanel p = new JPanel(new GridLayout(0, cols, 3, 3));
        p.setBackground(ColorScheme.DARK_GRAY_COLOR);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (Component c : parts) p.add(c);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }

    private void gap(int h) {
        body.add(Box.createVerticalStrut(h));
    }

    private void rebuild() {
        if (listener == null) return;
        body.removeAll();
        List<Row> current = rows;

        JLabel title = RspsScriptTools.label("Photo Studio  (" + current.size() + "/7 bots)");
        title.setForeground(new Color(255, 152, 31));
        body.add(grid(2, title, button("Back", "Back to the plugin list", back)));
        gap(6);
        body.add(RspsScriptTools.label("Scene"));
        body.add(grid(2,
            button("Spawn 1", "Spawn one photo bot next to you", () -> send("spawn 1")),
            button("Spawn all 7", "Fill the scene up to seven bots", () -> send("spawn 7")),
            button("Place all", "Click a tile in the game for each bot, one after the other", () -> send("placeall")),
            button("Bring here", "Put every bot around you", () -> send("bring")),
            button("All face me", "Every bot stops and looks at you", () -> send("faceall")),
            button("Stop all fights", "Every bot stops fighting", () -> send("stopall"))));
        gap(3);
        body.add(grid(2,
            button("Refresh", "Update HP and gear in this list", () -> send("roster")),
            button("Remove all", "Remove every photo bot", () -> {
                int ok = JOptionPane.showConfirmDialog(this, "Remove all photo bots?", "Photo Studio", JOptionPane.YES_NO_OPTION);
                if (ok == JOptionPane.YES_OPTION) send("clear");
            })));

        for (Row r : current) {
            gap(8);
            JPanel card = new JPanel();
            card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
            card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
            card.setBorder(new EmptyBorder(4, 4, 4, 4));
            card.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel name = RspsScriptTools.label(r.name + "   HP " + r.hp + "/" + r.max);
            name.setForeground(new Color(255, 200, 0));
            card.add(name);
            card.add(RspsScriptTools.label("Weapon: " + r.weapon));
            String bot = "bot " + r.index + " ";
            card.add(grid(3,
                button("Place", "Then click a tile in the game", () -> send(bot + "place")),
                button("Face me", "Stop and look at you", () -> send(bot + "face")),
                button("Stop", "Stop fighting", () -> send(bot + "stop")),
                button("Attack...", "Choose a target in the game", () -> send(bot + "attack")),
                button("Copy gear", "Wear exactly what you wear", () -> send(bot + "copy")),
                button("Remove", "Remove this bot", () -> send(bot + "remove"))));

            String[] presetNames = presets;
            String[] presetItems = new String[presetNames.length + 1];
            presetItems[0] = "Gear preset...";
            System.arraycopy(presetNames, 0, presetItems, 1, presetNames.length);
            JComboBox<String> preset = RspsScriptTools.combo(presetItems);
            preset.addActionListener(e -> {
                int i = preset.getSelectedIndex();
                if (i > 0) send(bot + "preset " + (i - 1));
            });
            card.add(preset);

            String[] slotItems = new String[SLOTS.length + 1];
            slotItems[0] = "Change one slot...";
            System.arraycopy(SLOTS, 0, slotItems, 1, SLOTS.length);
            JComboBox<String> slot = RspsScriptTools.combo(slotItems);
            JButton find = button("Find item", "Type a name in the game for this slot", () -> {
                int i = slot.getSelectedIndex();
                if (i > 0) send(bot + "search " + (i - 1));
            });
            JButton off = button("Take off", "Empty this slot", () -> {
                int i = slot.getSelectedIndex();
                if (i > 0) send(bot + "unequip " + (i - 1));
            });
            card.add(slot);
            card.add(grid(2, find, off));

            JComboBox<String> overhead = RspsScriptTools.combo(OVERHEADS);
            overhead.addActionListener(e -> {
                int i = overhead.getSelectedIndex();
                if (i == 0) send(bot + "overhead -1 -1");
                else send(bot + "overhead " + ((i - 1) / 5) + " " + ((i - 1) % 5));
            });
            card.add(overhead);

            JTextField eat = RspsScriptTools.field();
            eat.setText(String.valueOf(r.eat));
            JButton setEat = button("Set", "Eats a shark below this HP (0 = never)", () -> {
                try {
                    send(bot + "eat " + Integer.parseInt(eat.getText().trim()));
                } catch (NumberFormatException ignored) {
                }
            });
            card.add(grid(3, RspsScriptTools.label("Eat below"), eat, setEat));
            card.setMaximumSize(new Dimension(Integer.MAX_VALUE, card.getPreferredSize().height));
            body.add(card);
        }
        if (current.isEmpty()) {
            gap(8);
            body.add(RspsScriptTools.label("No bots yet: press Spawn."));
        }
        body.revalidate();
        body.repaint();
    }
}
