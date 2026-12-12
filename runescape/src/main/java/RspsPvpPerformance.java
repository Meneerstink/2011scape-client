import com.jagex.graphics.Font;
import com.jagex.graphics.FontMetrics;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import rsps.runelite.ColorScheme;
import rsps.runelite.FontManager;
import rsps.runelite.ImageUtil;

/**
 * RUNELITE-PLUGINS-12/10: Matsyir's PvP Performance Tracker (RuneLite plugin hub). The server measures every player-on-player
 * attack (PvpPerformance.kt: style vs. the defender's overhead, accuracy, max hit, offensive prayer, damage, healing) and sends
 * each fight as `pvpf|id|opponent|startMs|endMs|result|<my stats>|<opponent stats>`; `pvpclear` empties the history.
 * Shown as the donor does: a fight overlay (bottom right, max 5 lines) and the Fight History side panel, greater stat green,
 * lesser red (PvpColorScheme DEFAULT preset), texts as Fighter.get*Stats.
 */
final class RspsPvpPerformance {
    static final String PLUGIN = "pvpperformancetracker";
    static final String ID = "pvpperformance";
    static final ImageIcon PANEL_ICON;

    /** PvpColorScheme.DEFAULT_SUCCESS / DEFAULT_UNSUCCESS (BRAND_ORANGE lerp RED 0.75) / DEFAULT_NEUTRAL. */
    static final Color SUCCESS = new Color(30, 230, 30);
    static final Color UNSUCCESS = new Color(246, 35, 0);
    static final Color NEUTRAL = new Color(230, 242, 255);
    /** PanelFactory.OVERLAY_STATS_LINE_INDEX_COLOR (the small centre label). */
    private static final int INDEX_COLOUR = 0xFF9F9F9F;
    private static final int MAX_OVERLAY_LINES = 5;

    static {
        BufferedImage skull = ImageUtil.load("pvp_skull_red.png");
        PANEL_ICON = skull == null ? null : new ImageIcon(skull);
    }

    static final class Stats {
        int attacks, offPray, dealt, magicAttacks, magicHits, offensivePray, hpHealed;
        /** RUNELITE-PLUGINS-12/19: range/melee hits THIS fighter took in a robe bottom / top / both (absent in older saved fights). */
        int robeBottom, robeTop, robeBoth;
        /**
         * RUNELITE-PLUGINS-12/46 KO chances (donor TrackedStatistic.KO_CHANCES): attacks by THIS fighter that could have killed
         * (accuracy x chance the roll reached the opponent's hitpoints, > 0) and the total chance one of them did, 1 - prod(1 - p).
         */
        int koChances;
        double koChance;
        double expected, magicExpected;

        static Stats parse(String s) {
            String[] f = s.split(",");
            Stats st = new Stats();
            st.attacks = Integer.parseInt(f[0]);
            st.offPray = Integer.parseInt(f[1]);
            st.expected = Long.parseLong(f[2]) / 10.0;
            st.dealt = Integer.parseInt(f[3]);
            st.magicAttacks = Integer.parseInt(f[4]);
            st.magicHits = Integer.parseInt(f[5]);
            st.magicExpected = Long.parseLong(f[6]) / 100.0;
            st.offensivePray = Integer.parseInt(f[7]);
            st.hpHealed = Integer.parseInt(f[8]);
            if (f.length >= 12) {
                st.robeBottom = Integer.parseInt(f[9]);
                st.robeTop = Integer.parseInt(f[10]);
                st.robeBoth = Integer.parseInt(f[11]);
            }
            if (f.length >= 14) {
                st.koChances = Integer.parseInt(f[12]);
                st.koChance = Long.parseLong(f[13]) / 10000.0;
            }
            return st;
        }
    }

    static final class Fight {
        long id, start, end;
        /** Client clock at the last update of this fight. */
        long received;
        String opponent;
        int result; // 0 ongoing, 1 won, 2 lost, 3 ended
        Stats me, them;
        boolean favourite; // RUNELITE-PLUGINS-12/59 (donor FightPerformance.isFavorite)

        String key() {
            return id + "|" + opponent;
        }
    }

    private static final List<Fight> fights = new ArrayList<Fight>(); // oldest first

    /** RUNELITE-PLUGINS-12/59: the name filter (donor PvpPerformanceTrackerPanel; '::fav' = favourites only), kept while the panel rebuilds. */
    static String filter = "";
    /** Right-click "Hide Fight (until reload)": fight keys hidden this session. */
    static final java.util.Set<String> hidden = new java.util.HashSet<String>();
    /** The Fight Log shown in the panel instead of the history: {key, entries}; null = the history. */
    static String[] logView;

    static synchronized void handle(String kind, String rest) {
        if (kind.equals("pvpclear")) {
            fights.clear();
            hidden.clear();
            logView = null;
        } else if (kind.equals("pvpdel")) {
            for (int i = fights.size() - 1; i >= 0; i--) {
                if (fights.get(i).key().equals(rest)) {
                    fights.remove(i);
                }
            }
            if (logView != null && logView[0].equals(rest)) {
                logView = null;
            }
        } else if (kind.equals("pvplog")) {
            String[] f = rest.split("\\|", 3);
            if (f.length < 3) {
                return;
            }
            logView = new String[]{f[0] + "|" + f[1], f[2]};
            RspsSidebar.pvpRefreshLater();
            return;
        } else {
            String[] f = rest.split("\\|", -1);
            if (f.length < 7) {
                return;
            }
            Fight fight = new Fight();
            fight.received = System.currentTimeMillis();
            try {
                fight.id = Long.parseLong(f[0]);
                fight.opponent = f[1];
                fight.start = Long.parseLong(f[2]);
                fight.end = Long.parseLong(f[3]);
                fight.result = Integer.parseInt(f[4]);
                fight.me = Stats.parse(f[5]);
                fight.them = Stats.parse(f[6]);
            } catch (RuntimeException bad) {
                return;
            }
            boolean replaced = false;
            for (int i = 0; i < fights.size(); i++) {
                if (fights.get(i).id == fight.id && fights.get(i).opponent.equals(fight.opponent)) {
                    // A live update has no favourite field: it keeps the mark the fight had.
                    fight.favourite = f.length >= 8 ? "1".equals(f[7]) : fights.get(i).favourite;
                    fights.set(i, fight);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                fight.favourite = f.length >= 8 && "1".equals(f[7]);
                fights.add(fight);
            }
            int limit = Math.max(1, RspsHudConfig.integer(PLUGIN + ".fightHistoryLimit"));
            while (fights.size() > limit) {
                fights.remove(0);
            }
        }
        RspsSidebar.pvpRefreshLater();
    }

    static synchronized void reset() {
        fights.clear();
    }

    static synchronized List<Fight> snapshot() {
        return new ArrayList<Fight>(fights);
    }

    /** Donor FightPerformance.NEW_FIGHT_DELAY: a fight without an attack for this long is over. */
    static final long NEW_FIGHT_DELAY_MS = 21_000L;

    /**
     * The donor's current fight (PvpPerformanceTrackerPlugin.currentFight): the newest one while it is going on. onFightEnded sets
     * it to null, so a finished fight leaves the overlay at once and stays in the Fight History (SPELER-20261212-14: it stayed for
     * ever). The server only closes a silent fight at the next one or at logout, so the 21 seconds are counted here, from the last update.
     */
    static synchronized Fight current() {
        return current(System.currentTimeMillis());
    }

    static synchronized Fight current(long now) {
        Fight f = fights.isEmpty() ? null : fights.get(fights.size() - 1);
        return f == null || f.result != 0 || f.end != 0 || now - f.received > NEW_FIGHT_DELAY_MS ? null : f;
    }

    // ---- texts (Fighter.get*Stats) ---------------------------------------------------------------------------------------

    static String pct(int part, int whole) {
        return whole == 0 ? "0" : String.valueOf(Math.round(part * 100.0 / whole));
    }

    static String round(double v) {
        return String.valueOf(Math.round(v));
    }

    static String plus(double diff) {
        long d = Math.round(diff);
        return (d > 0 ? "+" : "") + d;
    }

    static String offPray(Stats s, boolean shortText) {
        return s.offPray + "/" + s.attacks + (shortText ? "" : " (" + pct(s.offPray, s.attacks) + "%)");
    }

    static String expected(Stats s, Stats o, boolean shortText) {
        return shortText ? round(s.expected) : round(s.expected) + " (" + plus(s.expected - o.expected) + ")";
    }

    static String dealt(Stats s, Stats o, boolean shortText) {
        return shortText ? String.valueOf(s.dealt) : s.dealt + " (" + plus(s.dealt - o.dealt) + ")";
    }

    static String magicLuck(Stats s) {
        return s.magicExpected != 0 ? String.valueOf(Math.round(s.magicHits / s.magicExpected * 100.0)) : "0";
    }

    static String magic(Stats s, boolean shortText) {
        return shortText ? magicLuck(s) + "%" : s.magicHits + "/" + s.magicAttacks + " (" + magicLuck(s) + "%)";
    }

    static String offensive(Stats s, boolean shortText) {
        return s.offensivePray + "/" + s.attacks + (shortText ? "" : " (" + pct(s.offensivePray, s.attacks) + "%)");
    }

    /** One statistic line: [label, short label, tooltip, my text, their text, my score, their score] for colouring. */
    static List<Object[]> lines(Fight f, boolean shortText, boolean overlay) {
        List<Object[]> l = new ArrayList<Object[]>();
        Stats a = f.me;
        Stats b = f.them;
        String p = PLUGIN + (overlay ? ".showOverlay" : ".statisticLineEnabled_");
        if (RspsHudConfig.bool(p + (overlay ? "OffPray" : "OFF_PRAY"))) {
            l.add(new Object[] {"Off-pray", "OP", offPray(a, shortText), offPray(b, shortText), ratio(a.offPray, a.attacks), ratio(b.offPray, b.attacks)});
        }
        if (RspsHudConfig.bool(p + (overlay ? "DeservedDmg" : "EXPECTED_DMG"))) {
            l.add(new Object[] {"Expected damage", "eD", expected(a, b, shortText), expected(b, a, shortText), a.expected, b.expected});
        }
        if (RspsHudConfig.bool(p + (overlay ? "DmgDealt" : "DMG_DEALT"))) {
            l.add(new Object[] {"Damage dealt", "D", dealt(a, b, shortText), dealt(b, a, shortText), (double) a.dealt, (double) b.dealt});
        }
        if (RspsHudConfig.bool(p + (overlay ? "MagicHits" : "MAGIC_HITS"))) {
            l.add(new Object[] {"Magic hits luck", "M", magic(a, shortText), magic(b, shortText),
                a.magicExpected == 0 ? 0.0 : a.magicHits / a.magicExpected, b.magicExpected == 0 ? 0.0 : b.magicHits / b.magicExpected});
        }
        if (RspsHudConfig.bool(p + (overlay ? "OffensivePray" : "OFFENSIVE_PRAY"))) {
            l.add(new Object[] {"Offensive pray", "P", offensive(a, shortText), offensive(b, shortText), ratio(a.offensivePray, a.attacks), ratio(b.offensivePray, b.attacks)});
        }
        if (RspsHudConfig.bool(p + (overlay ? "HpHealed" : "HP_HEALED"))) {
            l.add(new Object[] {"HP healed", "HP", String.valueOf(a.hpHealed), String.valueOf(b.hpHealed), (double) a.hpHealed, (double) b.hpHealed});
        }
        if (RspsHudConfig.bool(p + (overlay ? "RobeHits" : "ROBE_HITS"))) {
            // Fewer hits on robes is better: the scores are negated so the lower ratio is green (TrackedStatistic.ROBE_HITS).
            l.add(new Object[] {"Hits on robes", "rH", robe(a, b, shortText), robe(b, a, shortText),
                -ratio(robeHits(a), b.attacks - b.magicAttacks), -ratio(robeHits(b), a.attacks - a.magicAttacks)});
        }
        if (RspsHudConfig.bool(p + (overlay ? "KoChance" : "KO_CHANCES"))) {
            l.add(new Object[] {"KO chances", "KO", ko(a, shortText), ko(b, shortText), a.koChance, b.koChance});
        }
        return l;
    }

    /** PvpPerformanceTrackerConfig.RobeHitFilter. */
    static final String[] ROBE_FILTERS = {"BOTTOM", "TOP", "BOTH", "EITHER"};
    static final String[] ROBE_FILTER_NAMES = {"Bottom", "Top", "Both", "Either"};

    /** Fighter.getRobeHits under the robeHitFilter setting. */
    static int robeHits(Stats s) {
        String filter = RspsHudConfig.get(PLUGIN + ".robeHitFilter");
        if ("BOTTOM".equals(filter)) {
            return s.robeBottom;
        }
        if ("TOP".equals(filter)) {
            return s.robeTop;
        }
        if ("BOTH".equals(filter)) {
            return s.robeBoth;
        }
        return s.robeBottom + s.robeTop - s.robeBoth;
    }

    /** TrackedStatistic.ROBE_HITS: hits taken in robes of the opponent's range/melee attacks; "n (p%)" in the panel, "n" on the overlay. */
    static String robe(Stats s, Stats opponent, boolean shortText) {
        int hits = robeHits(s);
        int total = opponent.attacks - opponent.magicAttacks;
        return shortText ? String.valueOf(hits) : hits + " (" + pct(hits, total) + "%)";
    }

    /** TrackedStatistic.KO_CHANCES: "n (p%)" in the panel (p = the total chance of a KO), "n" on the overlay. */
    static String ko(Stats s, boolean shortText) {
        if (shortText) {
            return String.valueOf(s.koChances);
        }
        return s.koChances + " (" + String.format(Locale.ROOT, "%.1f", s.koChance * 100.0) + "%)";
    }

    private static double ratio(int part, int whole) {
        return whole == 0 ? 0.0 : (double) part / whole;
    }

    /** Greater green, lesser red, equal neutral (FightPerformancePanel). */
    static Color colour(double mine, double theirs) {
        return mine > theirs ? SUCCESS : mine < theirs ? UNSUCCESS : NEUTRAL;
    }

    static String myName() {
        String n = LoginManager.username;
        return n == null || n.isEmpty() ? "You" : n;
    }

    // ---- overlay (PvpPerformanceTrackerOverlay, bottom right) -----------------------------------------------------------

    static boolean showing() {
        return RspsHudConfig.enabled(PLUGIN) && RspsHudConfig.bool(PLUGIN + ".showFightOverlay") && current() != null;
    }

    private static int lineCount(Fight f) {
        int n = (RspsHudConfig.bool(PLUGIN + ".showOverlayTitle") ? 1 : 0) + (RspsHudConfig.bool(PLUGIN + ".showOverlayNames") ? 1 : 0)
            + lines(f, true, true).size();
        return Math.min(MAX_OVERLAY_LINES, n);
    }

    static int width() {
        return RspsHud.PANEL_WIDTH;
    }

    static int height() {
        Fight f = current();
        if (f == null) {
            return 0;
        }
        int n = lineCount(f);
        return n == 0 ? 0 : 2 * RspsHud.PANEL_BORDER + n * RspsHud.LINE + (n - 1);
    }

    static void draw(int x, int y) {
        Fight f = current();
        if (f == null) {
            return;
        }
        Font font = RspsHud.font();
        FontMetrics m = RspsHud.metrics();
        int w = width();
        int h = height();
        if (h <= 0) {
            return;
        }
        RspsHud.box(x, y, w, h);
        int left = x + RspsHud.PANEL_BORDER;
        int right = x + w - RspsHud.PANEL_BORDER;
        int baseline = y + RspsHud.PANEL_BORDER + RspsHud.LINE - 3;
        int used = 0;
        if (RspsHudConfig.bool(PLUGIN + ".showOverlayTitle") && used < MAX_OVERLAY_LINES) {
            String t = "PvP Performance";
            RspsHud.text(font, t, x + (w - RspsHud.width(m, t)) / 2, baseline, 0xFFFFFFFF, false);
            baseline += RspsHud.LINE + 1;
            used++;
        }
        if (RspsHudConfig.bool(PLUGIN + ".showOverlayNames") && used < MAX_OVERLAY_LINES) {
            int nameColour = NEUTRAL.getRGB();
            String me = fit(m, myName(), w / 2 - RspsHud.PANEL_BORDER - 2);
            String them = fit(m, f.opponent, w / 2 - RspsHud.PANEL_BORDER - 2);
            RspsHud.text(font, me, left, baseline, f.result == 2 ? UNSUCCESS.getRGB() : nameColour, false);
            RspsHud.text(font, them, right - RspsHud.width(m, them), baseline, f.result == 1 ? UNSUCCESS.getRGB() : nameColour, false);
            baseline += RspsHud.LINE + 1;
            used++;
        }
        for (Object[] line : lines(f, true, true)) {
            if (used >= MAX_OVERLAY_LINES) {
                break;
            }
            String a = (String) line[2];
            String b = (String) line[3];
            double sa = (Double) line[4];
            double sb = (Double) line[5];
            RspsHud.text(font, a, left, baseline, colour(sa, sb).getRGB(), false);
            String label = (String) line[1];
            RspsHud.text(font, label, x + (w - RspsHud.width(m, label)) / 2, baseline, INDEX_COLOUR, false);
            RspsHud.text(font, b, right - RspsHud.width(m, b), baseline, colour(sb, sa).getRGB(), false);
            baseline += RspsHud.LINE + 1;
            used++;
        }
    }

    private static String fit(FontMetrics m, String s, int max) {
        if (RspsHud.width(m, s) <= max) {
            return s;
        }
        while (s.length() > 1 && RspsHud.width(m, s + "..") > max) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "..";
    }

    // ---- side panel (PvpPerformanceTrackerPanel + FightPerformancePanel) ------------------------------------------------

    static JPanel build(final Runnable rebuild) {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(ColorScheme.DARK_GRAY_COLOR);
        root.setBorder(new EmptyBorder(6, 6, 6, 6));
        JPanel layout = new JPanel();
        layout.setLayout(new BoxLayout(layout, BoxLayout.Y_AXIS));
        layout.setBackground(ColorScheme.DARK_GRAY_COLOR);
        root.add(layout, BorderLayout.NORTH);

        String[] log = logView;
        if (log != null) {
            layout.add(logPanel(log));
            return root;
        }
        boolean any = !snapshot().isEmpty();
        List<Fight> all = filtered(snapshot());
        layout.add(filterLine());
        layout.add(totals(all));
        if (!RspsHudConfig.bool(PLUGIN + ".showFightHistoryPanel")) {
            return root;
        }
        if (all.isEmpty()) {
            String text = any ? "No fights match the filter." : "No fights yet. Attack a player to start tracking.";
            JLabel none = new JLabel("<html><div style='text-align:center'>" + text + "</div></html>", SwingConstants.CENTER);
            none.setName("pvpEmpty");
            none.setForeground(Color.GRAY);
            none.setFont(FontManager.getRunescapeSmallFont());
            none.setBorder(new EmptyBorder(20, 6, 0, 6));
            layout.add(none);
            return root;
        }
        for (int i = all.size() - 1; i >= 0; i--) {
            layout.add(fightPanel(all.get(i)));
        }
        return root;
    }

    /** TotalStatsPanel, compact: fight count, K/D and the average off-pray / expected damage over the saved fights. */
    private static JPanel totals(List<Fight> all) {
        int kills = 0;
        int deaths = 0;
        int attacks = 0;
        int offPray = 0;
        double expected = 0;
        double theirExpected = 0;
        for (Fight f : all) {
            if (f.result == 1) {
                kills++;
            } else if (f.result == 2) {
                deaths++;
            }
            attacks += f.me.attacks;
            offPray += f.me.offPray;
            expected += f.me.expected;
            theirExpected += f.them.expected;
        }
        JPanel box = new JPanel(new BorderLayout());
        box.setName("pvpTotals");
        box.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        box.setBorder(new EmptyBorder(6, 8, 6, 8));
        JPanel text = new JPanel(new GridLayout(3, 1));
        text.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        text.add(label("Fight history: " + all.size() + " fights", Color.WHITE, true));
        text.add(label("K/D: " + kills + "/" + deaths + "   Off-pray: " + pct(offPray, attacks) + "%", NEUTRAL, false));
        text.add(label("Avg expected dmg: " + (all.isEmpty() ? "0" : round(expected / all.size()) + " (" + plus((expected - theirExpected) / all.size()) + ")"), NEUTRAL, false));
        box.add(new JLabel(PANEL_ICON), BorderLayout.WEST);
        text.setBorder(new EmptyBorder(0, 8, 0, 0));
        box.add(text, BorderLayout.CENTER);
        JButton clear = new JButton("Clear all fights");
        clear.setName("pvpClear");
        clear.setFont(FontManager.getRunescapeSmallFont());
        clear.setFocusable(false);
        clear.addActionListener(e -> RspsHud.command("hud pvp reset"));
        box.add(clear, BorderLayout.SOUTH);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(ColorScheme.DARK_GRAY_COLOR);
        wrap.setBorder(new EmptyBorder(0, 0, 6, 0));
        wrap.add(box, BorderLayout.CENTER);
        return wrap;
    }

    private static final SimpleDateFormat DATE = new SimpleDateFormat("dd MMM HH:mm", Locale.ENGLISH);

    private static JPanel fightPanel(Fight f) {
        JPanel panel = new JPanel();
        panel.setName("pvpFight");
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 4, 0, ColorScheme.DARK_GRAY_COLOR),
            BorderFactory.createEmptyBorder(6, 6, 4, 6)));
        String when;
        synchronized (DATE) {
            when = DATE.format(new Date(f.end != 0 ? f.end : f.start));
        }
        String tip = myName() + " vs. " + f.opponent + ": " + (f.end != 0 ? "This fight ended at " : "This fight started at ") + when;
        panel.setToolTipText(tip);
        panel.add(row(myName() + (f.result == 2 ? " ☠" : ""), f.opponent + (f.result == 1 ? " ☠" : ""), NEUTRAL, NEUTRAL, null, true));
        for (Object[] line : lines(f, false, false)) {
            double sa = (Double) line[4];
            double sb = (Double) line[5];
            panel.add(row((String) line[2], (String) line[3], colour(sa, sb), colour(sb, sa), (String) line[0], false));
        }
        if (f.favourite) {
            panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 4, 0, ColorScheme.DARK_GRAY_COLOR),
                BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 1, 1, 1, FAVOURITE), BorderFactory.createEmptyBorder(5, 5, 3, 5))));
        }
        panel.setComponentPopupMenu(menu(f));
        inheritPopup(panel);
        return panel;
    }

    /** The donor's favourite-fight gold. */
    static final Color FAVOURITE = new Color(255, 200, 0);

    private static void inheritPopup(java.awt.Container c) {
        for (java.awt.Component child : c.getComponents()) {
            if (child instanceof javax.swing.JComponent) {
                ((javax.swing.JComponent) child).setInheritsPopupMenu(true);
            }
            if (child instanceof java.awt.Container) {
                inheritPopup((java.awt.Container) child);
            }
        }
    }

    /** RUNELITE-PLUGINS-12/59: FightPerformancePanel's right-click menu (the entries the server can serve). */
    static javax.swing.JPopupMenu menu(final Fight f) {
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        menu.setName("pvpFightMenu");
        final String arg = f.id + " " + f.opponent;
        javax.swing.JMenuItem log = new javax.swing.JMenuItem("Display Fight Log");
        log.addActionListener(e -> RspsHud.command("hud pvp log " + arg));
        javax.swing.JMenuItem fav = new javax.swing.JMenuItem(f.favourite ? "Un-Favorite Fight" : "Favorite Fight");
        fav.addActionListener(e -> RspsHud.command("hud pvp fav " + arg));
        javax.swing.JMenuItem hide = new javax.swing.JMenuItem("Hide Fight (until reload)");
        hide.addActionListener(e -> {
            synchronized (RspsPvpPerformance.class) {
                hidden.add(f.key());
            }
            RspsSidebar.pvpRefreshLater();
        });
        javax.swing.JMenuItem delete = new javax.swing.JMenuItem("Delete Fight Permanently");
        delete.addActionListener(e -> {
            int ok = javax.swing.JOptionPane.showConfirmDialog(null, "Are you sure you want to permanently delete this fight?",
                "Delete Fight", javax.swing.JOptionPane.YES_NO_OPTION);
            if (ok == javax.swing.JOptionPane.YES_OPTION) {
                RspsHud.command("hud pvp delete " + arg);
            }
        });
        menu.add(log);
        menu.add(fav);
        menu.add(hide);
        menu.add(delete);
        return menu;
    }

    /** The fights the panel shows: not hidden, and matching the filter ('::fav' = favourites, else part of the opponent's name). */
    static synchronized List<Fight> filtered(List<Fight> all) {
        String q = filter == null ? "" : filter.trim().toLowerCase(Locale.ENGLISH);
        List<Fight> out = new ArrayList<Fight>();
        for (Fight f : all) {
            if (hidden.contains(f.key())) {
                continue;
            }
            if (q.equals("::fav") ? !f.favourite : !f.opponent.toLowerCase(Locale.ENGLISH).contains(q)) {
                continue;
            }
            out.add(f);
        }
        return out;
    }

    private static boolean filterFocused;
    private static final javax.swing.Timer FILTER_DELAY = new javax.swing.Timer(250, e -> RspsSidebar.pvpRefreshLater());

    static {
        FILTER_DELAY.setRepeats(false);
    }

    private static JPanel filterLine() {
        final javax.swing.JTextField field = new javax.swing.JTextField(filter);
        field.setName("pvpFilter");
        field.setToolTipText("<html>Filter fights by opponent name.<br>'::fav' shows only favorited fights.</html>");
        field.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        field.setForeground(Color.WHITE);
        field.setCaretColor(Color.WHITE);
        field.setFont(FontManager.getRunescapeSmallFont());
        field.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void changed() {
                synchronized (RspsPvpPerformance.class) {
                    filter = field.getText();
                }
                FILTER_DELAY.restart();
            }

            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                changed();
            }

            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                changed();
            }

            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                changed();
            }
        });
        field.addFocusListener(new java.awt.event.FocusAdapter() {
            public void focusGained(java.awt.event.FocusEvent e) {
                filterFocused = true;
            }

            public void focusLost(java.awt.event.FocusEvent e) {
                if (!e.isTemporary() && e.getOppositeComponent() != null) {
                    filterFocused = false;
                }
            }
        });
        if (filterFocused) {
            javax.swing.SwingUtilities.invokeLater(() -> {
                field.requestFocusInWindow();
                field.setCaretPosition(field.getText().length());
            });
        }
        JPanel line = new JPanel(new BorderLayout());
        line.setBackground(ColorScheme.DARK_GRAY_COLOR);
        line.setBorder(new EmptyBorder(0, 0, 6, 0));
        JLabel name = label("Filter: ", NEUTRAL, false);
        line.add(name, BorderLayout.WEST);
        line.add(field, BorderLayout.CENTER);
        return line;
    }

    /** One Fight Log row (server PvpPerformance.LogEntry): {timeText, attacker, style, range, accuracy, avg, offPray, dealt, ko}. */
    static String[] logRow(String entry, String opponent) {
        String[] p = entry.split(",");
        if (p.length < 8) {
            return null;
        }
        long ms = Long.parseLong(p[0]);
        boolean mine = p[1].equals("1");
        String style = p[2].equals("X") ? "Magic" : p[2].equals("R") ? "Ranged" : "Melee";
        int max = Integer.parseInt(p[3]);
        int acc = Integer.parseInt(p[4]);
        String time = String.format(Locale.ENGLISH, "%d:%04.1f", ms / 60000, (ms % 60000) / 1000.0);
        return new String[]{time, mine ? myName() : opponent, style, "0-" + max, acc + "%", round(acc * max / 200.0),
            p[5].equals("1") ? "Yes" : "No", p[6], String.format(Locale.ENGLISH, "%.1f%%", Integer.parseInt(p[7]) / 100.0)};
    }

    /** RUNELITE-PLUGINS-12/59: the donor's Fight Log (FightLogFrame), in the side panel: one block per attack, newest last. */
    private static JPanel logPanel(String[] log) {
        String opponent = log[0].substring(log[0].indexOf('|') + 1);
        JPanel panel = new JPanel();
        panel.setName("pvpFightLog");
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARK_GRAY_COLOR);
        JButton back = new JButton("Back to fight history");
        back.setName("pvpLogBack");
        back.setFont(FontManager.getRunescapeSmallFont());
        back.setFocusable(false);
        back.addActionListener(e -> {
            synchronized (RspsPvpPerformance.class) {
                logView = null;
            }
            RspsSidebar.pvpRefreshLater();
        });
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(ColorScheme.DARK_GRAY_COLOR);
        top.add(label("Fight Log: " + myName() + " vs " + opponent, Color.WHITE, true), BorderLayout.NORTH);
        top.add(back, BorderLayout.SOUTH);
        panel.add(top);
        int n = 0;
        if (!log[1].isEmpty()) {
            for (String entry : log[1].split(";")) {
                String[] r;
                try {
                    r = logRow(entry, opponent);
                } catch (RuntimeException bad) {
                    r = null;
                }
                if (r == null) {
                    continue;
                }
                n++;
                JPanel box = new JPanel(new GridLayout(3, 1));
                box.setName("pvpLogEntry");
                box.setBackground(ColorScheme.DARKER_GRAY_COLOR);
                box.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(4, 0, 0, 0, ColorScheme.DARK_GRAY_COLOR), BorderFactory.createEmptyBorder(3, 6, 3, 6)));
                boolean offPray = r[6].equals("Yes");
                box.add(row(r[0] + "  " + r[1], r[2] + " " + r[3], NEUTRAL, NEUTRAL, null, true));
                box.add(row("Accuracy " + r[4] + "  Avg " + r[5], "Hit " + r[7], NEUTRAL, NEUTRAL, null, false));
                box.add(row("Off-pray: " + r[6], "KO " + r[8], offPray ? SUCCESS : UNSUCCESS, NEUTRAL, null, false));
                panel.add(box);
            }
        }
        if (n == 0) {
            panel.add(label("No fight log was kept for this fight.", Color.GRAY, false));
        }
        return panel;
    }

    private static JPanel row(String left, String right, Color lc, Color rc, String tooltip, boolean bold) {
        JPanel row = new JPanel(new BorderLayout());
        row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        JLabel l = label(left, lc, bold);
        JLabel r = label(right, rc, bold);
        r.setHorizontalAlignment(SwingConstants.RIGHT);
        if (tooltip != null) {
            l.setToolTipText(tooltip);
            r.setToolTipText(tooltip);
        }
        row.add(l, BorderLayout.WEST);
        row.add(r, BorderLayout.EAST);
        return row;
    }

    private static JLabel label(String text, Color colour, boolean bold) {
        JLabel l = new JLabel(text);
        l.setForeground(colour);
        l.setFont(bold ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont());
        return l;
    }

    private RspsPvpPerformance() {
    }
}
