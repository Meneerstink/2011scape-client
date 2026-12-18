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
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * FOTOBOTS 13/14: Photo Studio as its own window (owner 05-12: 'het is nu klein en moet een apart tooltje zijn').
 * Every button sends `hud photo <action>`; the server answers `photoroster|<despawn>` + one `photobot|` per bot, one
 * `photogear|` per worn item and one `photopreset|` per gear preset, and the window redraws.
 * 05-12 (owner, second round): god mode / real deaths, fight to the death, skull colour + keys on the head, a pet or familiar
 * behind a bot, poison / venom / Vengeance / overhead text, click-a-monster attack, every equipment slot as its own button,
 * and 5 saved scenes.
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
    private static final String[] SKULLS = {"off", "bronze", "white", "green", "blue", "red"};
    private static final String[] SKULL_LABELS = {"Skull: own", "Skull: bronze", "Skull: white", "Skull: green", "Skull: blue", "Skull: red"};
    private static final String[] KEY_LABELS = {"Keys: 0", "Keys: 1", "Keys: 2", "Keys: 3", "Keys: 4", "Keys: 5"};
    private static final int SAVE_SLOTS = 5;
    /** FOTOSTUDIO-DMM-DRUKTE: 22 bots, five gear tiers in cheap / mid / high gear (server: PhotoCrowd). */
    private static final int MAX_BOTS = 22;
    private static final String[] TIER_KEYS = {"mix", "pure", "20", "void", "70", "max"};
    private static final String[] TIER_LABELS = {"Tier: mix (like DMM)", "1 def pure", "20 def", "42 def void", "70 def", "Maxed"};
    private static final String[] BUDGET_KEYS = {"mix", "cheap", "mid", "high"};
    private static final String[] BUDGET_LABELS = {"Gear: mix", "Cheap gear", "Mid gear", "High gear"};
    private static final int[] COUNTS = {1, 3, 5, 10, 22};
    private static final Color ORANGE = new Color(255, 152, 31);
    private static final Color GREEN = new Color(110, 220, 110);
    private static final Color RED = new Color(255, 110, 110);
    private static final int ROW = 30;

    private static final class Row {
        final int index, hp, max, eat, keys;
        final boolean god;
        final String name, weapon, skull, follower, tier;
        final int combat;
        Row(String[] f) {
            index = Integer.parseInt(f[0]);
            name = f[1];
            hp = Integer.parseInt(f[2]);
            max = Integer.parseInt(f[3]);
            eat = Integer.parseInt(f[4]);
            weapon = f.length > 5 ? f[5] : "";
            god = f.length > 6 && "1".equals(f[6]);
            skull = f.length > 7 ? f[7] : "off";
            keys = f.length > 8 ? parse(f[8]) : 0;
            follower = f.length > 9 ? f[9] : "";
            tier = f.length > 10 ? f[10].trim() : "";
            combat = f.length > 11 ? parse(f[11]) : 0;
            if (index <= 0 || index >= 2048) throw new IllegalArgumentException("bad index");
        }
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static volatile List<Row> rows = new ArrayList<Row>();
    private static volatile Map<Integer, String[]> gear = new HashMap<Integer, String[]>();
    private static volatile String[] presets = new String[0];
    private static volatile boolean despawnOnDeath = true;
    private static volatile boolean autoFight;
    private static volatile boolean roam;
    private static JCheckBox autoFightBox;
    private static JCheckBox roamBox;
    private static volatile boolean dirty;
    private static JFrame frame;   // EDT only
    private static JList<Row> bots;
    private static List<Row> listedBots;
    private static boolean updatingBots;
    private static BotDetails details;
    private static JScrollPane detailScroll;
    private static JLabel botCount;
    private static JLabel selectedTitle;
    private static Row selectedBot;
    private static JPanel speech;
    private static JTextField speechText;
    private static JCheckBox deaths;

    /** Game thread: `photoroster|<1|0>` starts a new list (1 = a bot that dies leaves the scene). */
    static void handleRoster(String rest) {
        rows = new ArrayList<Row>();
        gear = new HashMap<Integer, String[]>();
        presets = new String[0];
        String[] f = rest.trim().split(":", -1);
        despawnOnDeath = !"0".equals(f[0]);
        autoFight = f.length > 1 && "1".equals(f[1]);
        roam = f.length > 2 && "1".equals(f[2]);
        changed();
    }

    static void handleBot(String rest) {
        try {
            Row row = new Row(rest.split(":", -1));
            List<Row> next = new ArrayList<Row>(rows);
            if (next.size() >= MAX_BOTS) return;
            next.add(row);
            rows = next;
        } catch (RuntimeException e) {
            return;
        }
        changed();
    }

    /** `photogear|index:slot:item name` - one worn item. */
    static void handleGear(String rest) {
        String[] f = rest.split(":", 3);
        if (f.length < 3) return;
        int index = parse(f[0]);
        int slot = parse(f[1]);
        if (index <= 0 || slot < 0 || slot >= SLOTS.length) return;
        Map<Integer, String[]> next = new HashMap<Integer, String[]>(gear);
        String[] worn = next.get(index);
        worn = worn == null ? new String[SLOTS.length] : worn.clone();
        worn[slot] = f[2];
        next.put(index, worn);
        gear = next;
        changed();
    }

    static void handlePreset(String rest) {
        if (rest.isEmpty() || presets.length >= 40) return;
        String[] next = java.util.Arrays.copyOf(presets, presets.length + 1);
        next[presets.length] = rest;
        presets = next;
        changed();
    }

    /** One redraw for a burst of messages (roster + bots + gear + presets arrive in the same cycle). */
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

        JLabel title = new JLabel("Photo Studio");
        title.setFont(FontManager.getRunescapeBoldFont().deriveFont(18f));
        title.setForeground(ORANGE);
        JCheckBox onTop = check("Keep on top");
        onTop.setToolTipText("Keep the Photo Studio visible above the game window");
        onTop.addActionListener(e -> frame.setAlwaysOnTop(onTop.isSelected()));
        JPanel head = new JPanel(new BorderLayout());
        head.setBackground(ColorScheme.DARK_GRAY_COLOR);
        head.add(title, BorderLayout.WEST);
        head.add(onTop, BorderLayout.EAST);

        JButton clear = button("Remove all", "Remove every photo bot", () -> {
            int ok = JOptionPane.showConfirmDialog(frame, "Remove all photo bots?", "Photo Studio", JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) send("clear");
        });
        clear.setForeground(RED);
        deaths = check("Dead bots disappear");
        deaths.setToolTipText("On: a bot that dies plays its death animation and leaves. Off: it stands up again with full HP.");
        deaths.setSelected(despawnOnDeath);
        deaths.addActionListener(e -> send("deaths " + (deaths.isSelected() ? "on" : "off")));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        head.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(head);
        top.add(section("DMM crowd (busy world)"));
        JComboBox<String> tierPick = combo(TIER_LABELS);
        tierPick.setToolTipText("Gear tier of new bots: 1 def pure, 20 def, 42 def void, 70 def or maxed (mix = like a busy DMM world)");
        tierPick.getAccessibleContext().setAccessibleName("Tier");
        JComboBox<String> budgetPick = combo(BUDGET_LABELS);
        budgetPick.setToolTipText("Cheap, mid or high gear for that tier (mix = mostly cheap, some high)");
        budgetPick.getAccessibleContext().setAccessibleName("Gear budget");
        String[] countLabels = new String[COUNTS.length];
        for (int i = 0; i < COUNTS.length; i++) countLabels[i] = "Spawn " + COUNTS[i];
        JComboBox<String> countPick = combo(countLabels);
        countPick.setToolTipText("How many bots the Spawn button adds");
        countPick.getAccessibleContext().setAccessibleName("Count");
        top.add(grid(4, tierPick, budgetPick, countPick,
            button("Spawn", "Spawn the chosen number of bots in the chosen tier and gear", () -> send("spawn "
                + COUNTS[countPick.getSelectedIndex()] + " " + TIER_KEYS[tierPick.getSelectedIndex()] + " " + BUDGET_KEYS[budgetPick.getSelectedIndex()]))));
        top.add(Box.createVerticalStrut(4));
        JButton busy = button("Busy DMM world", "Fill up to 22 mixed bots around you: random tiers and skulls, auto attack and walking on", () -> send("crowd"));
        busy.setForeground(ORANGE);
        autoFightBox = check("Auto attack monsters");
        autoFightBox.setToolTipText("Idle bots pick a random monster nearby and attack it by themselves");
        autoFightBox.addActionListener(e -> send("autofight " + (autoFightBox.isSelected() ? "on" : "off")));
        roamBox = check("Walk around");
        roamBox.setToolTipText("Idle bots stroll around their spot");
        roamBox.addActionListener(e -> send("roam " + (roamBox.isSelected() ? "on" : "off")));
        top.add(grid(4, busy, autoFightBox, roamBox,
            button("Regear all", "Give every bot new gear in the chosen tier and gear budget", () -> send("regearall "
                + TIER_KEYS[tierPick.getSelectedIndex()] + " " + BUDGET_KEYS[budgetPick.getSelectedIndex()])),
            button("Random skulls", "Random DMM skulls on every bot (most none, a few red)", () -> send("skullsall random")),
            button("No skulls", "Every bot back to its own skull", () -> send("skullsall off"))));
        top.add(section("All bots"));
        top.add(grid(4,
            button("Place all", "Click a tile in the game for each bot, one after the other", () -> send("placeall")),
            button("Bring here", "Put every bot around you", () -> send("bring")),
            button("All face me", "Every bot stops and looks at you", () -> send("faceall")),
            button("Stop all fights", "Every bot stops fighting; auto attack and walking turn off", () -> send("stopall")),
            button("Fight to death", "No bot eats any more: fights end with a death", () -> send("eatall 0")),
            button("Eat at half HP", "Every bot eats a shark below half its Hitpoints again", () -> send("eatall -1")),
            button("All god mode", "No bot takes damage", () -> send("godall on")),
            button("All lose HP", "Every bot takes real damage again", () -> send("godall off")),
            deaths, clear));
        top.add(section("Scenes"));
        String[] sceneNames = new String[SAVE_SLOTS];
        for (int i = 0; i < SAVE_SLOTS; i++) sceneNames[i] = "Scene " + (i + 1);
        JComboBox<String> sceneSlot = combo(sceneNames);
        sceneSlot.setToolTipText("Choose one of five slots to save or load");
        sceneSlot.getAccessibleContext().setAccessibleName("Scene slot");
        top.add(grid(3, sceneSlot,
            button("Save scene", "Save the current bots and their settings to the selected slot",
                () -> send("save " + (sceneSlot.getSelectedIndex() + 1))),
            button("Load scene", "Replace the current bots with the scene from the selected slot",
                () -> send("load " + (sceneSlot.getSelectedIndex() + 1)))));

        details = new BotDetails();
        detailScroll = scroll(details);
        JPanel selected = new JPanel(new BorderLayout(0, 4));
        selected.setOpaque(false);
        selectedTitle = section("Selected bot");
        selected.add(selectedTitle, BorderLayout.NORTH);
        selected.add(detailScroll, BorderLayout.CENTER);
        selectedBot = null;
        speech = speechControls();
        selected.add(speech, BorderLayout.SOUTH);

        JPanel workspace = new JPanel(new BorderLayout(10, 0));
        workspace.setOpaque(false);
        workspace.add(botPicker(), BorderLayout.WEST);
        workspace.add(selected, BorderLayout.CENTER);

        root.add(top, BorderLayout.NORTH);
        root.add(workspace, BorderLayout.CENTER);
        frame.setContentPane(root);
        frame.setSize(980, 880);
        frame.setMinimumSize(new Dimension(600, 450));
        frame.setLocationByPlatform(true);
        rebuild();
        frame.setVisible(true);
        send("roster");
    }

    private static JScrollPane scroll(Component content) {
        JScrollPane scroll = new JScrollPane(content, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);
        return scroll;
    }

    private static final class BotDetails extends JPanel implements Scrollable {
        BotDetails() {
            super(new BorderLayout());
            setOpaque(false);
        }

        @Override public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return ROW;
        }

        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(ROW, visible.height - ROW);
        }

        @Override public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static JPanel botPicker() {
        JPanel picker = new JPanel(new BorderLayout(0, 4));
        picker.setOpaque(false);
        picker.setPreferredSize(new Dimension(260, 0));
        botCount = section("Bots");
        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setOpaque(false);
        header.add(botCount, BorderLayout.NORTH);
        header.add(grid(2,
            button("Spawn 1", "Spawn one photo bot next to you", () -> send("spawn 1")),
            button("Fill to 22", "Fill the scene up to 22 bots with the gear presets", () -> send("spawn " + MAX_BOTS))), BorderLayout.CENTER);
        picker.add(header, BorderLayout.NORTH);

        listedBots = new ArrayList<Row>();
        bots = new JList<Row>();
        bots.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        bots.setFont(FontManager.getRunescapeFont().deriveFont(14f));
        bots.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        bots.setFixedCellHeight(ROW);
        bots.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                Row row = (Row) value;
                String text = row.name + (row.combat > 0 ? "  (" + row.combat + ")" : "") + (row.tier.isEmpty() ? "" : "  " + row.tier);
                JLabel cell = (JLabel) super.getListCellRendererComponent(list, text, index, selected, focus);
                cell.setToolTipText(row.name + ": HP " + row.hp + "/" + row.max + (row.tier.isEmpty() ? "" : ", " + row.tier) + ", " + row.weapon);
                cell.putClientProperty("html.disable", Boolean.TRUE);
                cell.setBackground(selected ? ORANGE : ColorScheme.DARKER_GRAY_COLOR);
                cell.setForeground(selected ? Color.BLACK : Color.WHITE);
                return cell;
            }
        });
        bots.setToolTipText("Select the bot you want to control");
        bots.getAccessibleContext().setAccessibleName("Bots");
        bots.addListSelectionListener(e -> {
            if (!updatingBots && !e.getValueIsAdjusting()) {
                rebuildDetails(listedBots);
                detailScroll.getVerticalScrollBar().setValue(0);
                testShot();
            }
        });
        picker.add(scroll(bots), BorderLayout.CENTER);
        picker.add(button("Refresh bots", "Update HP, gear and everything else", () -> send("roster")), BorderLayout.SOUTH);
        return picker;
    }

    private static JPanel speechControls() {
        speechText = RspsScriptTools.field();
        speechText.setFont(FontManager.getRunescapeFont());
        speechText.setToolTipText("Type text to show above the selected bot");
        Runnable say = () -> {
            String text = speechText.getText().trim();
            if (selectedBot != null && !text.isEmpty()) {
                send("bot " + selectedBot.index + " say " + text.replace('|', ' ').trim());
                speechText.setText("");
            }
        };
        speechText.addActionListener(e -> say.run());
        JLabel caption = label("Speech", FontManager.getRunescapeFont(), Color.WHITE);
        caption.setLabelFor(speechText);
        JPanel input = new JPanel(new BorderLayout(4, 0));
        input.setOpaque(false);
        input.add(caption, BorderLayout.WEST);
        input.add(speechText, BorderLayout.CENTER);
        input.add(button("Say", "Show the typed text above the selected bot", say), BorderLayout.EAST);

        JPanel controls = new JPanel(new BorderLayout(4, 0));
        controls.setOpaque(false);
        controls.add(input, BorderLayout.CENTER);
        controls.add(button("Taste vengeance!", "Show 'Taste vengeance!' above the selected bot", () -> {
            if (selectedBot != null) send("bot " + selectedBot.index + " say Taste vengeance!");
        }), BorderLayout.EAST);
        return controls;
    }

    private static void send(String action) {
        if (RspsHud.photoStudioAvailable()) RspsHud.command("hud photo " + action);
    }

    private static JCheckBox check(String text) {
        JCheckBox c = new JCheckBox(text);
        c.setFont(FontManager.getRunescapeFont());
        c.setForeground(Color.WHITE);
        c.setBackground(ColorScheme.DARK_GRAY_COLOR);
        c.setFocusPainted(false);
        return c;
    }

    private static JButton button(String text, String tip, Runnable action) {
        JButton b = RspsScriptTools.button(text);
        b.setFont(FontManager.getRunescapeFont());
        b.setToolTipText(tip);
        b.setPreferredSize(new Dimension(Math.max(90, b.getUI().getPreferredSize(b).width), ROW));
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
        botCount.setText("Bots  " + current.size() + "/" + MAX_BOTS);
        deaths.setSelected(despawnOnDeath);
        autoFightBox.setSelected(autoFight);
        roamBox.setSelected(roam);
        boolean rosterChanged = !sameRoster(current);
        listedBots = current;
        if (rosterChanged) {
            Row selected = bots.getSelectedValue();
            int next = 0;
            for (int i = 0; i < current.size(); i++) {
                if (sameBot(selected, current.get(i))) next = i;
            }
            updatingBots = true;
            bots.setListData(current.toArray(new Row[0]));
            if (!current.isEmpty()) {
                bots.setSelectedIndex(next);
                bots.ensureIndexIsVisible(next);
            }
            updatingBots = false;
            if (!current.isEmpty() && !sameBot(selected, current.get(next))) {
                detailScroll.getVerticalScrollBar().setValue(0);
            }
        }
        rebuildDetails(current);
    }

    private static boolean sameRoster(List<Row> current) {
        if (listedBots.size() != current.size()) return false;
        for (int i = 0; i < current.size(); i++) {
            if (!sameBot(listedBots.get(i), current.get(i))) return false;
        }
        return true;
    }

    private static boolean sameBot(Row left, Row right) {
        return left != null && left.index == right.index && left.name.equals(right.name);
    }

    private static void rebuildDetails(List<Row> current) {
        details.removeAll();
        Row selected = bots.getSelectedValue();
        Row previous = selectedBot;
        selectedBot = null;
        for (Row row : current) {
            if (sameBot(selected, row)) {
                selectedBot = row;
                break;
            }
        }
        speech.setVisible(selectedBot != null);
        if (selectedBot == null) {
            selectedTitle.setText("Selected bot");
            details.add(label("Spawn a bot or load a scene to get started.", FontManager.getRunescapeFont(), Color.WHITE),
                BorderLayout.NORTH);
        } else {
            if (!sameBot(previous, selectedBot)) speechText.setText("");
            selectedTitle.setText("Selected bot: " + selectedBot.name);
            details.add(card(selectedBot), BorderLayout.NORTH);
        }
        details.revalidate();
        details.repaint();
    }

    private static JLabel section(String text) {
        JLabel l = label(text, FontManager.getRunescapeBoldFont(), ORANGE);
        l.setBorder(new EmptyBorder(6, 0, 2, 0));
        return l;
    }

    private static JPanel card(Row r) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        card.setBorder(new CompoundBorder(new LineBorder(new Color(70, 70, 70)), new EmptyBorder(8, 8, 8, 8)));
        String bot = "bot " + r.index + " ";

        String state = "HP " + r.hp + "/" + r.max + (r.god ? "   GOD MODE" : "")
            + (r.eat > 0 ? "   eats below " + r.eat : "   never eats");
        card.add(label(state, FontManager.getRunescapeFont(), r.god ? GREEN : Color.WHITE));
        String icons = "Skull: " + ("off".equals(r.skull) ? "own" : r.skull) + "   Keys: " + r.keys;
        card.add(label(icons, FontManager.getRunescapeFont(), Color.WHITE));
        if (!r.follower.isEmpty()) {
            JLabel follower = label("Follower: " + r.follower, FontManager.getRunescapeFont(), Color.WHITE);
            follower.setToolTipText(follower.getText());
            card.add(follower);
        }

        card.add(section("Actions"));
        card.add(grid(3,
            button("Place", "Then click a tile in the game", () -> send(bot + "place")),
            button("Face me", "Stop and look at you", () -> send(bot + "face")),
            button("Stop", "Stop fighting", () -> send(bot + "stop")),
            button("Attack (click)", "Then click a monster or another photo bot in the game", () -> send(bot + "target")),
            button("Attack list...", "Choose a target from a list in the game", () -> send(bot + "attack")),
            button("Remove", "Remove this bot", () -> send(bot + "remove"))));

        card.add(section("Fight"));
        JButton god = button(r.god ? "God mode: ON" : "God mode: off", "On: this bot takes no damage. Off: real damage, it can die",
            () -> send(bot + "god " + (r.god ? "off" : "on")));
        god.setForeground(r.god ? GREEN : Color.WHITE);
        JComboBox<String> overhead = combo(OVERHEADS);
        overhead.setToolTipText("Choose the prayer shown above this bot");
        overhead.addActionListener(e -> {
            int i = overhead.getSelectedIndex();
            if (i == 0) send(bot + "overhead -1 -1");
            else send(bot + "overhead " + ((i - 1) / 5) + " " + ((i - 1) % 5));
        });
        JTextField eat = RspsScriptTools.field();
        eat.setFont(FontManager.getRunescapeFont());
        eat.setText(String.valueOf(r.eat));
        eat.setToolTipText("Eats a shark below this HP (0 = never eats)");
        JButton setEat = button("Set eat", "Eats a shark below this HP (0 = never eats)", () -> send(bot + "eat " + parse(eat.getText())));
        card.add(grid(2, god, overhead));
        card.add(Box.createVerticalStrut(4));
        card.add(grid(3, label("Eat below HP", FontManager.getRunescapeFont(), Color.WHITE), eat, setEat));

        card.add(section("Effects"));
        card.add(grid(4,
            button("Poison", "Poison this bot (green hitsplats)", () -> send(bot + "poison")),
            button("Venom", "Envenom this bot", () -> send(bot + "venom")),
            button("Cure", "Remove poison and venom", () -> send(bot + "cure")),
            button("Vengeance", "Casts Vengeance: the next hit says 'Taste vengeance!'", () -> send(bot + "veng"))));
        card.add(section("Head icons and follower"));
        JComboBox<String> skull = combo(SKULL_LABELS);
        skull.setToolTipText("Choose the colour of the skull above this bot");
        int skullIndex = java.util.Arrays.asList(SKULLS).indexOf(r.skull);
        skull.setSelectedIndex(Math.max(0, skullIndex));
        skull.addActionListener(e -> send(bot + "skull " + SKULLS[skull.getSelectedIndex()]));
        JComboBox<String> keys = combo(KEY_LABELS);
        keys.setToolTipText("Choose how many keys are shown above this bot");
        keys.setSelectedIndex(Math.max(0, Math.min(5, r.keys)));
        keys.addActionListener(e -> send(bot + "keys " + keys.getSelectedIndex()));
        card.add(grid(2, skull, keys));
        card.add(Box.createVerticalStrut(4));
        card.add(grid(2,
            button("Pet / familiar...", "Choose a pet or Summoning familiar in the game; it walks behind this bot", () -> send(bot + "follower")),
            button("No follower", "Send the follower away", () -> send(bot + "nofollower"))));

        card.add(section("Tier and gear" + (r.tier.isEmpty() ? "" : ": " + r.tier + (r.combat > 0 ? " (combat " + r.combat + ")" : ""))));
        JComboBox<String> botTier = combo(TIER_LABELS);
        botTier.setToolTipText("Levels and gear tier for this bot");
        JComboBox<String> botBudget = combo(BUDGET_LABELS);
        botBudget.setToolTipText("Cheap, mid or high gear");
        card.add(grid(3, botTier, botBudget, button("Regear", "New levels and a random kit of this tier and budget",
            () -> send(bot + "tier " + TIER_KEYS[botTier.getSelectedIndex()] + " " + BUDGET_KEYS[botBudget.getSelectedIndex()]))));
        card.add(section("Equipment (click a slot to choose an item)"));
        String[] presetNames = presets;
        String[] presetItems = new String[presetNames.length + 1];
        presetItems[0] = "Gear preset...";
        System.arraycopy(presetNames, 0, presetItems, 1, presetNames.length);
        JComboBox<String> preset = combo(presetItems);
        preset.setToolTipText("Equip this bot with a gear preset");
        preset.addActionListener(e -> {
            int i = preset.getSelectedIndex();
            if (i > 0) send(bot + "preset " + (i - 1));
        });
        card.add(grid(2, preset, button("Copy my gear", "Wear exactly what you wear", () -> send(bot + "copy"))));
        card.add(Box.createVerticalStrut(4));
        String[] worn = gear.get(r.index);
        for (int s = 0; s < SLOTS.length; s++) {
            final int slot = s;
            String item = worn == null || worn[s] == null ? "-" : worn[s];
            String slotName = SLOTS[s].toLowerCase(java.util.Locale.ROOT);
            JButton pick = button(SLOTS[s] + ": " + item, "Current: " + item + ". Click to search for " + slotName + " gear in the game",
                () -> send(bot + "search " + slot));
            pick.setHorizontalAlignment(SwingConstants.LEFT);
            JButton off = button("X", "Take off this bot's " + slotName + " gear", () -> send(bot + "unequip " + slot));
            off.setPreferredSize(new Dimension(40, ROW));
            off.setForeground(RED);
            JPanel line = new JPanel(new BorderLayout(4, 0));
            line.setOpaque(false);
            line.setAlignmentX(Component.LEFT_ALIGNMENT);
            line.add(pick, BorderLayout.CENTER);
            line.add(off, BorderLayout.EAST);
            line.setMaximumSize(new Dimension(Integer.MAX_VALUE, ROW));
            card.add(line);
            card.add(Box.createVerticalStrut(2));
        }
        return card;
    }
}
