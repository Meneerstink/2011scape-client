import com.jagex.game.runetek6.config.vartype.TimedVarDomain;
import com.jagex.graphics.Font;
import com.jagex.graphics.FontMetrics;
import com.jagex.graphics.Fonts;
import com.jagex.graphics.Sprite;
import com.jagex.graphics.Toolkit;
import java.awt.Rectangle;

/**
 * RUNELITE-PLUGINS-12/08: RuneLite's Status Bars (net.runelite.client.plugins.statusbars, enabledByDefault = false): "Draws status
 * bars next to players inventory showing current HP & Prayer and healing amounts". StatusBarsOverlay (OverlayLayer.ABOVE_WIDGETS)
 * finds the side panel (fixed: Toplevel.SIDE_PANELS) and draws the left bar 20 px left of it and the right bar against its right
 * edge, both 4 px lower than its top, 20 x 252 px (BarRenderer: black 150-alpha background, the fill from the bottom with a 1 px
 * border, a counter in RuneScape Small when "Show counters" is on). "Hide after combat delay" 0 = always shown.
 * <p>
 * Here the side panel is the newest-updated tab slot of the gameframe (548:204-222 fixed, 746:90-108 resizable, the slots
 * InterfaceDestination opens the tabs in). Values: Hitpoints = stat 3 current / base, Prayer = varp 2382 (whole points) / base
 * prayer level, Run energy = the client's run energy (0-100), Special attack = varp 300 / 10. Bar colours are RuneLite's
 * (StatusBarsOverlay HEALTH_COLOR, POISONED_COLOR, VENOMED_COLOR, PRAYER_COLOR, ACTIVE_PRAYER_COLOR, ENERGY_COLOR,
 * SPECIAL_ATTACK_COLOR). Restore preview (12/17): Hitpoints from the server's food heals; prayer / run energy restores not yet.
 */
public final class RspsStatusBars {

    static final String PLUGIN = "statusbars";

    static final String[] MODES = {"DISABLED", "HITPOINTS", "PRAYER", "RUN_ENERGY", "SPECIAL_ATTACK", "WARMTH"};
    static final String[] MODE_NAMES = {"Disabled", "Hitpoints", "Prayer", "Run Energy", "Special Attack", "Warmth"};

    private static final int BACKGROUND = 0x96000000;
    private static final int HEALTH_COLOR = 0x7DE12300;
    private static final int POISONED_COLOR = 0x96009100;
    private static final int VENOMED_COLOR = 0x96004100;
    private static final int PRAYER_COLOR = 0xAF32C8C8;
    private static final int ACTIVE_PRAYER_COLOR = 0xE139FFBA;
    private static final int ENERGY_COLOR = 0xDCC7AE00;
    private static final int SPECIAL_ATTACK_COLOR = 0xC3039900;

    private static final int HEIGHT = 252;
    private static final int WIDTH = 20;
    private static final int BORDER_SIZE = 1;
    private static final int OFFSET_LEFT_X = 20;
    private static final int OFFSET_Y = -4;
    private static final int MIN_ICON_AND_COUNTER_WIDTH = 16;
    private static final int COUNTER_ICON_HEIGHT = 18;
    private static final int SKILL_ICON_HEIGHT = 35;
    /** The bar icons: RuneLite uses the orb icons (hitpoints, walk, special) and the prayer skill icon; here the client's own stats-tab icons. */
    private static final int ICON_HITPOINTS = 203;
    private static final int ICON_PRAYER = 201;
    private static final int ICON_RUN = 204;
    private static final int ICON_SPECIAL = 197;

    private static final int FIXED_ROOT = 548;
    private static final int FIXED_TAB_FIRST = 204;
    private static final int FIXED_TAB_LAST = 222;
    private static final int RESIZABLE_ROOT = 746;
    private static final int RESIZABLE_TAB_FIRST = 90;
    private static final int RESIZABLE_TAB_LAST = 108;

    private static final int STAT_HITPOINTS = 3;
    private static final int STAT_PRAYER = 5;
    private static final int PRAYER_POINTS_VARP = RspsPkHotkeys.PRAYER_POINTS_VARP;
    private static final int SPECIAL_VARP = 300;

    /** Last time (ms) the player was in combat, for "Hide after combat delay". */
    private static long lastCombat;

    private RspsStatusBars() {
    }

    /** InterfaceManager, after the interface tree (RuneLite OverlayLayer.ABOVE_WIDGETS). */
    static void draw() {
        if (Toolkit.active == null || PlayerEntity.self == null || RspsCinematic.active || !RspsHudConfig.enabled(PLUGIN)
                || !com.jagex.core.constants.MainLogicStep.isAtGameScreen(MainLogicManager.step)) {
            return;
        }
        if (!shown()) {
            return;
        }
        Rectangle side = sidePanel();
        if (side == null) {
            return;
        }
        int y = side.y - OFFSET_Y;
        bar(RspsHudConfig.get(PLUGIN + ".leftBarMode"), side.x - OFFSET_LEFT_X, y);
        bar(RspsHudConfig.get(PLUGIN + ".rightBarMode"), side.x + side.width, y);
    }

    /** StatusBarsPlugin.checkStatusBars: hideAfterCombatDelay 0 = always; else shown while in combat and that many ticks after. */
    private static boolean shown() {
        int delayTicks = RspsHudConfig.integer(PLUGIN + ".hideAfterCombatDelay");
        if (delayTicks <= 0) {
            return true;
        }
        if (RspsHudOpponent.npcIndex() >= 0 || RspsHudOpponent.playerIndex() >= 0) {
            lastCombat = System.currentTimeMillis();
        }
        return lastCombat > 0 && System.currentTimeMillis() - lastCombat <= delayTicks * 600L;
    }

    private static void bar(String mode, int x, int y) {
        int[] values = values(mode);
        if (values == null) {
            return;
        }
        int max = values[0];
        int current = values[1];
        int fill = values[2];
        int filled = barHeight(max, current, HEIGHT);
        Toolkit.active.fillRect(x, y, WIDTH, HEIGHT, BACKGROUND);
        if (filled > 2 * BORDER_SIZE) {
            Toolkit.active.fillRect(x + BORDER_SIZE, y + BORDER_SIZE + (HEIGHT - filled), WIDTH - 2 * BORDER_SIZE, filled - 2 * BORDER_SIZE, fill);
        }
        if (RspsHudConfig.bool(PLUGIN + ".enableRestorationBars")) {
            restore(mode, x, y, max, current);
        }
        boolean icon = RspsHudConfig.bool(PLUGIN + ".enableSkillIcon") && WIDTH >= MIN_ICON_AND_COUNTER_WIDTH;
        if (icon) {
            Sprite sprite = RspsSprites.sprite(values[3]);
            if (sprite != null) {
                sprite.render(x + WIDTH / 2 - sprite.getWidth() / 2, y + 4);
            }
        }
        if (RspsHudConfig.bool(PLUGIN + ".enableCounter") && WIDTH >= MIN_ICON_AND_COUNTER_WIDTH) {
            Font font = Fonts.p11 != null ? Fonts.p11 : RspsHud.font();
            FontMetrics metrics = Fonts.p11Metrics != null ? Fonts.p11Metrics : RspsHud.metrics();
            if (font != null) {
                String text = Integer.toString(current);
                int textWidth = metrics == null ? text.length() * 5 : metrics.stringWidth(text);
                int tx = x + WIDTH / 2 - textWidth / 2;
                int ty = y + (icon ? SKILL_ICON_HEIGHT : COUNTER_ICON_HEIGHT);
                font.render(text, tx + 1, ty + 1, 0, 0xFF000000);
                font.render(text, tx, ty, 0, 0xFFFFFFFF);
            }
        }
    }

    /** {max, current, colour, icon sprite} for a bar mode, or null when nothing is drawn (Disabled, Warmth outside Wintertodt, unknown). */
    static int[] values(String mode) {
        if ("HITPOINTS".equals(mode)) {
            int base = Static498.statBaseLevels[STAT_HITPOINTS];
            if (base <= 0) {
                return null;
            }
            int dot = RspsHudTimers.dotState();
            int colour = dot == 2 ? VENOMED_COLOR : dot == 1 ? POISONED_COLOR : HEALTH_COLOR;
            return new int[]{base, Math.max(0, Static581.statLevels[STAT_HITPOINTS]), colour, ICON_HITPOINTS};
        }
        if ("PRAYER".equals(mode)) {
            int base = Static498.statBaseLevels[STAT_PRAYER];
            int points = varp(PRAYER_POINTS_VARP);
            if (base <= 0 || points < 0) {
                return null;
            }
            return new int[]{base, points, anyPrayerActive() ? ACTIVE_PRAYER_COLOR : PRAYER_COLOR, ICON_PRAYER};
        }
        if ("RUN_ENERGY".equals(mode)) {
            return new int[]{100, Static703.runEnergy, ENERGY_COLOR, ICON_RUN};
        }
        if ("SPECIAL_ATTACK".equals(mode)) {
            int spec = varp(SPECIAL_VARP);
            return spec < 0 ? null : new int[]{100, spec / 10, SPECIAL_ATTACK_COLOR, ICON_SPECIAL};
        }
        return null; // DISABLED; WARMTH only in Wintertodt, which this server does not have
    }

    /** RUNELITE-PLUGINS-12/17: StatusBarsOverlay HEAL_COLOR (255,112,6,150) and BarRenderer OVERHEAL_COLOR (216,255,139,150). */
    private static final int HEAL_COLOR = 0x96FF7006;
    private static final int OVERHEAL_COLOR = 0x96D8FF8B;
    private static final int INVENTORY = 679;

    /** Item id -> Hitpoints it heals (whole levels, as the server heals), sent by the server (`heal|id:hp,...`, server Foods). */
    private static final java.util.Map<Integer, Integer> HEALS = new java.util.concurrent.ConcurrentHashMap<Integer, Integer>();

    static void handleHeals(String rest) {
        for (String pair : rest.split(",")) {
            int colon = pair.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            try {
                HEALS.put(Integer.parseInt(pair.substring(0, colon)), Integer.parseInt(pair.substring(colon + 1)));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /**
     * StatusBarsOverlay.getRestoreValue: the top menu entry (menu closed) on an inventory item; its heal in Hitpoints (the server sends
     * what Foods really heals this player). Only Hitpoints yet: prayer and run energy restores are a later point.
     */
    static int restoreValue(String mode) {
        if (!"HITPOINTS".equals(mode) || MiniMenu.open) {
            return 0;
        }
        MiniMenuEntryInner top = MiniMenu.topEntry;
        // rb 05-12 measured on a shark: v2 = the slot (0), v3 = the interface hash (679 << 16) - RuneLite param0 / param1.
        if (top == null || top.objId < 0 || (top.v3 >>> 16) != INVENTORY) {
            return 0;
        }
        Integer heal = HEALS.get(top.objId);
        return heal == null ? 0 : heal;
    }

    /** BarRenderer.renderRestore. */
    private static void restore(String mode, int x, int y, int max, int current) {
        int heal = restoreValue(mode);
        if (heal <= 0) {
            return;
        }
        int filledCurrent = barHeight(max, current, HEIGHT);
        int filledHeal = barHeight(max, heal, HEIGHT);
        int fillY;
        int fillHeight;
        int colour = HEAL_COLOR;
        if (filledHeal + filledCurrent > HEIGHT) {
            colour = OVERHEAL_COLOR;
            fillY = y + BORDER_SIZE;
            fillHeight = HEIGHT - filledCurrent - BORDER_SIZE;
        } else {
            fillY = y + BORDER_SIZE + HEIGHT - (filledCurrent + filledHeal);
            fillHeight = filledHeal;
        }
        if (fillHeight > 0) {
            Toolkit.active.fillRect(x + BORDER_SIZE, fillY, WIDTH - 2 * BORDER_SIZE, fillHeight, colour);
        }
    }

    /** BarRenderer.getBarHeight. */
    static int barHeight(int base, int current, int size) {
        double ratio = (double) current / base;
        if (ratio >= 1) {
            return size;
        }
        return (int) Math.round(ratio * size);
    }

    private static boolean anyPrayerActive() {
        for (int i = 0; i < 50; i++) {
            if (RspsPrayerModel.state(i) == 1) {
                return true;
            }
        }
        return false;
    }

    private static int varp(int id) {
        try {
            return TimedVarDomain.instance == null ? -1 : TimedVarDomain.instance.getVarValueInt(id);
        } catch (RuntimeException unknown) {
            return -1;
        }
    }

    /** The side panel: the newest-updated tab slot of the current gameframe (as DeadmanSkullHud.sidePanelBounds). */
    static Rectangle sidePanel() {
        boolean fixed = InterfaceManager.getWindowMode() == com.jagex.core.constants.WindowMode.FIXED;
        int root = fixed ? FIXED_ROOT : RESIZABLE_ROOT;
        int first = fixed ? FIXED_TAB_FIRST : RESIZABLE_TAB_FIRST;
        int last = fixed ? FIXED_TAB_LAST : RESIZABLE_TAB_LAST;
        Component newest = null;
        for (int child = first; child <= last; child++) {
            Component slot = InterfaceList.getComponent((root << 16) | child, -1);
            if (slot == null || slot.hidden || slot.rectangle < 0 || slot.rectangle >= InterfaceManager.rectangles.length) {
                continue;
            }
            if (newest == null || slot.lastUpdate > newest.lastUpdate) {
                newest = slot;
            }
        }
        if (newest == null) {
            return null;
        }
        Rectangle r = InterfaceManager.rectangles[newest.rectangle];
        return r == null || r.width <= 0 || r.height <= 0 ? null : r;
    }
}
