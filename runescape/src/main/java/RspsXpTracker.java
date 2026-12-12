import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import rsps.runelite.ColorScheme;
import rsps.runelite.FontManager;
import rsps.runelite.ImageUtil;

/**
 * RUNELITE-PLUGINS-12/04: RuneLite's XP Tracker (net.runelite.client.plugins.xptracker, enabled by default): "Enable the XP Tracker
 * panel". Its own navigation button (skill_icons/overall.png) opens XpPanel: an overall box (Gained / Per hour, only once XP was
 * gained, before that "Exp trackers - You have not gained experience yet."), then one XpInfoBox per trained skill: the 35 px skill
 * icon, four labels (config xpPanelLabel1-4: XP Gained, XP Left, XP/hr, Actions) and a progress bar in the skill's SkillColor from
 * the current level to the next ("Lvl. n" left and right, the progressBarLabel in the middle, tooltip actions done / actions per
 * hour / time to level). Right-click: Reset, Reset others, Reset/hr, Pause; left-click folds a box to its compact view.
 * XpStateSingle: xp/hr = gained since the last rate reset / the time the skill was trained (at least 60 s); actions left = the
 * XP left divided by the average of the last 10 XP drops; time to level = XP left * seconds / gained.
 * <p>
 * Here the XP comes from the client's own UPDATE_STAT (RspsXpDrops.stat). Not here (BEWUST, no service): the Wise Old Man
 * option; not yet (point of RUNELITE-PLUGINS-12): the on-screen "Add to canvas" tracker and "Save between sessions".
 */
public final class RspsXpTracker {

    static final String PLUGIN = "xptracker";

    static final int SKILLS = 25;
    /** RuneLite Skill order = the 667 stat order for the first 23; Summoning and Dungeoneering have no RuneLite icon. */
    static final String[] SKILL_FILES = {"attack", "defence", "strength", "hitpoints", "ranged", "prayer", "magic", "cooking",
        "woodcutting", "fletching", "fishing", "firemaking", "crafting", "smithing", "mining", "herblore", "agility", "thieving",
        "slayer", "farming", "runecraft", "hunter", "construction", null, null};
    static final String[] SKILL_NAMES = {"Attack", "Defence", "Strength", "Hitpoints", "Ranged", "Prayer", "Magic", "Cooking",
        "Woodcutting", "Fletching", "Fishing", "Firemaking", "Crafting", "Smithing", "Mining", "Herblore", "Agility", "Thieving",
        "Slayer", "Farming", "Runecraft", "Hunter", "Construction", "Summoning", "Dungeoneering"};
    /** net.runelite.client.ui.SkillColor (Summoning/Dungeoneering: the skill-guide colours of the 667 client's own stat icons). */
    private static final int[] SKILL_COLORS = {0x9B2007, 0x6277BE, 0x04955A, 0x837E7E, 0x6D9017, 0x9F9323, 0x3250C1, 0x702386,
        0x348C25, 0x038D7D, 0x6A84A4, 0xBD7819, 0x976E4D, 0x6C6B52, 0x5D8FA7, 0x078509, 0x3A3C89, 0x6C3457, 0x646464, 0x65983F,
        0xAA8D1A, 0x5C5941, 0x82745F, 0x4D7B9C, 0x7A4A2A};
    /** Combat skills: no action labels (XpInfoBox.isCombatSkill). */
    private static final boolean[] COMBAT = new boolean[SKILLS];

    static final String[] PANEL_LABELS = {"TIME_TO_LEVEL", "XP_GAINED", "XP_HOUR", "XP_LEFT", "ACTIONS_LEFT", "ACTIONS_HOUR", "ACTIONS_DONE"};
    static final String[] PANEL_LABEL_NAMES = {"TTL", "XP Gained", "XP/hr", "XP Left", "Actions", "Actions/hr", "Actions Done"};
    static final String[] BAR_LABELS = {"PERCENTAGE", "TIME_TO_LEVEL", "HOURS_TO_LEVEL"};
    static final String[] BAR_LABEL_NAMES = {"Percentage", "Time to level", "Hours to level"};

    private static final int MAX_SKILL_XP = 200_000_000;
    private static final int MAX_VIRT_LEVEL = 126;
    private static final int ACTION_HISTORY = 10;

    static final ImageIcon PANEL_ICON;
    private static final DecimalFormat DECIMAL = new DecimalFormat("#,###.#", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
    private static final DecimalFormat PRECISE = new DecimalFormat("#,###.###", DecimalFormatSymbols.getInstance(Locale.ENGLISH));
    private static final DecimalFormat TWO_DECIMAL = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH));

    static {
        COMBAT[0] = COMBAT[1] = COMBAT[2] = COMBAT[3] = COMBAT[4] = COMBAT[6] = true;
        TWO_DECIMAL.setRoundingMode(RoundingMode.DOWN);
        BufferedImage overall = ImageUtil.load("skill_icons/overall.png");
        PANEL_ICON = overall == null ? null : new ImageIcon(overall);
    }

    /** XpStateSingle. */
    static final class Skill {
        long startXp = -1;
        int xpGainedSinceReset;
        int xpGainedBeforeReset;
        int actions;
        int actionsSinceReset;
        final int[] actionExps = new int[ACTION_HISTORY];
        int actionExpIndex;
        boolean actionsHistoryInitialized;
        long skillTime;
        long lastChangeMillis;
        boolean paused;
        boolean compact;
        /** Order of the last gain (prioritizeRecentXpSkills). */
        long lastUpdateOrder;

        long currentXp() {
            return startXp + totalGained();
        }

        int totalGained() {
            return xpGainedBeforeReset + xpGainedSinceReset;
        }

        boolean update(long xp, long now) {
            long original = totalGained() + startXp;
            int actionExp = (int) (xp - original);
            if (actionExp == 0) {
                return false;
            }
            if (actionsHistoryInitialized) {
                actionExps[actionExpIndex] = actionExp;
            } else {
                Arrays.fill(actionExps, actionExp);
                actionsHistoryInitialized = true;
            }
            actionExpIndex = (actionExpIndex + 1) % actionExps.length;
            actions++;
            actionsSinceReset++;
            xpGainedSinceReset = (int) (xp - (startXp + xpGainedBeforeReset));
            lastChangeMillis = now;
            return true;
        }

        void resetPerHour() {
            actionsSinceReset = 0;
            xpGainedBeforeReset += xpGainedSinceReset;
            xpGainedSinceReset = 0;
            skillTime = 0;
        }

        long seconds() {
            return Math.max(60, skillTime / 1000);
        }

        int toHourly(int value) {
            return (int) ((1.0 / (seconds() / 3600.0)) * value);
        }

        int xpHr() {
            return toHourly(xpGainedSinceReset);
        }

        int actionsHr() {
            return toHourly(actionsSinceReset);
        }

        int startLevelExp() {
            return xpForLevel(levelForXp((int) currentXp()));
        }

        int endLevelExp() {
            int level = levelForXp((int) currentXp());
            return level + 1 <= MAX_VIRT_LEVEL ? xpForLevel(level + 1) : MAX_SKILL_XP;
        }

        int xpRemaining() {
            return endLevelExp() - (int) currentXp();
        }

        int actionsRemaining() {
            if (!actionsHistoryInitialized) {
                return Integer.MAX_VALUE;
            }
            long xpRemaining = (long) xpRemaining() * actionExps.length;
            long total = 0;
            for (int a : actionExps) {
                total += a;
            }
            if (total <= 0) {
                return Integer.MAX_VALUE;
            }
            long quotient = xpRemaining / total;
            return (int) (quotient + (xpRemaining % total > 0 ? 1 : 0));
        }

        double progress() {
            double gained = currentXp() - startLevelExp();
            double goal = endLevelExp() - startLevelExp();
            return goal <= 0 ? 100 : gained / goal * 100;
        }

        long secondsTillLevel() {
            long seconds = seconds();
            if (seconds <= 0 || xpGainedSinceReset <= 0) {
                return -1;
            }
            return (long) xpRemaining() * seconds / xpGainedSinceReset;
        }
    }

    private static final Skill[] skills = new Skill[SKILLS];
    private static final Skill overall = new Skill();
    private static long order;
    private static long lastTick;
    private static long lastRefresh;

    static {
        for (int i = 0; i < SKILLS; i++) {
            skills[i] = new Skill();
        }
        overall.startXp = 0;
    }

    private RspsXpTracker() {
    }

    // ---- model (network thread + game thread; synchronized) ----------------------------------------------------------

    /** RspsXpDrops.stat: a skill's new total XP (UPDATE_STAT). */
    static void stat(int skill, int xp) {
        stat(skill, xp, System.currentTimeMillis());
    }

    static synchronized void stat(int skill, int xp, long now) {
        if (skill < 0 || skill >= SKILLS) {
            return;
        }
        Skill s = skills[skill];
        if (verify[skill]) {
            // XpTrackerPlugin.onGameTick after a restore: xp gained while logged out moves the start (not counted); xp that went
            // backwards resets every tracker and clears the save.
            verify[skill] = false;
            if (xp < s.currentXp()) {
                dropSave();
                skills[skill].startXp = xp;
                RspsSidebar.refreshXpLater();
                return;
            }
            s.startXp += xp - s.currentXp();
            return;
        }
        if (s.startXp < 0) {
            // XpTrackerPlugin.onStatChanged: the first value after login only initialises the skill.
            s.startXp = xp;
            return;
        }
        if (xp <= s.currentXp()) {
            return;
        }
        if (s.paused) {
            // A paused skill keeps its numbers; the XP gained meanwhile is not counted (XpState: startXp moves on).
            s.startXp = xp - s.totalGained();
            return;
        }
        int gained = (int) (xp - s.currentXp());
        if (s.update(xp, now)) {
            s.lastUpdateOrder = ++order;
            overall.update(overall.currentXp() + gained, now);
            RspsSidebar.refreshXpLater();
        }
    }

    /** Every frame (RspsHud.render): trained time, auto pause / auto reset (XpTrackerPlugin.onGameTick). */
    static synchronized void tick(long now, boolean loggedIn) {
        long gap = lastTick == 0 ? 0 : now - lastTick;
        lastTick = now;
        if (!RspsHudConfig.enabled(PLUGIN)) {
            return;
        }
        boolean pauseOnLogout = RspsHudConfig.bool(PLUGIN + ".logoutPausing");
        // This runs only in game: the time between logout and login arrives as one gap, and counts when "Pause on logout" is off.
        long delta = pauseOnLogout ? Math.min(gap, 1000) : gap;
        int pauseAfter = RspsHudConfig.integer(PLUGIN + ".pauseSkillAfter");
        int resetAfter = RspsHudConfig.integer(PLUGIN + ".resetSkillRateAfter");
        boolean any = false;
        for (Skill s : skills) {
            if (s.xpGainedSinceReset <= 0) {
                continue;
            }
            if (resetAfter > 0 && now - s.lastChangeMillis >= resetAfter * 60_000L) {
                s.resetPerHour();
                any = true;
                continue;
            }
            if (pauseAfter > 0 && !s.paused && now - s.lastChangeMillis >= pauseAfter * 60_000L) {
                s.paused = true;
                any = true;
            }
            if (!s.paused && (loggedIn || !pauseOnLogout)) {
                s.skillTime += delta;
                any = true;
            }
        }
        if (overall.xpGainedSinceReset > 0 && (loggedIn || !pauseOnLogout) && anyRunning()) {
            overall.skillTime += delta;
        }
        if (now - lastSave >= 60_000L) {
            // XpTrackerPlugin.tickStateSave (@Schedule 1 minute).
            lastSave = now;
            saveNow();
        }
        if (any && now - lastRefresh >= 1000) {
            lastRefresh = now;
            RspsSidebar.refreshXpLater();
        }
    }

    private static boolean anyRunning() {
        for (Skill s : skills) {
            if (s.xpGainedSinceReset > 0 && !s.paused) {
                return true;
            }
        }
        return false;
    }

    private static String account;

    /** RspsHud.reset (login / logout): another account starts a new session (XpTrackerPlugin: the tracker is per account). */
    static synchronized void session(String username) {
        String name = username == null ? "" : username.trim().toLowerCase();
        if (name.equals(account)) {
            return; // the same account again: the session goes on (RuneLite keeps it over a relog)
        }
        // RUNELITE-PLUGINS-12/15 "Save between sessions" (XpTrackerPlugin.onRuneScapeProfileChanged / initializeTracker): the
        // previous account's trackers are saved, the new account's saved trackers come back.
        saveNow();
        account = name;
        clearForTest();
        if (!name.isEmpty() && RspsHudConfig.bool(PLUGIN + ".saveState")) {
            restore(saveFile(name));
        }
        RspsSidebar.refreshXpLater();
    }

    // ---- Save between sessions (donor XpSave / XpSaveSingle: start xp, gained before / since reset, trained time) -------

    /** Skills restored from a save whose first value after login is still to be checked (XpTrackerPlugin.onGameTick). */
    private static final boolean[] verify = new boolean[SKILLS];
    private static long lastSave;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(RspsXpTracker::saveNow, "xp-tracker-save")); // onClientShutdown
    }

    static File saveFile(String accountName) {
        String preferences = System.getProperty("rsps.preferencesDir");
        File dir = preferences != null ? new File(preferences) : new File(System.getProperty("user.home"), ".rsps78");
        return new File(dir, "xptracker-" + accountName.replaceAll("[^a-z0-9_-]", "_") + ".properties");
    }

    /** XpState.save + saveSaveState for the current account (nothing tracked = nothing to save, as XpState.save returns null). */
    static synchronized void saveNow() {
        if (account == null || account.isEmpty()) {
            return;
        }
        Properties p = new Properties();
        for (int i = 0; i < SKILLS; i++) {
            Skill s = skills[i];
            // A restored skill still waiting for its first value after login is saved as restored (rb 05-12 06:19: leaving it
            // out lost Woodcutting, because the first tick after the login saves before the login stats arrive).
            if (s.startXp >= 0 && s.totalGained() > 0) {
                p.setProperty("skill." + i, single(s));
            }
            if (s.compact) {
                p.setProperty("compact." + i, "true");
            }
        }
        File f = saveFile(account);
        if (p.isEmpty() && overall.totalGained() <= 0) {
            f.delete(); // everything was reset (XpTrackerPlugin.resetState -> clearSaveState): no old save may come back
            return;
        }
        p.setProperty("overall", single(overall));
        f.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(f)) {
            p.store(out, "RuneLite XP Tracker save (RUNELITE-PLUGINS-12/15): startXp,gainedBeforeReset,gainedSinceReset,timeMs");
        } catch (IOException notWritable) {
            System.out.println("[78] xp tracker: cannot save " + f + ": " + notWritable.getMessage());
        }
    }

    private static String single(Skill s) {
        return s.startXp + "," + s.xpGainedBeforeReset + "," + s.xpGainedSinceReset + "," + s.skillTime;
    }

    /** XpState.restore: the saved skills and overall; each restored skill checks its first value after login (offline gains). */
    static synchronized void restore(File f) {
        if (!f.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) {
            p.load(in);
        } catch (IOException unreadable) {
            return;
        }
        for (int i = 0; i < SKILLS; i++) {
            if (restoreSingle(p.getProperty("skill." + i), skills[i])) {
                verify[i] = true;
                skills[i].lastUpdateOrder = ++order;
            }
            skills[i].compact = "true".equals(p.getProperty("compact." + i));
        }
        restoreSingle(p.getProperty("overall"), overall);
    }

    private static boolean restoreSingle(String value, Skill to) {
        if (value == null) {
            return false;
        }
        String[] f = value.split(",");
        try {
            to.startXp = Long.parseLong(f[0].trim());
            to.xpGainedBeforeReset = Integer.parseInt(f[1].trim());
            to.xpGainedSinceReset = Integer.parseInt(f[2].trim());
            to.skillTime = Long.parseLong(f[3].trim());
            return true;
        } catch (RuntimeException handEdited) {
            return false;
        }
    }

    // ---- Add to canvas (RUNELITE-PLUGINS-12/21: XpInfoBoxOverlay, a TOP_LEFT OverlayPanel per skill) ----------------------

    /** Skills with an on-screen tracker, in the order they were added (XpTrackerPlugin.addOverlay / removeOverlay). */
    private static final java.util.LinkedHashSet<Integer> canvas = new java.util.LinkedHashSet<Integer>();
    private static final com.jagex.graphics.Sprite[] canvasIcons = new com.jagex.graphics.Sprite[SKILLS];
    private static com.jagex.graphics.Toolkit canvasIconsFor;
    /** ComponentConstants.STANDARD_WIDTH. */
    static final int CANVAS_WIDTH = 129;
    /** XpInfoBoxOverlay: BORDER_SIZE 2, XP_AND_PROGRESS_BAR_GAP 2, XP_AND_ICON_GAP 4, XP_AND_ICON_COMPONENT_BORDER (2, 1, 4, 0). */
    private static final int CANVAS_BORDER = 2;
    private static final int CANVAS_BAR_GAP = 2;
    private static final int CANVAS_ICON_GAP = 4;
    private static final int CANVAS_LINE = 13;
    private static final int CANVAS_BAR_HEIGHT = 16;
    private static final int CANVAS_ICON = 25;

    static synchronized boolean onCanvas(int skill) {
        return canvas.contains(skill);
    }

    static synchronized void toggleCanvas(int skill) {
        if (!canvas.remove(skill)) {
            canvas.add(skill);
        }
    }

    /** Client-only menu action of the stats tab's "Add to canvas" / "Remove from canvas"; v1 = the skill. */
    static final int ACTION_CANVAS = 1951;
    private static final int STATS = 320;
    /** The stats tab's button per skill id (server SkillGuide.child). */
    static final int[] STATS_CHILDREN = {200, 28, 11, 193, 52, 76, 93, 68, 165, 101, 44, 172, 84, 179, 186, 36, 19, 60, 118, 126, 110, 142, 134, 150, 158};

    /** XpTrackerPlugin.onMenuEntryAdded: "Add skill tab canvas menu option". */
    static void addOptions(Component component) {
        if (component == null || component.slot >>> 16 != STATS || component.id != -1 || !RspsHudConfig.enabled(PLUGIN)
            || !RspsHudConfig.bool(PLUGIN + ".skillTabOverlayMenuOptions")) {
            return;
        }
        int child = component.slot & 0xFFFF;
        for (int skill = 0; skill < STATS_CHILDREN.length; skill++) {
            if (STATS_CHILDREN[skill] == child) {
                MiniMenu.addEntryInner(false, -1, skill, component.id, component.slot, onCanvas(skill) ? "Remove from canvas" : "Add to canvas",
                    ACTION_CANVAS + 2000, true, -1, "<col=ff981f>" + SKILL_NAMES[skill], 0L, false);
                return;
            }
        }
    }

    static synchronized int[] canvasSkills() {
        int[] out = new int[canvas.size()];
        int i = 0;
        for (int skill : canvas) {
            out[i++] = skill;
        }
        return out;
    }

    static int canvasHeight() {
        return CANVAS_BORDER + 1 + Math.max(CANVAS_ICON, 2 * CANVAS_LINE) + CANVAS_BAR_GAP + CANVAS_BAR_HEIGHT + CANVAS_BORDER;
    }

    /** XpInfoBoxOverlay.render: icon | two lines (onScreenDisplayMode top / bottom), the progress bar in the skill colour below. */
    static void drawCanvas(int skill, int x, int y) {
        com.jagex.graphics.Toolkit toolkit = com.jagex.graphics.Toolkit.active;
        if (toolkit == null || skill < 0 || skill >= SKILLS) {
            return;
        }
        Skill s;
        String top;
        String topKey;
        String bottom;
        String bottomKey;
        synchronized (RspsXpTracker.class) {
            s = skills[skill];
            String topLabel = RspsHudConfig.get(PLUGIN + ".onScreenDisplayMode");
            String bottomLabel = RspsHudConfig.get(PLUGIN + ".onScreenDisplayModeBottom");
            topKey = labelName(topLabel) + ":";
            top = s.startXp < 0 ? "0" : label(topLabel, s);
            bottomKey = labelName(bottomLabel) + ":";
            bottom = s.startXp < 0 ? "0" : label(bottomLabel, s);
        }
        int w = CANVAS_WIDTH;
        int h = canvasHeight();
        RspsHud.box(x, y, w, h);
        com.jagex.graphics.Font font = com.jagex.graphics.Fonts.p11 != null ? com.jagex.graphics.Fonts.p11 : RspsHud.font();
        com.jagex.graphics.FontMetrics metrics = com.jagex.graphics.Fonts.p11Metrics != null ? com.jagex.graphics.Fonts.p11Metrics : RspsHud.metrics();
        int rowX = x + CANVAS_BORDER + 2;
        int rowY = y + CANVAS_BORDER + 1;
        int rowH = Math.max(CANVAS_ICON, 2 * CANVAS_LINE);
        com.jagex.graphics.Sprite icon = canvasIcon(toolkit, skill);
        int textX = rowX;
        if (icon != null) {
            icon.render(rowX, rowY + (rowH - icon.getHeight()) / 2);
            textX = rowX + icon.getWidth() + CANVAS_ICON_GAP;
        }
        int right = x + w - CANVAS_BORDER - 4;
        int base = rowY + CANVAS_LINE - 2;
        if (font != null) {
            RspsHud.text(font, topKey, textX, base, 0xFFFFFFFF, false);
            RspsHud.text(font, top, right - RspsHud.width(metrics, top), base, 0xFFFFFFFF, false);
            RspsHud.text(font, bottomKey, textX, base + CANVAS_LINE, 0xFFFFFFFF, false);
            RspsHud.text(font, bottom, right - RspsHud.width(metrics, bottom), base + CANVAS_LINE, 0xFFFFFFFF, false);
        }
        // ProgressBarComponent: background (61,56,49), the fill, start level left, end level (or 200M) right, the percentage centred.
        int barX = x + CANVAS_BORDER;
        int barY = rowY + rowH + CANVAS_BAR_GAP;
        int barW = w - 2 * CANVAS_BORDER;
        toolkit.fillRect(barX, barY, barW, CANVAS_BAR_HEIGHT, 0xFF3D3831);
        int level = s.startXp < 0 ? 1 : levelForXp((int) s.currentXp());
        double progress = s.startXp < 0 ? 0 : Math.max(0, Math.min(100, s.progress()));
        int filled = (int) (barW * progress / 100);
        if (filled > 0) {
            toolkit.fillRect(barX, barY, filled, CANVAS_BAR_HEIGHT, 0xFF000000 | SKILL_COLORS[skill]);
        }
        if (font != null) {
            int textBase = barY + CANVAS_BAR_HEIGHT - 4;
            String left = String.valueOf(level);
            String end = s.startXp >= 0 && s.endLevelExp() == MAX_SKILL_XP ? "200M" : String.valueOf(level + 1);
            String centre = TWO_DECIMAL.format(progress).replaceAll("\\.?0+$", "") + "%";
            RspsHud.text(font, left, barX + 2, textBase, 0xFFFFFFFF, false);
            RspsHud.text(font, end, barX + barW - 2 - RspsHud.width(metrics, end), textBase, 0xFFFFFFFF, false);
            RspsHud.text(font, centre, barX + (barW - RspsHud.width(metrics, centre)) / 2, textBase, 0xFFFFFFFF, false);
        }
    }

    /** The small skill icons the panel uses (skill_icons_small/*.png), as sprites for this toolkit. */
    private static com.jagex.graphics.Sprite canvasIcon(com.jagex.graphics.Toolkit toolkit, int skill) {
        if (canvasIconsFor != toolkit) {
            Arrays.fill(canvasIcons, null);
            canvasIconsFor = toolkit;
        }
        if (canvasIcons[skill] == null) {
            String file = SKILL_FILES[skill];
            BufferedImage image = ImageUtil.load("skill_icons_small/" + (file == null ? "overall" : file) + ".png");
            if (image == null) {
                return null;
            }
            int width = image.getWidth();
            int height = image.getHeight();
            int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = (pixels[i] >>> 24) < 128 ? 0 : pixels[i] | 0xFF000000;
            }
            canvasIcons[skill] = toolkit.createSprite(width, width, height, pixels);
        }
        return canvasIcons[skill];
    }

    /** XpTrackerPlugin.resetState + clearSaveState: xp went backwards, the save does not belong to this character any more. */
    private static void dropSave() {
        clearForTest();
        if (account != null && !account.isEmpty()) {
            saveFile(account).delete();
        }
    }

    static synchronized void reset(int skill) {
        long start = skills[skill].currentXp();
        int gained = skills[skill].totalGained();
        skills[skill] = new Skill();
        skills[skill].startXp = start;
        subtractOverall(gained);
        canvas.remove(skill); // XpTrackerPlugin.resetSkillState -> removeOverlay(skill)
        RspsSidebar.refreshXpLater();
    }

    static synchronized void resetOthers(int skill) {
        for (int i = 0; i < SKILLS; i++) {
            if (i != skill) {
                reset(i);
            }
        }
    }

    static synchronized void resetPerHour(int skill) {
        skills[skill].resetPerHour();
        RspsSidebar.refreshXpLater();
    }

    static synchronized void resetAllPerHour() {
        for (Skill s : skills) {
            s.resetPerHour();
        }
        overall.resetPerHour();
        RspsSidebar.refreshXpLater();
    }

    static synchronized void pause(int skill, boolean pause) {
        skills[skill].paused = pause;
        RspsSidebar.refreshXpLater();
    }

    static synchronized void pauseAll(boolean pause) {
        for (Skill s : skills) {
            s.paused = pause;
        }
        RspsSidebar.refreshXpLater();
    }

    private static void subtractOverall(int gained) {
        if (gained <= 0) {
            return;
        }
        long start = overall.currentXp() - Math.max(0, overall.totalGained() - gained);
        int keep = Math.max(0, overall.totalGained() - gained);
        Skill fresh = new Skill();
        fresh.startXp = start;
        fresh.xpGainedSinceReset = keep;
        fresh.skillTime = keep > 0 ? overall.skillTime : 0;
        copy(fresh, overall);
    }

    private static void copy(Skill from, Skill to) {
        to.startXp = from.startXp;
        to.xpGainedSinceReset = from.xpGainedSinceReset;
        to.xpGainedBeforeReset = from.xpGainedBeforeReset;
        to.actions = from.actions;
        to.actionsSinceReset = from.actionsSinceReset;
        to.skillTime = from.skillTime;
        to.paused = from.paused;
    }

    static synchronized Skill skill(int i) {
        return skills[i];
    }

    static synchronized Skill overall() {
        return overall;
    }

    /** Tests: a clean model. */
    /** Tests: one trained skill, then [gap] ms without a frame (logged out); the trained time it ends with. */
    static synchronized long trainedAfterGapForTest(long gap) {
        clearForTest();
        long now = 1_000_000L;
        tick(now, true);
        stat(0, 1000, now);
        stat(0, 1100, now);
        tick(now + gap, true);
        long trained = skills[0].skillTime;
        clearForTest();
        return trained;
    }

    static synchronized void clearForTest() {
        for (int i = 0; i < SKILLS; i++) {
            skills[i] = new Skill();
        }
        Skill fresh = new Skill();
        fresh.startXp = 0;
        copy(fresh, overall);
        order = 0;
        Arrays.fill(verify, false);
        canvas.clear(); // XpTrackerPlugin.resetState removes every on-screen tracker
    }

    // ---- values (XpPanelLabel / XpProgressBarLabel) ------------------------------------------------------------------

    static String label(String label, Skill s) {
        if ("TIME_TO_LEVEL".equals(label)) {
            return timeTillLevel(s, "SHORT");
        }
        if ("XP_GAINED".equals(label)) {
            return format(s.totalGained());
        }
        if ("XP_HOUR".equals(label)) {
            return format(s.xpHr());
        }
        if ("XP_LEFT".equals(label)) {
            return format(s.xpRemaining());
        }
        if ("ACTIONS_LEFT".equals(label)) {
            return format(s.actionsRemaining());
        }
        if ("ACTIONS_HOUR".equals(label)) {
            return format(s.actionsHr());
        }
        if ("ACTIONS_DONE".equals(label)) {
            return format(s.actions);
        }
        return "";
    }

    static String labelName(String label) {
        for (int i = 0; i < PANEL_LABELS.length; i++) {
            if (PANEL_LABELS[i].equals(label)) {
                return PANEL_LABEL_NAMES[i];
            }
        }
        return label;
    }

    static String barLabel(String label, Skill s) {
        if ("TIME_TO_LEVEL".equals(label)) {
            return timeTillLevel(s, "DAYS");
        }
        if ("HOURS_TO_LEVEL".equals(label)) {
            return timeTillLevel(s, "HOURS");
        }
        return TWO_DECIMAL.format(s.progress()) + "%";
    }

    /** XpStateSingle.getTimeTillLevel. */
    static String timeTillLevel(Skill s, String type) {
        long remaining = s.secondsTillLevel();
        if (remaining < 0) {
            return "∞";
        }
        long days = remaining / (24 * 60 * 60);
        long hours = (remaining % (24 * 60 * 60)) / (60 * 60);
        long hoursTotal = remaining / (60 * 60);
        long minutes = (remaining % (60 * 60)) / 60;
        long seconds = remaining % 60;
        if ("DAYS".equals(type)) {
            if (days > 1) {
                return String.format("%d days %02d:%02d:%02d", days, hours, minutes, seconds);
            } else if (days == 1) {
                return String.format("1 day %02d:%02d:%02d", hours, minutes, seconds);
            }
        }
        if ("DAYS".equals(type) || "HOURS".equals(type)) {
            if (hoursTotal > 1) {
                return String.format("%d hours %02d:%02d", hoursTotal, minutes, seconds);
            } else if (hoursTotal == 1) {
                return String.format("1 hour %02d:%02d", minutes, seconds);
            }
        }
        if (hoursTotal > 0) {
            return String.format("%d:%02d:%02d", hoursTotal, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    /** XpPanelLabel.format = QuantityFormatter.quantityToRSDecimalStack(val, true), N/A for "no action history". */
    static synchronized String format(int quantity) {
        if (quantity == Integer.MAX_VALUE) {
            return "N/A";
        }
        String s = String.valueOf(quantity);
        if (s.length() <= 4) {
            return s;
        }
        int power = (int) Math.log10(quantity);
        DecimalFormat f = power >= 6 ? PRECISE : DECIMAL;
        return f.format(quantity / Math.pow(10, (power / 3) * 3)) + new String[]{"", "K", "M", "B"}[power / 3];
    }

    static int levelForXp(int xp) {
        int level = 1;
        for (int i = 0; i < Static293.XP_TABLE.length && level < MAX_VIRT_LEVEL; i++) {
            if (Static293.XP_TABLE[i] <= xp) {
                level = i + 2;
            } else {
                break;
            }
        }
        return level;
    }

    static int xpForLevel(int level) {
        if (level <= 1) {
            return 0;
        }
        int i = level - 2;
        return i < Static293.XP_TABLE.length ? Static293.XP_TABLE[i] : MAX_SKILL_XP;
    }

    // ---- panel (Swing, built on the event thread by RspsSidebar) -----------------------------------------------------

    /** XpPanel: the overall box and one XpInfoBox per trained skill, newest first when "Move recently trained skills to top". */
    static JPanel build(final Runnable rebuild) {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(ColorScheme.DARK_GRAY_COLOR);
        root.setBorder(new EmptyBorder(6, 6, 6, 6));
        JPanel layout = new JPanel();
        layout.setLayout(new BoxLayout(layout, BoxLayout.Y_AXIS));
        layout.setBackground(ColorScheme.DARK_GRAY_COLOR);
        root.add(layout, BorderLayout.NORTH);

        Skill total;
        List<Integer> shown = new ArrayList<Integer>();
        Skill[] snapshot = new Skill[SKILLS];
        synchronized (RspsXpTracker.class) {
            total = copyOf(overall);
            for (int i = 0; i < SKILLS; i++) {
                snapshot[i] = copyOf(skills[i]);
                if (skills[i].totalGained() > 0 && !(RspsHudConfig.bool(PLUGIN + ".hideMaxed") && skills[i].currentXp() >= xpForLevel(99))) {
                    shown.add(i);
                }
            }
        }
        if (total.totalGained() <= 0 || shown.isEmpty()) {
            JPanel error = new JPanel(new GridLayout(2, 1));
            error.setBackground(ColorScheme.DARK_GRAY_COLOR);
            error.setBorder(new EmptyBorder(50, 10, 0, 10));
            JLabel title = new JLabel("Exp trackers", SwingConstants.CENTER);
            title.setForeground(Color.WHITE);
            title.setFont(FontManager.getRunescapeBoldFont());
            JLabel text = new JLabel("<html><div style='text-align:center'>You have not gained experience yet.</div></html>", SwingConstants.CENTER);
            text.setForeground(Color.GRAY);
            text.setFont(FontManager.getRunescapeSmallFont());
            error.add(title);
            error.add(text);
            layout.add(error);
            return root;
        }
        if (RspsHudConfig.bool(PLUGIN + ".prioritizeRecentXpSkills")) {
            shown.sort((a, b) -> Long.compare(snapshot[b].lastUpdateOrder, snapshot[a].lastUpdateOrder));
        }

        JPanel overallPanel = new JPanel(new BorderLayout());
        overallPanel.setName("xpOverall");
        overallPanel.setBorder(new EmptyBorder(10, 10, 10, 10));
        overallPanel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        JLabel overallIcon = new JLabel(PANEL_ICON);
        JPanel overallInfo = new JPanel(new GridLayout(2, 1));
        overallInfo.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        overallInfo.setBorder(new EmptyBorder(0, 10, 0, 0));
        overallInfo.add(small(htmlLabel("Gained: ", format(total.totalGained()))));
        overallInfo.add(small(htmlLabel("Per hour: ", format(total.xpHr()))));
        overallPanel.add(overallIcon, BorderLayout.WEST);
        overallPanel.add(overallInfo, BorderLayout.CENTER);
        JPopupMenu overallMenu = new JPopupMenu();
        overallMenu.setBorder(new EmptyBorder(5, 5, 5, 5));
        overallMenu.add(item("Reset All", () -> {
            for (int i = 0; i < SKILLS; i++) {
                reset(i);
            }
        }));
        overallMenu.add(item("Reset All/hr", RspsXpTracker::resetAllPerHour));
        overallMenu.add(item("Pause All", () -> pauseAll(true)));
        overallMenu.add(item("Unpause All", () -> pauseAll(false)));
        overallPanel.setComponentPopupMenu(overallMenu);
        layout.add(overallPanel);

        for (int skill : shown) {
            layout.add(infoBox(skill, snapshot[skill], rebuild));
        }
        return root;
    }

    private static Skill copyOf(Skill s) {
        Skill c = new Skill();
        c.startXp = s.startXp;
        c.xpGainedSinceReset = s.xpGainedSinceReset;
        c.xpGainedBeforeReset = s.xpGainedBeforeReset;
        c.actions = s.actions;
        c.actionsSinceReset = s.actionsSinceReset;
        System.arraycopy(s.actionExps, 0, c.actionExps, 0, ACTION_HISTORY);
        c.actionsHistoryInitialized = s.actionsHistoryInitialized;
        c.skillTime = s.skillTime;
        c.lastChangeMillis = s.lastChangeMillis;
        c.paused = s.paused;
        c.compact = s.compact;
        c.lastUpdateOrder = s.lastUpdateOrder;
        return c;
    }

    /** XpInfoBox. */
    private static JPanel infoBox(final int skill, Skill s, final Runnable rebuild) {
        JPanel box = new JPanel(new BorderLayout());
        box.setName("xpBox." + SKILL_NAMES[skill]);
        box.setBorder(new EmptyBorder(5, 0, 0, 0));
        box.setBackground(ColorScheme.DARK_GRAY_COLOR);
        JPanel container = new JPanel(new BorderLayout());
        container.setBackground(ColorScheme.DARKER_GRAY_COLOR);

        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        JPanel stats = new JPanel(new GridLayout(2, 2));
        stats.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        stats.setBorder(new EmptyBorder(9, 2, 9, 2));
        for (int i = 1; i <= 4; i++) {
            String label = RspsHudConfig.get(PLUGIN + ".xpPanelLabel" + i);
            boolean actions = label != null && label.startsWith("ACTIONS");
            stats.add(small(actions && COMBAT[skill] ? "" : htmlLabel(labelName(label) + ": ", label(label, s))));
        }
        header.add(icon(skill, false, 35, 35), BorderLayout.WEST);
        header.add(stats, BorderLayout.CENTER);

        JPanel progressWrapper = new JPanel(new BorderLayout());
        progressWrapper.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        progressWrapper.setBorder(s.compact ? new EmptyBorder(5, 1, 5, 5) : new EmptyBorder(0, 7, 7, 7));
        int level = levelForXp((int) s.currentXp());
        int end = s.endLevelExp();
        ProgressBar bar = new ProgressBar((int) s.progress(), new Color(SKILL_COLORS[skill]));
        bar.left.setText("Lvl. " + level);
        bar.right.setText(end == MAX_SKILL_XP ? "200M" : "Lvl. " + (level + 1));
        bar.center.setText(s.paused ? "Paused" : barLabel(RspsHudConfig.get(PLUGIN + ".progressBarLabel"), s));
        if (s.paused) {
            bar.left.setForeground(Color.GRAY);
            bar.right.setForeground(Color.GRAY);
        }
        String tooltipLabel = RspsHudConfig.get(PLUGIN + ".progressBarTooltipLabel");
        String tip = barLabel(tooltipLabel, s) + " " + ("PERCENTAGE".equals(tooltipLabel) ? "of goal" : "till goal lvl");
        bar.setToolTipText(COMBAT[skill] ? "<html>" + tip + "</html>"
            : "<html>" + s.actions + " Actions done<br/>" + s.actionsHr() + " Actions/hr<br/>" + tip + "</html>");
        JLabel compactIcon = icon(skill, true, 25, 16);
        compactIcon.setVisible(s.compact);
        header.setVisible(!s.compact);
        progressWrapper.add(compactIcon, BorderLayout.WEST);
        progressWrapper.add(bar, BorderLayout.CENTER);
        container.add(header, BorderLayout.NORTH);
        container.add(progressWrapper, BorderLayout.SOUTH);

        JPopupMenu menu = new JPopupMenu();
        menu.setBorder(new EmptyBorder(5, 5, 5, 5));
        menu.add(item("Reset", () -> reset(skill)));
        menu.add(item("Reset others", () -> resetOthers(skill)));
        menu.add(item("Reset/hr", () -> resetPerHour(skill)));
        final boolean paused = s.paused;
        menu.add(item(paused ? "Unpause" : "Pause", () -> pause(skill, !paused)));
        // 12/21 XpInfoBox canvasItem: "Add to canvas" / "Remove from canvas".
        menu.add(item(onCanvas(skill) ? "Remove from canvas" : "Add to canvas", () -> {
            toggleCanvas(skill);
            rebuild.run();
        }));
        container.setComponentPopupMenu(menu);
        bar.setComponentPopupMenu(menu);
        MouseAdapter toggle = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    synchronized (RspsXpTracker.class) {
                        skills[skill].compact = !skills[skill].compact;
                    }
                    rebuild.run();
                }
            }
        };
        container.addMouseListener(toggle);
        bar.addMouseListener(toggle);
        box.add(container, BorderLayout.NORTH);
        return box;
    }

    private static JLabel icon(int skill, boolean small, int width, int height) {
        String file = SKILL_FILES[skill];
        BufferedImage image = ImageUtil.load((small ? "skill_icons_small/" : "skill_icons/") + (file == null ? "overall" : file) + ".png");
        JLabel label = new JLabel(image == null ? null : new ImageIcon(image));
        label.setPreferredSize(new Dimension(width, height));
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setVerticalAlignment(SwingConstants.CENTER);
        label.setToolTipText(SKILL_NAMES[skill]);
        return label;
    }

    private static JLabel small(String html) {
        JLabel label = new JLabel(html);
        label.setFont(FontManager.getRunescapeSmallFont());
        return label;
    }

    private static JMenuItem item(String text, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(e -> action.run());
        return item;
    }

    /** XpInfoBox.htmlLabel: the key in ColorScheme.LIGHT_GRAY_COLOR, the value white. */
    static String htmlLabel(String key, String value) {
        Color c = ColorScheme.LIGHT_GRAY_COLOR;
        return String.format("<html><body style='color:#%02x%02x%02x'>%s<span style='color:white'>%s</span></body></html>",
            c.getRed(), c.getGreen(), c.getBlue(), key, value);
    }

    /** net.runelite.client.ui.components.ProgressBar: background (61,56,49), the fill in the skill colour, three labels. */
    static final class ProgressBar extends JPanel {
        final JLabel left = new JLabel();
        final JLabel center = new JLabel();
        final JLabel right = new JLabel();
        private final int percentage;

        ProgressBar(int percentage, Color fill) {
            super(new GridLayout(1, 3));
            this.percentage = Math.max(0, Math.min(100, percentage));
            setBackground(new Color(61, 56, 49));
            setForeground(fill);
            setPreferredSize(new Dimension(100, 16));
            left.setFont(FontManager.getRunescapeSmallFont());
            left.setForeground(Color.WHITE);
            left.setBorder(new EmptyBorder(2, 5, 0, 0));
            right.setFont(FontManager.getRunescapeSmallFont());
            right.setForeground(Color.WHITE);
            right.setHorizontalAlignment(SwingConstants.RIGHT);
            right.setBorder(new EmptyBorder(2, 0, 0, 5));
            center.setFont(FontManager.getRunescapeSmallFont());
            center.setForeground(Color.WHITE);
            center.setHorizontalAlignment(SwingConstants.CENTER);
            center.setBorder(new EmptyBorder(2, 0, 0, 0));
            add(left);
            add(center);
            add(right);
        }

        @Override
        public void paint(Graphics g) {
            int top = (int) (getSize().width * (percentage / 100f));
            super.paint(g);
            g.setColor(getForeground());
            g.fillRect(0, 0, top, 16);
            super.paintComponents(g);
        }
    }
}
