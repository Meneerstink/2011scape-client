import com.jagex.ClientProt;
import com.jagex.game.runetek6.config.vartype.TimedVarDomain;
import com.jagex.graphics.FontMetrics;
import com.jagex.graphics.Fonts;
import com.jagex.graphics.Toolkit;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * N482 (owner 2026-10-31: "we moeten de prayer filtering perfect krijgen", for all three books - Normal 30, Ancient Curses 20,
 * Ruinous Powers 24): OSRS prayer filtering on the 667 prayer tab (interface 271), plus RuneLite-style Hide / Unhide and moving.
 *
 * OSRS (Wiki "Prayer" > Prayer filtering; osrs-dumps rev241 scripts 907 / 547 / 3154 / 3156 / 3158 / 3308 / 3309, interface 541):
 * <ul>
 *   <li>the prayer tab stone's right-click "Enable prayer filtering" / "Disable prayer filtering" (548:135 fixed, 746:45 resizable);</li>
 *   <li>while filtering is enabled (the default, varbit 6579 = 0) a "Filters" button in the bottom row (the level on the left, the
 *       button on the right, script 3154) opens the "Prayer Filters" menu in the tab: the five "Show ..." lines (green tick = shown,
 *       red cross = hidden; the second line is grey and without effect while the first is ticked, script 2758); disabled: no
 *       button, the level in the middle, every prayer shown;</li>
 *   <li>the quick-prayer selection is never filtered (script 466).</li>
 * </ul>
 * RuneLite (Prayer plugin, PrayerReorder.java), which the OSRS players the owner compares with all run (PRAYER-FILTER-OSRS, owner
 * 2026-12-12 "trek de prayerbook filtering helemaal gelijk", 67 photos of his own client; replaces N494 / N495 / N497's one switch):
 * <ul>
 *   <li>the tab stone's second switch "Enable prayer reordering" / "Disable prayer reordering", a chat line for each;</li>
 *   <li>while reordering: every prayer shows (also the filtered ones), the hidden ones nearly see-through (opacity 200), a red haze over
 *       the whole tab, right-click "Hide" / "Unhide", and a drag (no Shift) SWAPS two prayers;</li>
 *   <li>otherwise every prayer keeps its own place: a hidden or filtered prayer leaves its place empty;</li>
 *   <li>the quick-prayer selection follows the player's order.</li>
 * </ul>
 * Our own: "Reset prayer layout" on the tab stone (RuneLite resets in its config), only while reordering; the 667 "Show stat
 * adjustments" bar does not exist in OSRS and stood where the OSRS grid has its last row: it opens from the prayer level now.
 *
 * State: the five OSRS choices and the master switch are the server's (varp 1376 bits 26-31, saved with the account, sent by
 * IF_BUTTON1 on 271:4); hidden prayers, order and "Show hidden prayers" are kept on this machine (prayer.properties beside
 * spellbook.properties), like RuneLite keeps its plugin config.
 *
 * The grid stays the cache's (scripts 1237 icons into 271:8, 1293 glows into 271:7, child id = the prayer's slot): this class
 * only moves and hides those children after every build, so every click, tooltip and glow still belongs to the prayer's own slot.
 * Every place below is inside the 190 x 261 tab, so it is the same in fixed and resizable, with or without Stretched Mode.
 */
public final class RspsPrayerFilters {

    static final int IFACE = 271;
    static final int ROOT = (IFACE << 16) | 4;
    static final int GRID = (IFACE << 16) | 5;
    static final int SCROLLBAR = (IFACE << 16) | 6;
    static final int GLOWS = (IFACE << 16) | 7;
    static final int ICONS = (IFACE << 16) | 8;
    static final int STATS = (IFACE << 16) | 9;
    static final int BOTTOM = IFACE << 16;
    /** The 667 line above the bottom row (sprite 851); OSRS has none. */
    static final int DIVIDER = (IFACE << 16) | 3;
    static final int LEVEL_ICON = (IFACE << 16) | 1;
    static final int LEVEL_TEXT = (IFACE << 16) | 2;
    static final int QUICK = (IFACE << 16) | 42;

    static final int TAB_FIXED = (548 << 16) | 135;
    static final int TAB_RESIZABLE = (746 << 16) | 45;

    static final int VARP = 1376;
    /** OSRS varbit 6579 prayer_hidefilterbutton: set = "Disable prayer filtering" chosen. */
    static final int BIT_DISABLED = 26;
    /** F1-F5 (OSRS varbits 6574-6578): set = the "Show ..." line is crossed. */
    static final int BIT_BLOCK_LOWER = 27;
    static final int BIT_ALLOW_COMBINED = 28;
    static final int BIT_BLOCK_HEALING = 29;
    static final int BIT_BLOCK_LEVEL = 30;
    static final int BIT_BLOCK_LOCKED = 31;

    static final int BOOK_VARBIT = 6840;
    static final int RUINOUS_VARBIT = 9930;
    static final int QUICK_VARC = 181;
    static final int KNIGHT_WAVES_VARBIT = 3909;
    static final int RIGOUR_VARBIT = 5451;
    static final int AUGURY_VARBIT = 5452;
    static final int DEFENCE = 1;
    static final int PRAYER = 5;

    static final int NORMAL = 0;
    static final int CURSES = 1;
    static final int RUINOUS = 2;
    static final String[] BOOK_NAMES = {"normal", "curses", "ruinous"};

    static final int ACTION_TAB = 1980;
    static final int ACTION_FILTERS = 1981;
    static final int ACTION_OPTION = 1982;
    static final int ACTION_HIDE = 1983;
    static final int ACTION_RESET = 1984;
    static final int ACTION_REORDER = 1985;
    static final int ACTION_STATS = 1986;
    private static final int LOW = 2000;

    /** OSRS script 3156 lines (menu slots 1-5). The owner's "Show prayers you have hidden" went with N495 (Enable = editing). */
    static final String[] OPTIONS = {
        "Show lower tiers of tiered prayers",
        "Show tiered prayers even if multi-skill prayers are available",
        "Show <col=ffffff>Rapid Healing</col> prayers",
        "Show prayers you lack the Prayer level to activate",
        "Show prayers you lack the requirements to activate",
    };
    static final int[] OPTION_BITS = {BIT_BLOCK_LOWER, BIT_ALLOW_COMBINED, BIT_BLOCK_HEALING, BIT_BLOCK_LEVEL, BIT_BLOCK_LOCKED};

    // ------------------------------------------------------------------------------------------------- the three books

    /** Prayer level per slot (the server's Prayer / AncientCurse / RuinousPrayer tables; OSRS param 1753). */
    static final int[][] LEVELS = {
        {1, 4, 7, 8, 9, 10, 13, 16, 19, 22, 25, 26, 27, 28, 31, 34, 35, 37, 40, 43, 44, 45, 46, 49, 52, 60, 65, 70, 74, 77},
        {50, 50, 52, 54, 56, 59, 62, 65, 68, 71, 74, 76, 78, 80, 82, 84, 86, 89, 92, 95},
        {60, 61, 62, 63, 65, 66, 67, 69, 71, 72, 74, 75, 77, 78, 80, 82, 84, 86, 87, 88, 89, 90, 91, 92},
    };

    /**
     * The next tier (OSRS param 1760; -1 none). Normal: the OSRS chains on our 30 (Thick Skin > Rock Skin > Steel Skin > Chivalry >
     * Piety, the same for Strength / Attack; Eagle Eye > Rigour and Mystic Might > Augury as we have no Deadeye / Mystic Vigour).
     * Curses: none (owner 2026-10-31 18:0x: Saps and Leeches stay). Ruinous: the OSRS cache's three (Ancient Strength > Decimate,
     * Ancient Sight > Annihilate, Ancient Will > Vaporise).
     */
    static final int[][] NEXT = {
        {5, 6, 7, 11, 12, 13, 14, 15, -1, -1, -1, 20, 21, 25, 25, 25, -1, -1, -1, -1, 28, 29, -1, -1, -1, 27, -1, -1, -1, -1},
        {-1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1},
        {-1, 15, 16, 17, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1},
    };

    /** OSRS param 1759, the multi-skill class: Chivalry, Piety, Rigour, Augury. */
    static boolean multi(int book, int slot) {
        return book == NORMAL && (slot == 25 || slot == 27 || slot == 28 || slot == 29);
    }

    /** OSRS param 1758, "Rapid Healing": Rapid Restore, Rapid Heal and (owner 2026-10-31) Rapid Renewal; Ruinous Rejuvenation. */
    static boolean healing(int book, int slot) {
        return book == NORMAL ? slot == 8 || slot == 9 || slot == 26 : book == RUINOUS && slot == 0;
    }

    /**
     * Whether the player lacks a requirement other than the Prayer level (OSRS "lacks the requirements"), only those that exist
     * here (owner 2026-10-31): Chivalry / Piety the Knight Waves (varbit 3909 = 8, server Prayers.knightWavesRefusal) and Defence 65 /
     * 70; Rigour / Augury their scroll (5451 / 5452, server PrayerScrolls) and Defence 70. The Curses are unlocked before the book can
     * be chosen; Ruinous has none yet (N490 will add Desert Treasure II + the book here).
     */
    static boolean lacksRequirements(int book, int slot) {
        if (book != NORMAL) {
            return false;
        }
        int defence = Static498.statBaseLevels[DEFENCE];
        switch (slot) {
            case 25:
                return varbit(KNIGHT_WAVES_VARBIT) < 8 || defence < 65;
            case 27:
                return varbit(KNIGHT_WAVES_VARBIT) < 8 || defence < 70;
            case 28:
                return varbit(RIGOUR_VARBIT) == 0 || defence < 70;
            case 29:
                return varbit(AUGURY_VARBIT) == 0 || defence < 70;
            default:
                return false;
        }
    }

    static boolean lacksLevel(int book, int slot) {
        return Static498.statBaseLevels[PRAYER] < LEVELS[book][slot];
    }

    /** OSRS script 10154: a prayer the player could use (base level + requirements; points and boosts do not count). */
    static boolean available(int book, int slot) {
        return !lacksLevel(book, slot) && !lacksRequirements(book, slot);
    }

    /** OSRS prayer_passfilter (rev241 script 3309) on our books. */
    static boolean passes(int book, int slot) {
        if (bit(BIT_BLOCK_HEALING) && healing(book, slot)) {
            return false;
        }
        if (bit(BIT_BLOCK_LEVEL) && lacksLevel(book, slot)) {
            return false;
        }
        if (bit(BIT_BLOCK_LOCKED) && lacksRequirements(book, slot)) {
            return false;
        }
        if (bit(BIT_BLOCK_LOWER)) {
            boolean combined = bit(BIT_ALLOW_COMBINED);
            int next = NEXT[book][slot];
            for (int guard = 0; guard < 10 && next != -1; guard++) {
                if ((combined || multi(book, next) == multi(book, slot)) && available(book, next)) {
                    return false;
                }
                next = NEXT[book][next];
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------------------ state

    /** Tests: the varp instead of the live one (null = live; every int is a valid value, bit 31 alone is Integer.MIN_VALUE). */
    static Integer forcedVarp;

    static int varp() {
        if (forcedVarp != null) {
            return forcedVarp;
        }
        TimedVarDomain vars = TimedVarDomain.instance;
        return vars == null || VARP >= vars.varValues.length ? 0 : vars.varValues[VARP];
    }

    static boolean bit(int b) {
        return (varp() & (1 << b)) != 0;
    }

    /** Tests: varbit values instead of the live ones. */
    static Map<Integer, Integer> forcedVarbits;

    static int varbit(int id) {
        if (forcedVarbits != null) {
            return forcedVarbits.getOrDefault(id, 0);
        }
        return TimedVarDomain.instance == null ? 0 : TimedVarDomain.instance.getVarBitValue(id);
    }

    /** OSRS: the filters work and the Filters button is there ("Disable prayer filtering" not chosen). */
    static boolean filtering() {
        return !bit(BIT_DISABLED);
    }

    /** RuneLite PrayerReorder.reordering: Hide / Unhide and dragging are on. Not saved; a new client starts with it off. */
    static boolean reordering;

    static int book() {
        if (varbit(BOOK_VARBIT) == 0) {
            return NORMAL;
        }
        return varbit(RUINOUS_VARBIT) == 1 ? RUINOUS : CURSES;
    }

    static boolean quickSelect() {
        return Static511.varcs != null && QUICK_VARC < Static511.varcs.length && Static511.varcs[QUICK_VARC] != 0;
    }

    /** Menu line [i] shows the tick (the line's bit is clear). */
    static boolean optionTicked(int i) {
        return !bit(OPTION_BITS[i]);
    }

    /** OSRS script 2758: the second line is grey (no effect) while the first is ticked. */
    static boolean optionGrey(int i) {
        return i == 1 && !bit(BIT_BLOCK_LOWER);
    }

    static boolean panelOpen;
    static int lastVarp = Integer.MIN_VALUE;
    static int lastBook = -1;
    static int lastPrayerBase = -1;
    static int lastDefenceBase = -1;
    static int lastUnlocks = -1;
    static boolean lastQuick;
    static int lastStatsTop = Integer.MIN_VALUE;
    static boolean dirty = true;

    /** Per book: the player's order (slots) and hidden prayers. */
    static final Map<Integer, List<Integer>> order = new HashMap<>();
    static final Map<Integer, Set<Integer>> hiddenSlots = new HashMap<>();
    private static boolean loaded;

    /** Where the cache put each grid child (a rebuilt child is a new object, so a new entry). */
    static final Map<Component, int[]> nativePlace = new WeakHashMap<>();
    /** What this class changed, to give it back. */
    static final Set<Component> hiddenByUs = Collections.newSetFromMap(new IdentityHashMap<>());
    static final Set<Component> dimmedByUs = Collections.newSetFromMap(new IdentityHashMap<>());

    /** Our own components (CC children appended to 271:4). */
    static final List<Component> ours = new ArrayList<>();
    static Component filtersButton;
    /** Over the prayer level: opens the 667 stat adjustments (their bar is not in the OSRS tab). */
    static Component levelArea;
    static final Component[] optionRows = new Component[OPTIONS.length];
    static final Component[] optionHighlights = new Component[OPTIONS.length];
    /** N504: whether the prayer book was on screen last frame (the menu is laid out again when it comes back). */
    static boolean lastShown;
    static long clickedAt;
    static int clickedRow = -1;

    private RspsPrayerFilters() {
    }

    static boolean userHidden(int book, int slot) {
        load();
        Set<Integer> set = hiddenSlots.get(book);
        return set != null && set.contains(slot);
    }

    /** Every slot of [book] in the player's order: the place in this list is the place in the grid (RuneLite rebuildPrayers). */
    static List<Integer> places(int book, int count) {
        load();
        List<Integer> base = new ArrayList<>();
        for (int slot = 0; slot < count; slot++) {
            base.add(slot);
        }
        return RspsSpellbookEdit.ordered(base, order.get(book));
    }

    /** Whether the prayer of [slot] shows: all of them while reordering, else what OSRS lets through and the player did not hide. */
    static boolean shows(int book, int slot) {
        return reordering || (!filtering() || passes(book, slot)) && !userHidden(book, slot);
    }

    /** The slots on screen in the player's order (the places between them stay empty). */
    static List<Integer> shownSlots(int book, int count) {
        List<Integer> out = new ArrayList<>();
        for (Integer slot : places(book, count)) {
            if (slot < LEVELS[book].length && shows(book, slot)) {
                out.add(slot);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------------ main loop

    /** The prayer tooltip (cache script 1160 -> 1163 on 271:49) and the icon it belongs to (N498). */
    static final int TOOLTIP = (IFACE << 16) | 49;
    static final int TOOLTIP_SCRIPT = 1163;
    static int tooltipSlot = -1;
    static boolean tooltipCheck;
    /** Cache script 1237 rebuilt the icons: a tooltip shown then lost its icon's mouse-leave (cache script 40). */
    static boolean iconsRebuilt;
    static final int TOOLTIP_CLEAR_SCRIPT = 41;
    /** varc 1052: 1 = "Show stat adjustments" is open (cache scripts 1698 / 1704); 0 after closing, -1 after every login. */
    static final int STATS_VARC = 1052;

    /** ScriptRunner: a script starts. The grid builders mark the layout for redoing; a prayer tooltip is checked after it ran. */
    static void enter(int scriptId, int[] vars) {
        // 5264 centres the star and the points at the cache place (after a stat update): ours go back beside the Filters button.
        if (scriptId == 1237 || scriptId == 1293 || scriptId == 1388 || scriptId == 1717 || scriptId == 5264) {
            dirty = true;
        }
        if (scriptId == 1237) {
            iconsRebuilt = true;
        }
        if (scriptId == TOOLTIP_SCRIPT && vars != null && vars.length > 2 && vars[2] == TOOLTIP) {
            tooltipSlot = vars[0] == ICONS ? vars[1] : -1;
            tooltipCheck = true;
        }
    }

    static boolean statsShown() {
        return Static511.varcs != null && STATS_VARC < Static511.varcs.length && Static511.varcs[STATS_VARC] == 1;
    }

    /** The stat-adjustments panel is shut (not opening or closing either: cache script 1702 grows it from 19 to 63 px). */
    static boolean statsClosed() {
        Component stats = InterfaceList.list(STATS);
        return !statsShown() && (stats == null || stats.height <= STATS_BAR_HEIGHT);
    }

    static final int STATS_BAR_HEIGHT = 19;

    /** [c]'s top in the coordinates of the interface the prayer tab is drawn in (every layer's scroll taken off). */
    static int absY(Component c) {
        int y = 0;
        for (int guard = 0; c != null && guard < 32; guard++) {
            y += c.y;
            if (c.layer == -1) {
                break;
            }
            Component parent = InterfaceList.list(c.layer);
            if (parent != null) {
                y -= parent.scrollY;
            }
            c = parent;
        }
        return y;
    }

    /**
     * N498 (owner 2026-10-31 20:1x / 20:5x): the cache puts the tooltip of a prayer UNDER the icon and only flips it when it leaves the
     * tab, so for the bottom row it lay over the stat adjustments and the Filters button. Any part of it below the prayer area (the top
     * of the stat-adjustments bar, open or closed) puts it ABOVE the icon instead - every book, every row.
     */
    static void tooltip() {
        if (iconsRebuilt) {
            // N498 breaktest: a book switch / stat-adjustments toggle while a tooltip showed left it on screen for good (the old icon's
            // mouse-leave never comes). The cache's own clear (script 41: children gone, varc 2 = 0); hovering shows it again.
            iconsRebuilt = false;
            Component tip = InterfaceList.list(TOOLTIP);
            if (tip != null && tip.staticComponents != null && tip.staticComponents.length > 0 || tip != null && tip.dynamicComponents != null && tip.dynamicComponents.length > 0) {
                HookRequest hook = new HookRequest();
                hook.arguments = new Object[] {TOOLTIP_CLEAR_SCRIPT, TOOLTIP};
                ScriptRunner.executeHookInner(hook);
                tooltipCheck = false;
                return;
            }
        }
        if (!tooltipCheck) {
            return;
        }
        tooltipCheck = false;
        Component tip = InterfaceList.list(TOOLTIP);
        Component iconLayer = InterfaceList.list(ICONS);
        Component root = InterfaceList.list(ROOT);
        if (tip == null || tip.hidden || iconLayer == null || root == null || tooltipSlot < 0 || iconLayer.staticComponents == null
            || tooltipSlot >= iconLayer.staticComponents.length || tip.layer == -1) {
            return;
        }
        Component icon = iconLayer.staticComponents[tooltipSlot];
        Component stats = InterfaceList.list(STATS);
        if (icon == null) {
            return;
        }
        // The stat-adjustments bar (271:9: the "Show / Hide stat adjustments" strip, with the panel above it when open), else the bottom row.
        int limit = stats != null && !stats.hidden ? absY(stats) : absY(root) + ROW_Y;
        int tipTop = absY(tip);
        if (tipTop + tip.height <= limit) {
            return;
        }
        int iconTop = absY(icon);
        Component layer = InterfaceList.list(tip.layer);
        int layerTop = layer == null ? 0 : absY(layer) - layer.scrollY;
        int want = Math.max(layer == null ? 0 : layer.scrollY, iconTop - 2 - tip.height - layerTop);
        if (tip.originalY != want) {
            tip.originalY = want;
            InterfaceManager.resizeAndReposition(tip);
            InterfaceManager.redraw(tip);
            trace("tooltip slot " + tooltipSlot + " above its icon (y " + want + ", limit " + limit + ")");
        }
    }

    /** N491: the prayer tab icon of both gameframes (548:144 fixed, 746:29 resizable; 667 sprite 1823). */
    static final int[] TAB_ICONS = {(548 << 16) | 144, (746 << 16) | 29};
    static final int PRAYER_TAB_SPRITE = 1823;

    /**
     * N491 (owner 2026-10-31 + photo): with the Ruinous Powers book the prayer tab shows the purple OSRS icon (OSRS script 907:
     * sideicons_interface,56 for prayerbook 1 = sprite 4834, here scaled to the 22 x 22 of the 667 icon); Normal and Curses keep the
     * 667 star.
     */
    static void tabIcon() {
        int ruinousIcon = RspsSprites.osrs("ruinous-tab");
        int want = book() == RUINOUS ? ruinousIcon : PRAYER_TAB_SPRITE;
        for (int hash : TAB_ICONS) {
            int iface = hash >>> 16;
            if (InterfaceList.interfaces == null || iface >= InterfaceList.interfaces.length || InterfaceList.interfaces[iface] == null) {
                continue;
            }
            Component c = InterfaceList.list(hash);
            if (c != null && (c.graphic == PRAYER_TAB_SPRITE || c.graphic == ruinousIcon) && c.graphic != want) {
                c.graphic = want;
                InterfaceManager.redraw(c);
            }
        }
    }

    /** Main loop, after the hook queue ran (top level, no script running). */
    static void afterHooks() {
        tabIcon();
        if (InterfaceList.list(ROOT) == null) {
            return;
        }
        int now = varp();
        int book = book();
        int prayer = Static498.statBaseLevels[PRAYER];
        int defence = Static498.statBaseLevels[DEFENCE];
        int unlocks = varbit(KNIGHT_WAVES_VARBIT) | varbit(RIGOUR_VARBIT) << 8 | varbit(AUGURY_VARBIT) << 9;
        boolean quick = quickSelect();
        if (now != lastVarp || book != lastBook || prayer != lastPrayerBase || defence != lastDefenceBase || unlocks != lastUnlocks || quick != lastQuick) {
            if (book != lastBook && lastBook != -1 || quick && !lastQuick) {
                panelOpen = false; // OSRS 3156(null): a new book or the quick selection closes the menu
            }
            if (!filtering()) {
                panelOpen = false; // OSRS 3154: "Disable prayer filtering" closes it too
            }
            lastVarp = now;
            lastBook = book;
            lastPrayerBase = prayer;
            lastDefenceBase = defence;
            lastUnlocks = unlocks;
            lastQuick = quick;
            dirty = true;
        }
        // N492: the stat-adjustments bar gets its new place a frame after the cache scripts ran (1698 / 1704): the rows follow it.
        Component stats = InterfaceList.list(STATS);
        int statsTop = stats == null ? Integer.MIN_VALUE : absY(stats) * 4 + (statsShown() ? 2 : 0) + (statsClosed() ? 1 : 0);
        if (statsTop != lastStatsTop) {
            lastStatsTop = statsTop;
            dirty = true;
        }
        // N504 (owner 2026-11-01, bug 20261101-000111): the open Prayer Filters menu stays open while another tab is shown - it is part
        // of the prayer tab, so it is hidden with the tab and is there again when the tab comes back (10-22 the problem was the menu
        // over another tab, which cannot happen this way). Only a new book or the quick-prayer selection closes it (above).
        boolean shown = RspsSpellFilters.bookShown(IFACE);
        if (panelOpen && shown && !lastShown) {
            dirty = true; // back on screen: lay the menu out again
        }
        lastShown = shown;
        if (dirty) {
            dirty = false;
            layout();
        }
        tooltip();
        hover();
    }

    /** Hidden and moved children of the cache grid, the bottom row, the menu. */
    static void layout() {
        Component iconLayer = InterfaceList.list(ICONS);
        Component glowLayer = InterfaceList.list(GLOWS);
        if (iconLayer == null || glowLayer == null) {
            return;
        }
        int book = book();
        boolean quick = quickSelect();
        // Only the quick-prayer selection is the cache's own grid (OSRS 466), in the player's order (RuneLite).
        boolean on = !quick;
        if (!on) {
            panelOpen = false;
        }
        // The stat-adjustments panel (667) takes the bottom of the tab while it is open: then the cache's own rows; else OSRS.
        boolean osrs = on && statsClosed();
        Component[] icons = iconLayer.staticComponents;
        Component[] glows = glowLayer.staticComponents;
        Component quickLayer = InterfaceList.list(QUICK);
        Component[] cells = quick && quickLayer != null ? quickLayer.staticComponents : null;
        int count = icons == null ? 0 : Math.min(icons.length, LEVELS[book].length);
        for (int i = 0; i < count; i++) {
            remember(icons[i]);
            remember(glows != null && i < glows.length ? glows[i] : null);
            remember(cells != null && i < cells.length ? cells[i] : null);
        }
        if (osrs) {
            fullGrid();
        }
        List<Integer> places = places(book, count);
        int[] rows = osrs ? null : rows(icons, count, quick);
        for (int place = 0; place < places.size(); place++) {
            int slot = places.get(place);
            Component icon = icons[slot];
            Component glow = glows != null && slot < glows.length ? glows[slot] : null;
            if (icon == null) {
                continue;
            }
            boolean hide = on && (panelOpen || !shows(book, slot));
            setHidden(icon, hide);
            setHidden(glow, hide);
            if (osrs) {
                int x = GRID_X + place % COLUMNS * STEP;
                int y = GRID_Y + place / COLUMNS * STEP;
                put(icon, x + 2, y + 2);
                put(glow, x, y);
            } else {
                int dy = rows == null ? 0 : rows[place];
                moveTo(icon, icons[place], dy);
                if (glow != null && glows != null && place < glows.length) {
                    moveTo(glow, glows[place], dy);
                }
                if (cells != null && slot < cells.length && place < cells.length && cells[slot] != null) {
                    moveTo(cells[slot], cells[place]);
                }
            }
            setDimmed(icon, on && reordering && userHidden(book, slot));
        }
        InterfaceManager.redraw(iconLayer);
        InterfaceManager.redraw(glowLayer);
        decorate(on, osrs, book);
        trace("layout book=" + BOOK_NAMES[book] + " on=" + on + " osrs=" + osrs + " filtering=" + filtering() + " reordering=" + reordering + " quick=" + quick
            + " panel=" + panelOpen + " varp=0x" + Integer.toHexString(varp()) + " shown=" + (on ? shownSlots(book, count).toString() : "all"));
    }

    /**
     * The OSRS grid (interface 541, script 547): container 182 x 252 at 4,9 of the tab, buttons 34 x 34 every 37 px, five a row, the
     * icon 30 x 30 in the middle. These are the same spots inside 271:5 (2 px down).
     */
    static final int COLUMNS = 5;
    static final int STEP = 37;
    static final int GRID_X = 4;
    static final int GRID_Y = 9 - 2;

    /** 271:5 to the bottom of the tab: the cache script (1698) ends it above the stat-adjustments bar, through the last OSRS row. */
    static void fullGrid() {
        Component grid = InterfaceList.list(GRID);
        if (grid != null && (grid.originalHeight != TAB_HEIGHT - 2 || grid.resizeModeY != 0)) {
            grid.originalHeight = TAB_HEIGHT - 2;
            grid.resizeModeY = 0;
            grid.scrollY = 0;
            InterfaceManager.resizeAndReposition(grid);
            InterfaceManager.redraw(grid);
        }
    }

    static void put(Component c, int x, int y) {
        if (c != null && (c.originalX != x || c.originalY != y)) {
            c.originalX = x;
            c.originalY = y;
            InterfaceManager.resizeAndReposition(c);
            InterfaceManager.redraw(c);
        }
    }

    static void remember(Component c) {
        if (c != null && !nativePlace.containsKey(c)) {
            nativePlace.put(c, new int[] {c.originalX, c.originalY});
        }
    }

    /**
     * N492 (owner 2026-10-31 20:5x "alles past, geen scrollen"): the Curses / Ruinous grid has no scrollbar (cache script 1704), so with
     * "Show stat adjustments" open the 24 Ruinous prayers (5 rows of the cache's 36 px) reached under the bar. Then the rows close up so
     * the last one ends above the bar: per place the y shift (null = the cache's own rows). Normal scrolls (cache), the 20 Curses fit.
     */
    static int[] rows(Component[] icons, int shownCount, boolean quick) {
        Component stats = InterfaceList.list(STATS);
        Component iconLayer = InterfaceList.list(ICONS);
        if (quick || shownCount < 1 || icons == null || stats == null || iconLayer == null || !statsShown() || varbit(BOOK_VARBIT) == 0) {
            return null;
        }
        int[] first = nativePlace.get(icons[0]);
        int[] last = shownCount - 1 < icons.length ? nativePlace.get(icons[shownCount - 1]) : null;
        if (first == null || last == null) {
            return null;
        }
        int limit = absY(stats) - (absY(iconLayer) - iconLayer.scrollY) - ROW_GAP;
        int height = icons[0].originalHeight;
        if (last[1] + height <= limit || last[1] <= first[1]) {
            return null;
        }
        double factor = Math.max(0.5, (limit - height - first[1]) / (double) (last[1] - first[1]));
        int[] out = new int[icons.length];
        for (int place = 0; place < icons.length; place++) {
            int[] at = nativePlace.get(icons[place]);
            out[place] = at == null ? 0 : (int) Math.round(first[1] + (at[1] - first[1]) * factor) - at[1];
        }
        trace("rows close up above the stat adjustments: limit " + limit + ", factor " + String.format("%.3f", factor));
        return out;
    }

    /** The space kept between the last row and the stat-adjustments bar. */
    static final int ROW_GAP = 3;

    /** [c] to the cache place of [placeOf]. */
    static void moveTo(Component c, Component placeOf) {
        moveTo(c, placeOf, 0);
    }

    /** [c] to the cache place of [placeOf], [dy] lower (N492: negative = closer rows). */
    static void moveTo(Component c, Component placeOf, int dy) {
        int[] at = placeOf == null ? null : nativePlace.get(placeOf);
        if (at == null) {
            at = nativePlace.get(c);
        }
        if (at != null && (c.originalX != at[0] || c.originalY != at[1] + dy)) {
            c.originalX = at[0];
            c.originalY = at[1] + dy;
            InterfaceManager.resizeAndReposition(c);
            InterfaceManager.redraw(c);
        }
    }

    static void setHidden(Component c, boolean hide) {
        if (c == null) {
            return;
        }
        if (hide && !c.hidden) {
            c.hidden = true;
            hiddenByUs.add(c);
            InterfaceManager.redraw(c);
        } else if (!hide && hiddenByUs.remove(c)) {
            c.hidden = false;
            InterfaceManager.redraw(c);
        }
    }

    /** RuneLite PrayerReorder: a hidden prayer shown while reordering, setOpacity(200). */
    static final int DIMMED = 200;

    static void setDimmed(Component c, boolean dim) {
        if (dim && c.transparency != DIMMED) {
            c.transparency = DIMMED;
            dimmedByUs.add(c);
            InterfaceManager.redraw(c);
        } else if (!dim && dimmedByUs.remove(c)) {
            c.transparency = 0;
            InterfaceManager.redraw(c);
        }
    }

    static void setStaticHidden(int hash, boolean hide) {
        Component c = InterfaceList.list(hash);
        setHidden(c, hide);
    }

    // ------------------------------------------------------------------------------------------------------------- UI

    static final int WIDTH = 190;
    static final int TAB_HEIGHT = 261;
    /** OSRS 541:bottom: the last 28 px of the tab; the level and the 18 px Filters button in its middle. */
    static final int ROW_HEIGHT = 28;
    static final int ROW_Y = TAB_HEIGHT - ROW_HEIGHT;
    static final int BUTTON_HEIGHT = 18;
    /** RuneLite PrayerReorder.createWarning: the whole tab red, setOpacity(220). */
    static final int WARNING_COLOUR = 0xff0000;
    static final int WARNING_TRANSPARENCY = 220;

    /** Our components out of 271:4 again. */
    static void clearOurs(Component root) {
        if (root.staticComponents != null && !ours.isEmpty()) {
            List<Component> keep = new ArrayList<>();
            for (Component c : root.staticComponents) {
                if (c != null && !ours.contains(c)) {
                    keep.add(c);
                }
            }
            Component[] left = keep.isEmpty() ? null : keep.toArray(new Component[0]);
            for (int i = 0; left != null && i < left.length; i++) {
                left[i].id = i;
            }
            root.staticComponents = root.dynamicComponents = left;
        }
        ours.clear();
        filtersButton = null;
        levelArea = null;
        for (int i = 0; i < OPTIONS.length; i++) {
            optionRows[i] = null;
            optionHighlights[i] = null;
        }
    }

    static void decorate(boolean on, boolean osrs, int book) {
        Component root = InterfaceList.list(ROOT);
        if (root == null) {
            return;
        }
        clearOurs(root);
        Component stats = InterfaceList.list(STATS);
        if (!on) {
            hiddenByUs.remove(stats); // the quick-prayer selection: cache script 1717 hides the bar itself
            hiddenByUs.remove(InterfaceList.list(SCROLLBAR));
            InterfaceManager.redraw(root);
            return;
        }
        setStaticHidden(GRID, false);
        // The menu replaces the grid: its scrollbar and the stat adjustments go while it is open (no overlap).
        setStaticHidden(SCROLLBAR, panelOpen);
        setStaticHidden(STATS, panelOpen || osrs);
        setStaticHidden(DIVIDER, true);
        // OSRS script 3154: the level box is 24 + parawidth("99 / 99") wide (icon left, text from 24); Filters = its label + 14. Two
        // boxes: three equal gaps. Filtering disabled: no button, the level in the middle.
        int levelWidth = LEVEL_TEXT_X + RspsFilterUi.textWidth("99 / 99", RspsFilterUi.FONT_P12, 43);
        int buttonWidth = RspsFilterUi.buttonWidth("Filters");
        int gap = filtering() ? (WIDTH - buttonWidth - levelWidth) / 3 : (WIDTH - levelWidth) / 2;
        Component bottom = InterfaceList.list(BOTTOM);
        Component levelIcon = InterfaceList.list(LEVEL_ICON);
        Component levelText = InterfaceList.list(LEVEL_TEXT);
        if (bottom != null && bottom.originalHeight != ROW_HEIGHT) {
            bottom.originalHeight = ROW_HEIGHT;
            InterfaceManager.resizeAndReposition(bottom);
        }
        int by = (ROW_HEIGHT - BUTTON_HEIGHT) / 2;
        if (levelIcon != null && levelText != null) {
            RspsFilterUi.place(levelIcon, gap, by, levelIcon.originalWidth, levelIcon.originalHeight);
            RspsFilterUi.place(levelText, gap + LEVEL_TEXT_X, by, levelText.originalWidth, levelText.originalHeight);
            InterfaceManager.redraw(levelIcon);
            InterfaceManager.redraw(levelText);
        }
        levelArea = RspsFilterUi.create(root, Component.TYPE_RECTANGLE, ours);
        RspsFilterUi.place(levelArea, gap, ROW_Y + by, levelWidth, BUTTON_HEIGHT);
        levelArea.transparency = 255;
        levelArea.hasHook = true;
        if (filtering()) {
            filtersButton = RspsFilterUi.button(root, ours, "Filters", WIDTH - gap - buttonWidth, ROW_Y + by, buttonWidth, panelOpen);
        }
        if (panelOpen) {
            menu(root);
        }
        if (reordering) {
            Component warning = RspsFilterUi.create(root, Component.TYPE_RECTANGLE, ours);
            RspsFilterUi.place(warning, 0, 0, WIDTH, TAB_HEIGHT);
            warning.colour = WARNING_COLOUR;
            warning.filled = true;
            warning.transparency = WARNING_TRANSPARENCY;
        }
        InterfaceManager.redraw(root);
    }

    static final int LEVEL_TEXT_X = 24;

    /**
     * OSRS 3156 / 3158 / 6067: a 180 wide stone panel, the title "Prayer Filters" in its 28 px top, one row per line: max(25, lines * 11
     * + 3) high (the second OSRS line wraps over three lines), grey with the pale tick while it has no effect (OSRS 2758).
     */
    static void menu(Component root) {
        FontMetrics metrics = Toolkit.active == null ? null : Fonts.metrics(RspsFilterUi.FONT, Toolkit.active);
        int[] rowHeights = new int[OPTIONS.length];
        int body = 0;
        for (int i = 0; i < OPTIONS.length; i++) {
            int lines = metrics == null ? 1 : Math.max(1, metrics.paraHeight(OPTIONS[i], Sprites.nameIcons, RspsFilterUi.MENU_WIDTH - 30));
            rowHeights[i] = Math.max(25, lines * 11 + 3);
            body += rowHeights[i];
        }
        int height = RspsFilterUi.TITLE_HEIGHT + body;
        int x = (WIDTH - RspsFilterUi.MENU_WIDTH) / 2;
        int y = (TAB_HEIGHT - height) / 2; // OSRS 541:filtermenu_container: in the middle of the tab
        RspsFilterUi.panel(root, ours, "Prayer Filters", x, y, RspsFilterUi.MENU_WIDTH, height);
        int rowY = y + 26;
        for (int i = 0; i < OPTIONS.length; i++) {
            boolean grey = optionGrey(i);
            Component[] row = RspsFilterUi.row(root, ours, OPTIONS[i], x, rowY, RspsFilterUi.MENU_WIDTH, rowHeights[i],
                grey ? "radio-neutral" : optionTicked(i) ? "radio-tick" : "radio-cross", grey ? RspsFilterUi.GREY : RspsFilterUi.ORANGE);
            optionHighlights[i] = row[0];
            optionRows[i] = row[1];
            rowY += rowHeights[i];
        }
    }

    /** OSRS 3652 / 3653 / 835: rows light up under the mouse (not a grey row), a click 210 for 800 ms, the button label white. */
    static void hover() {
        RspsFilterUi.hoverLabel(filtersButton);
        long now = System.currentTimeMillis();
        for (int i = 0; i < OPTIONS.length; i++) {
            RspsFilterUi.light(optionHighlights[i], optionRows[i], !optionGrey(i), clickedRow == i && now - clickedAt < 800);
        }
    }

    // ------------------------------------------------------------------------------------------------- menu + clicks

    static boolean isPrayer(Component c) {
        return c != null && c.id != -1 && c.slot == ICONS;
    }

    /**
     * N519: cache script 1388 gives only the 15x15 checkboxes on 271:42 Select/Deselect + onOp 2290. Script 1237
     * draws separate 30x30 icons on 271:8 and deliberately gives them no ops in quick mode. The icon's centre lies
     * outside its checkbox, so clicking the prayer yielded only Cancel, also before N482. Use the original checkbox
     * as the menu target: its own label, hook, child index and server events remain authoritative.
     */
    static Component quickMenuComponent(Component c) {
        if (!quickSelect() || !isPrayer(c)) {
            return c;
        }
        Component quick = InterfaceList.list(QUICK);
        if (quick == null || quick.hidden || quick.staticComponents == null || c.id >= quick.staticComponents.length) {
            return null;
        }
        Component cell = quick.staticComponents[c.id];
        return cell == null || cell.hidden ? null : cell;
    }

    /** InterfaceManager.addMiniMenuOptions: the tab-stone ops, the Filters button, the menu rows, Hide / Unhide. */
    static boolean addOptions(Component component) {
        if (component == null) {
            return false;
        }
        if (component.id == -1 && (component.slot == TAB_FIXED || component.slot == TAB_RESIZABLE)) {
            // Added first = listed lower: "Prayer", the game's switch, RuneLite's switch, our reset.
            if (reordering) {
                MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, "Reset prayer layout", ACTION_RESET + LOW, true, -1, "", 0L, false);
            }
            MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, reordering ? "Disable prayer reordering" : "Enable prayer reordering",
                ACTION_REORDER + LOW, true, -1, "", 0L, false);
            MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, filtering() ? "Disable prayer filtering" : "Enable prayer filtering",
                ACTION_TAB + LOW, true, -1, "", 0L, false);
            return false;
        }
        if (levelArea != null && component == levelArea) {
            MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, statsShown() ? "Hide stat adjustments" : "Show stat adjustments",
                ACTION_STATS, true, -1, "", 0L, false);
            return true;
        }
        if (filtersButton != null && component == filtersButton) {
            MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, "Prayer Filters", ACTION_FILTERS, true, -1, "", 0L, false);
            return true;
        }
        for (int i = 0; i < optionRows.length; i++) {
            if (optionRows[i] != null && component == optionRows[i]) {
                if (!optionGrey(i)) {
                    MiniMenu.addEntryInner(false, -1, i + 1, component.id, component.slot, "Change", ACTION_OPTION, true, -1, "", 0L, false);
                }
                return true;
            }
        }
        if (ours.contains(component)) {
            return true; // the panel itself: no options, nothing beneath it
        }
        if (isPrayer(component) && reordering && !quickSelect() && !panelOpen) {
            int book = book();
            String verb = userHidden(book, component.id) ? "Unhide" : "Hide";
            MiniMenu.addEntryInner(false, -1, component.id, component.id, component.slot, verb, ACTION_HIDE + LOW, true, -1, component.opBase == null ? "" : component.opBase, 0L, false);
        }
        return false;
    }

    /** MiniMenu action dispatch (action without the low-priority offset). */
    static boolean handle(int action, long v1) {
        if (action == ACTION_TAB) {
            send(0);
            return true;
        }
        if (action == ACTION_REORDER) {
            reordering = !reordering;
            dirty = true;
            ChatHistory.add(0, 0, "", "", "", "Prayer book reordering is now " + (reordering ? "enabled." : "disabled."));
            return true;
        }
        if (action == ACTION_STATS) {
            toggleStats();
            return true;
        }
        if (action == ACTION_FILTERS) {
            panelOpen = !panelOpen;
            dirty = true;
            return true;
        }
        if (action == ACTION_OPTION) {
            int line = (int) v1 - 1;
            if (line < 0 || line >= OPTIONS.length || optionGrey(line)) {
                return true;
            }
            clickedRow = line;
            clickedAt = System.currentTimeMillis();
            RspsFilterUi.clickSound(); // OSRS prayer_filtertoggle_op 3157
            send(line + 1);
            return true;
        }
        if (action == ACTION_RESET) {
            reset(book());
            return true;
        }
        if (action == ACTION_HIDE) {
            int book = book();
            int slot = (int) v1;
            load();
            Set<Integer> set = hiddenSlots.computeIfAbsent(book, k -> new LinkedHashSet<>());
            if (!set.remove(slot)) {
                set.add(slot);
            }
            save();
            dirty = true;
            return true;
        }
        return false;
    }

    static final int STATS_SCRIPT = 1701;

    /** The bar's own click (271:12 onOp, cache script 1701); its timer (1702) only runs on a bar that is there. */
    static void toggleStats() {
        panelOpen = false;
        setStaticHidden(STATS, false);
        HookRequest hook = new HookRequest();
        hook.arguments = new Object[] {STATS_SCRIPT};
        ScriptRunner.executeHookInner(hook);
        dirty = true;
    }

    static void send(int slot) {
        if (MainLogicManager.step != 11) {
            return;
        }
        ClientMessage message = ClientMessage.create(ClientProt.IF_BUTTON1, ServerConnection.GAME.isaac);
        ClientMessage.addComponentData(ROOT, -1, message, slot);
        ServerConnection.GAME.send(message);
        trace("send 271:4 slot=" + slot);
    }

    /** N497: [book]'s order and hidden prayers back to the cache's (the other books keep theirs; the five filters stay). */
    static void reset(int book) {
        load();
        order.remove(book);
        hiddenSlots.remove(book);
        save();
        dirty = true;
        trace("reset " + BOOK_NAMES[book]);
    }

    // ------------------------------------------------------------------------------------------------- moving

    /** A dragged prayer was dropped on [target] (both slots of the open book): they change places (RuneLite setPrayerOrder / swap). */
    static void drop(int moved, int target) {
        int book = book();
        Component iconLayer = InterfaceList.list(ICONS);
        int count = iconLayer == null || iconLayer.staticComponents == null ? LEVELS[book].length : Math.min(iconLayer.staticComponents.length, LEVELS[book].length);
        List<Integer> all = places(book, count);
        int from = all.indexOf(moved);
        int to = all.indexOf(target);
        if (from < 0 || to < 0 || from == to) {
            return;
        }
        Collections.swap(all, from, to);
        order.put(book, all);
        save();
        dirty = true;
        trace("swapped " + BOOK_NAMES[book] + " slot " + moved + " and " + target);
    }

    /** Whether dragging is on for the grid now (reordering, the grid on screen, no menu, no quick selection). */
    static boolean editable() {
        return reordering && !quickSelect() && !panelOpen && InterfaceList.list(ICONS) != null && RspsSpellFilters.bookShown(IFACE);
    }

    // ------------------------------------------------------------------------------------------------- storage

    static File file() {
        return new File(RspsOverlayLayout.file().getParentFile(), "prayer.properties");
    }

    static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File file = file();
        if (!file.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            p.load(in);
        } catch (IOException ignored) {
            return;
        }
        for (int book = 0; book < BOOK_NAMES.length; book++) {
            List<Integer> o = slots(p.getProperty(BOOK_NAMES[book] + ".order"), LEVELS[book].length);
            if (!o.isEmpty()) {
                order.put(book, o);
            }
            List<Integer> h = slots(p.getProperty(BOOK_NAMES[book] + ".hidden"), LEVELS[book].length);
            if (!h.isEmpty()) {
                hiddenSlots.put(book, new LinkedHashSet<>(h));
            }
        }
    }

    static List<Integer> slots(String value, int count) {
        List<Integer> out = new ArrayList<>();
        if (value == null) {
            return out;
        }
        for (String s : value.split(",")) {
            try {
                int slot = Integer.parseInt(s.trim());
                if (slot >= 0 && slot < count && !out.contains(slot)) {
                    out.add(slot);
                }
            } catch (NumberFormatException ignored) {
                // a hand-edited entry: skipped
            }
        }
        return out;
    }

    static void save() {
        Properties p = new Properties();
        for (int book = 0; book < BOOK_NAMES.length; book++) {
            if (order.containsKey(book)) {
                p.setProperty(BOOK_NAMES[book] + ".order", join(order.get(book)));
            }
            if (hiddenSlots.containsKey(book)) {
                p.setProperty(BOOK_NAMES[book] + ".hidden", join(hiddenSlots.get(book)));
            }
        }
        File file = file();
        File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            return;
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            p.store(out, "78 client: prayer order and hidden prayers per book (slots), N482");
        } catch (IOException ignored) {
            // not saved: it still holds for this session
        }
    }

    static String join(Iterable<Integer> values) {
        StringBuilder sb = new StringBuilder();
        for (Integer v : values) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(v);
        }
        return sb.toString();
    }

    static void trace(String line) {
        System.out.println("[prayerfilters] " + line);
    }
}
