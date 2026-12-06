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
        String opponent;
        int result; // 0 ongoing, 1 won, 2 lost, 3 ended
        Stats me, them;
    }

    private static final List<Fight> fights = new ArrayList<Fight>(); // oldest first

    static synchronized void handle(String kind, String rest) {
        if (kind.equals("pvpclear")) {
            fights.clear();
        } else {
            String[] f = rest.split("\\|", -1);
            if (f.length < 7) {
                return;
            }
            Fight fight = new Fight();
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
                    fights.set(i, fight);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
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

    /** The donor's current fight: the newest one (it stays on the overlay until the next fight starts). */
    static synchronized Fight current() {
        return fights.isEmpty() ? null : fights.get(fights.size() - 1);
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

        List<Fight> all = snapshot();
        layout.add(totals(all));
        if (!RspsHudConfig.bool(PLUGIN + ".showFightHistoryPanel")) {
            return root;
        }
        if (all.isEmpty()) {
            JLabel none = new JLabel("<html><div style='text-align:center'>No fights yet. Attack a player to start tracking.</div></html>", SwingConstants.CENTER);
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
