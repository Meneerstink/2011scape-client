/**
 * N72 (owner 2026-10-16 "magic spellbook needs to exact same as osrs style layout options"): the client half of the OSRS spell
 * filters (RspsSpellFilters) for every spell of every book - which spells the filters hide (category bits stay the cache's; lacks
 * level / runes / requirements and the open menu are decided here), how the decision reaches the cache layout script 2059, and how a
 * probe run of the spell redraw script 21 tells runes from requirements.
 */
public final class RspsSpellFiltersRegressionTest {
    private static int assertions;

    private static final int FIRE_SURGE = (192 << 16) | 91;
    private static final int ICE_BARRAGE = (193 << 16) | 23;
    private static final int VENGEANCE = (430 << 16) | 37;

    public static void main(String[] args) {
        // Never the player's own prayer.properties / spellbook.properties: a fresh folder per run.
        System.setProperty("rsps.preferencesDir", new java.io.File(System.getProperty("java.io.tmpdir"), "rsps-filters-test-" + System.nanoTime()).getPath());
        // N72 (2026-10-31): OSRS script 2611's grid in the 184 x 240 top - the native thresholds (research report section 2).
        int[][] want = { // count -> columns, size (resizing on)
            {1, 3, 40}, {15, 3, 40}, {16, 4, 40}, {20, 4, 40}, {21, 4, 24}, {36, 4, 24}, {37, 5, 24}, {45, 5, 24}, {46, 6, 24}, {54, 6, 24}, {55, 7, 24}, {70, 7, 24},
        };
        for (int[] w : want) {
            int[] g = RspsSpellFilters.grid(w[0], 184, 240, true);
            check(g[0] == w[1] && g[2] == w[2], w[0] + " spells: " + g[0] + " columns of " + g[2] + " px, OSRS " + w[1] + " of " + w[2]);
            check(g[3] <= 5 * g[2] / 7 && g[4] <= g[3], w[0] + " spells: gaps " + g[3] + "," + g[4] + " within 5/7 of the icon and gapY <= gapX");
        }
        check(RspsSpellFilters.grid(28, 184, 240, false)[0] == 4 && RspsSpellFilters.grid(29, 184, 240, false)[0] == 4
            && RspsSpellFilters.grid(45, 184, 240, false)[0] == 5 && RspsSpellFilters.grid(70, 184, 240, false)[0] == 7, "resizing off: 4 columns up to 28, then (n + 8) / 9 within 4..7");
        // No overlap and nothing outside the book: every count of every 667 book (Standard 68, Lunar 52, Ancient 29) fits 184 x 240.
        for (int count = 1; count <= 70; count++) {
            for (boolean resize : new boolean[] {true, false}) {
                int[] g = RspsSpellFilters.grid(count, 184, 240, resize);
                int rowsUsed = g[1] * g[2] + (g[1] - 1) * g[4];
                check(g[5] <= 184 && rowsUsed <= 240, count + " spells (resize " + resize + "): grid " + g[5] + " x " + rowsUsed + " outside the 184 x 240 top");
                check(g[0] * g[1] >= count, count + " spells: " + g[0] + " x " + g[1] + " cells");
            }
        }
        reset();
        // Script 21 args: component, lit, dark, level, base-level flag, 4x rune + amount.
        RspsSpellFilters.enter(21, new int[] {FIRE_SURGE, 1, 2, 95, 0, 554, 10, 556, 7, 560, 1, 565, 1});
        RspsSpellFilters.enter(21, new int[] {ICE_BARRAGE, 1, 2, 94, 0, 555, 6, 565, 2, 560, 4, -1, 0});
        RspsSpellFilters.enter(21, new int[] {VENGEANCE, 1, 2, 94, 0, 557, 10, 9075, 4, 560, 2, -1, 0});
        check(RspsSpellFilters.args.size() == 3 && RspsSpellFilters.dirty.size() == 3, "every real spell redraw is remembered and marked for a probe");

        // SPELLBOOK-FILTER-OSRS (owner 2026-12-12): the game's "spell filtering" (off = every spell) ...
        Static581.statLevels[6] = 1;
        Static498.statBaseLevels[6] = 1;
        check(bits() == 0 && RspsSpellFilters.BIT_DISABLED == 18, "a new account: filtering enabled");
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_LEVEL, RspsSpellFilters.BIT_HIDE_RUNES);
        check(RspsSpellFilters.filtering() && RspsSpellFilters.hidden(FIRE_SURGE), "filtering enabled: lacks level crossed hides Fire Surge at Magic 1");
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_DISABLED, RspsSpellFilters.BIT_HIDE_LEVEL, RspsSpellFilters.BIT_HIDE_RUNES);
        check(!RspsSpellFilters.filtering() && !RspsSpellFilters.hidden(FIRE_SURGE), "filtering disabled: the crossed lines hide nothing");

        // ... and RuneLite's "spell reordering": a spell the player hid stays (dimmed) while reordering, else it is gone.
        RspsSpellbookEdit.isHidden(FIRE_SURGE); // loads the saved file first, so the test's own choice is not overwritten
        java.util.Map<Integer, java.util.Set<Integer>> savedHidden = new java.util.HashMap<>(RspsSpellbookEdit.hiddenSpells);
        RspsSpellbookEdit.hiddenSpells.clear();
        RspsSpellbookEdit.hiddenSpells.put(FIRE_SURGE >>> 16, new java.util.LinkedHashSet<>(java.util.Collections.singleton(FIRE_SURGE)));
        RspsSpellFilters.forcedVarp = 0;
        check(!RspsSpellbookEdit.reordering, "reordering starts off");
        check(RspsSpellFilters.hidden(FIRE_SURGE) && !RspsSpellFilters.hidden(ICE_BARRAGE), "not reordering: the hidden Fire Surge is gone, the rest stays");
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_DISABLED);
        check(RspsSpellFilters.hidden(FIRE_SURGE), "filtering disabled leaves the own Hide alone");
        RspsSpellbookEdit.reordering = true;
        check(!RspsSpellFilters.hidden(FIRE_SURGE), "reordering: the hidden Fire Surge shows");
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_LEVEL);
        check(RspsSpellFilters.hidden(FIRE_SURGE), "reordering: what the game's own filter keeps out stays out (RuneLite)");
        RspsSpellbookEdit.reordering = false;
        RspsSpellbookEdit.hiddenSpells.clear();
        RspsSpellbookEdit.hiddenSpells.putAll(savedHidden);

        // Lacks the Magic level (boosted level, base level when the spell's flag says so) - every book.
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_LEVEL);
        check(RspsSpellFilters.hidden(FIRE_SURGE) && RspsSpellFilters.hidden(ICE_BARRAGE) && RspsSpellFilters.hidden(VENGEANCE),
            "a level-1 account: lacks-level off hides Fire Surge, Ice Barrage and Vengeance");
        Static581.statLevels[6] = 99;
        Static498.statBaseLevels[6] = 99;
        check(!RspsSpellFilters.hidden(FIRE_SURGE), "99 Magic: Fire Surge shows");
        Static581.statLevels[6] = 90;
        check(!RspsSpellFilters.hidden(FIRE_SURGE), "OSRS 2619: a drained 99 (current 90) still shows Fire Surge - base AND current must be below");
        Static581.statLevels[6] = 99;
        Static498.statBaseLevels[6] = 90;
        check(!RspsSpellFilters.hidden(FIRE_SURGE), "a boosted 90 -> 99 shows Fire Surge");
        Static581.statLevels[6] = 90;
        check(RspsSpellFilters.hidden(FIRE_SURGE), "base and current 90: Fire Surge (95) hidden");
        Static581.statLevels[6] = 99;
        Static498.statBaseLevels[6] = 99;

        // OSRS 2614: faded while it can not be cast again, never above the player's level, every other spell untouched.
        check(RspsSpellFilters.recasting(VENGEANCE, RspsHudTimers.RECAST_VENGEANCE) && !RspsSpellFilters.recasting(VENGEANCE, RspsHudTimers.RECAST_HOME),
            "Vengeance fades on its own cooldown only");
        check(!RspsSpellFilters.recasting(FIRE_SURGE, 15) && !RspsSpellFilters.recasting(ICE_BARRAGE, 15), "no other spell fades");
        for (int home : new int[] {(192 << 16) | 24, (193 << 16) | 48, (430 << 16) | 39}) {
            check(RspsSpellFilters.recasting(home, RspsHudTimers.RECAST_HOME) && !RspsSpellFilters.recasting(home, 0), "home teleport of book " + (home >>> 16));
        }
        Static581.statLevels[6] = 80;
        check(!RspsSpellFilters.recasting(VENGEANCE, RspsHudTimers.RECAST_VENGEANCE), "below the level: not faded");
        Static581.statLevels[6] = 99;

        // Probe outcomes: lit marker = castable, dark after the rune counter = runes, dark without it = requirements.
        RspsSpellFilters.probing = true;
        RspsSpellFilters.probeRuneCount = false;
        RspsSpellFilters.probeOutcome = -1;
        RspsSpellFilters.enter(19, new int[] {554, FIRE_SURGE});
        check(RspsSpellFilters.probeRuneCount, "a rune-counter call inside the probe is seen");
        check(RspsSpellFilters.probeGraphic(21, RspsSpellFilters.PROBE_DARK), "the probe's graphic is swallowed (nothing drawn)");
        check(RspsSpellFilters.probeOutcome == RspsSpellFilters.LACKS_RUNES, "dark after the rune counter = lacks runes");
        RspsSpellFilters.probeOutcome = -1;
        RspsSpellFilters.probeRuneCount = false;
        RspsSpellFilters.probeGraphic(21, RspsSpellFilters.PROBE_DARK);
        check(RspsSpellFilters.probeOutcome == RspsSpellFilters.LACKS_REQUIREMENTS, "dark before any rune count = lacks requirements");
        RspsSpellFilters.probeOutcome = -1;
        RspsSpellFilters.probeGraphic(21, RspsSpellFilters.PROBE_LIT);
        check(RspsSpellFilters.probeOutcome == RspsSpellFilters.OK, "lit marker = castable");
        RspsSpellFilters.enter(21, new int[] {(192 << 16) | 99, 1, 2, 1, 0, -1, 0, -1, 0, -1, 0, -1, 0});
        check(!RspsSpellFilters.args.containsKey((192 << 16) | 99), "the probe's own script 21 run is not taken as real args");
        RspsSpellFilters.probing = false;
        check(!RspsSpellFilters.probeGraphic(21, 5), "outside a probe every graphic is applied");

        // Lacks runes / requirements filters.
        RspsSpellFilters.status.put(FIRE_SURGE, RspsSpellFilters.LACKS_RUNES);
        RspsSpellFilters.status.put(VENGEANCE, RspsSpellFilters.LACKS_REQUIREMENTS);
        RspsSpellFilters.status.put(ICE_BARRAGE, RspsSpellFilters.OK);
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_RUNES);
        check(RspsSpellFilters.hidden(FIRE_SURGE) && !RspsSpellFilters.hidden(VENGEANCE) && !RspsSpellFilters.hidden(ICE_BARRAGE),
            "lacks-runes off hides only the spells the rune counter fails");
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_REQUIREMENTS);
        check(!RspsSpellFilters.hidden(FIRE_SURGE) && RspsSpellFilters.hidden(VENGEANCE), "lacks-requirements off hides only those");
        // The two filters on their own (OSRS 2620 / 4131): a spell failing its requirements is asked about its runes separately.
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_RUNES);
        RspsSpellFilters.runesOk.put(VENGEANCE, false);
        check(RspsSpellFilters.hidden(VENGEANCE), "requirements failed AND no runes: hidden by lacks-runes alone");
        RspsSpellFilters.runesOk.put(VENGEANCE, true);
        check(!RspsSpellFilters.hidden(VENGEANCE), "requirements failed but runes in hand: lacks-runes does not hide it");
        RspsSpellFilters.runesOk.clear();
        RspsSpellFilters.forcedVarp = 0;
        check(!RspsSpellFilters.hidden(FIRE_SURGE) && !RspsSpellFilters.hidden(VENGEANCE), "all shown: nothing hidden");
        // OSRS 2614: a padlock when only a requirement is missing - the level and the runes are there.
        RspsSpellFilters.status.put(VENGEANCE, RspsSpellFilters.LACKS_REQUIREMENTS);
        RspsSpellFilters.runesOk.put(VENGEANCE, true);
        check(RspsSpellFilters.locked(VENGEANCE), "99 Magic, runes in hand, requirement missing: padlock");
        check(!RspsSpellFilters.locked(FIRE_SURGE) && !RspsSpellFilters.locked(ICE_BARRAGE), "no runes / castable: no padlock");
        RspsSpellFilters.runesOk.put(VENGEANCE, false);
        check(!RspsSpellFilters.locked(VENGEANCE), "requirement and runes missing: no padlock");
        RspsSpellFilters.runesOk.clear();
        // Filtering disabled: the fixed OSRS grids (script 6419) hold every spell of our books inside the 261 px tab.
        int[][] books = {{192, 68, 7, 0, 0}, {193, 29, 4, 20, 4}, {430, 52, 6, 6, 4}};
        for (int[] b : books) {
            int[] g = RspsSpellFilters.fixedGrid(b[0], b[1]);
            check(g[0] == b[2] && g[2] == 24 && g[3] == b[3] && g[4] == b[4], "book " + b[0] + ": " + java.util.Arrays.toString(g));
            check(g[0] * g[1] >= b[1] && g[5] <= 184 && g[8] + g[6] <= 261, "book " + b[0] + " fits the tab: " + java.util.Arrays.toString(g));
        }
        check(RspsSpellFilters.fixedGrid(430, 48)[4] == 5, "Lunar with OSRS' own 48 places keeps the OSRS gap of 5");
        // The 40 px art (OSRS params 599 / 600): lit and dark differ, a 667-only spell has none.
        check(RspsSprites.spellIcon(FIRE_SURGE, true) != 0 && RspsSprites.spellIcon(FIRE_SURGE, true) != RspsSprites.spellIcon(FIRE_SURGE, false)
            && RspsSprites.spellIcon(ICE_BARRAGE, true) != RspsSprites.spellIcon(VENGEANCE, true), "big icons per spell");
        check(RspsSprites.spellIcon((192 << 16) | 99, true) == 0, "Storm of Armadyl has no OSRS art");
        // SPELER-20261212-12: a selected spell (if_setoutline 2) has a black and a white edge, on the 40 px art too.
        int[] dot = new int[49];
        dot[24] = 0xFF123456;
        check(java.util.Arrays.equals(dot, RspsSprites.outline(dot, 7, 7, 0)), "not selected: the art as it is");
        int[] selected = RspsSprites.outline(dot, 7, 7, 2);
        check(selected[24] == 0xFF123456 && selected[25] == 0xFF000001 && selected[26] == 0xFFFFFFFF && selected[17] == 0xFF000001
            && selected[10] == 0xFFFFFFFF && selected[27] == 0 && dot[25] == 0, "selected: black, then white around the art");
        for (int book : new int[] {FIRE_SURGE, ICE_BARRAGE, VENGEANCE}) {
            check(edgePixels(book) > 40, "spell " + (book >>> 16) + ":" + (book & 0xFFFF) + " selected at 40 px: a visible white edge, " + edgePixels(book) + " px");
        }

        RspsSpellFilters.panelOpen = true;
        check(RspsSpellFilters.hidden(ICE_BARRAGE), "the open filter menu replaces the whole grid");
        RspsSpellFilters.panelOpen = false;

        // Layout script 2059: the category lookup (enum 727) of a hidden spell forces the array read to "hidden".
        RspsSpellFilters.forcedVarp = bits(RspsSpellFilters.BIT_HIDE_RUNES);
        int category = RspsSpellFilters.layoutCategory(2059, 727, FIRE_SURGE, -1);
        check(category == 0, "a hidden spell without a 667 category gets one, so the cache script reads its array");
        check(RspsSpellFilters.layoutArray(2059, 0) == 1, "... and that array read says hidden");
        check(RspsSpellFilters.layoutArray(2059, 0) == 0, "the next array read is the cache's own again");
        check(RspsSpellFilters.layoutCategory(2059, 727, ICE_BARRAGE, 3) == 3 && RspsSpellFilters.layoutArray(2059, 0) == 0,
            "a shown spell keeps its category and the 667 category filter decides");
        check(RspsSpellFilters.layoutCategory(2058, 727, FIRE_SURGE, 2) == 2, "other scripts' enum 727 lookups are untouched");
        check(RspsSpellFilters.layoutCategory(2059, 743, FIRE_SURGE, 1) == 1, "other enums in 2059 are untouched");
        check(Boolean.TRUE.equals(RspsSpellFilters.laidOut.get(FIRE_SURGE)), "the layout decision is remembered for the re-layout check");

        // OSRS menu texts (cache 2686 script 2603) and bits line up 1:1 with the server's SpellFilters actions 1-6.
        // N72 (owner 2026-10-22) added OSRS line 7, "Enable icon resizing (outside PvP areas)" (varbit 6548 -> bit 25).
        check(RspsSpellFilters.OPTIONS.length == 7 && RspsSpellFilters.OPTION_BITS.length == 7, "seven OSRS filter lines; 'Show spells you have hidden' went with N495");
        check(RspsSpellFilters.OPTIONS[6].equals("Enable icon resizing"), "owner 2026-10-31: resizing everywhere, no '(outside PvP areas)'");
        check(RspsSpellFilters.layoutCategory(2059, 727, (430 << 16) | 27, 2) == 0 && RspsSpellFilters.layoutCategory(2059, 727, (430 << 16) | 31, 2) == 0
            && RspsSpellFilters.layoutCategory(2059, 727, (430 << 16) | 32, 2) == 0, "OSRS: Energy Transfer, Stat Spy and Dream are Combat spells");
        check(RspsSpellFilters.OPTION_BITS[6] == RspsSpellFilters.BIT_ICON_RESIZING_OFF, "line 7 = icon resizing");
        check(RspsSpellFilters.OPTIONS[3].equals("Show spells you lack the Magic level to cast"), "OSRS text of the level filter");
        for (int i = 0; i < 6; i++) {
            check(RspsSpellFilters.OPTION_BITS[i] == RspsSpellFilters.BIT_HIDE_COMBAT + i, "line " + (i + 1) + " = server slot " + (i + 1) + " = bit " + (19 + i));
        }
        check(RspsSpellFilters.book(192)[1] == 97 && RspsSpellFilters.book(193)[1] == 54 && RspsSpellFilters.book(430)[1] == 66,
            "menu layers = book struct param 688 (735/736/737)");

        reset();
        dragAfterPrayerTab();
        reset();
        System.out.println("RspsSpellFiltersRegressionTest OK (" + assertions + " assertions)");
    }

    /**
     * Test client 2026-12-12: with the prayer tab opened before, a prayer's old rectangle lay under the mouse in the magic tab and the
     * drag became a cast; and the enchants that moved to the Jewellery Enchantments page stood loose between the spells.
     */
    private static void dragAfterPrayerTab() {
        Component[][] savedInterfaces = InterfaceList.interfaces;
        int savedTop = InterfaceManager.topLevelInterface;
        try {
            InterfaceList.interfaces = new Component[1200][];
            InterfaceList.interfaces[192] = new Component[110];
            for (int id : new int[] {24, 29, 41, 53, 61, 76, 88, 102}) {
                InterfaceList.interfaces[192][id] = component((192 << 16) | id, -1);
            }
            Component spell = InterfaceList.interfaces[192][24];
            Component prayers = component(RspsPrayerFilters.ICONS, -1);
            InterfaceList.interfaces[RspsPrayerFilters.ICONS >>> 16] = new Component[50];
            InterfaceList.interfaces[RspsPrayerFilters.ICONS >>> 16][RspsPrayerFilters.ICONS & 0xFFFF] = prayers;
            prayers.staticComponents = new Component[] {component(RspsPrayerFilters.ICONS, 0)};
            RspsSpellFilters.layoutSpells.add(spell.slot);
            RspsIconDrag.drawn.clear();
            RspsIconDrag.drawn(prayers.staticComponents[0], 550, 210);
            InterfaceManager.topLevelInterface = 192; // the magic tab is on screen, the prayer tab is not
            RspsSpellbookEdit.reordering = true;
            check(RspsIconDrag.at(560, 217, null) == null, "a prayer of the closed prayer tab is not under the mouse");
            RspsIconDrag.drawn(spell, 550, 205);
            check(RspsIconDrag.at(560, 217, null) == spell, "the spell is, also with the prayer tab opened before");
            RspsSpellbookEdit.reordering = false;
            check(RspsIconDrag.at(560, 217, null) == null, "not reordering: nothing to drag, the press is a cast");

            RspsSpellFilters.hideSubpageSpells(192);
            for (int id : RspsSpellFilters.SUBPAGE_SPELLS) {
                check(InterfaceList.interfaces[192][id].hidden, "enchant 192:" + id + " is only on the Jewellery Enchantments page");
            }
            check(!spell.hidden, "the book's own spells stay");
            InterfaceList.interfaces[192][29].hidden = false;
            RspsSpellFilters.layoutSpells.add((192 << 16) | 29);
            RspsSpellFilters.hideSubpageSpells(192);
            check(!InterfaceList.interfaces[192][29].hidden, "an enchant the cache layout does place is left alone");
        } finally {
            RspsIconDrag.drawn.clear();
            RspsSpellbookEdit.reordering = false;
            InterfaceManager.topLevelInterface = savedTop;
            InterfaceList.interfaces = savedInterfaces;
        }
    }

    private static Component component(int slot, int id) {
        Component c = new Component();
        c.slot = slot;
        c.id = id;
        c.width = 24;
        c.height = 24;
        return c;
    }

    /** White pixels the selected look adds to spell [hash]'s 40 px art. */
    private static int edgePixels(int hash) {
        try (java.io.InputStream in = RspsSprites.class.getResourceAsStream("/" + RspsSprites.spellFile(RspsSprites.spellIcon(hash, true)) + ".png")) {
            java.awt.image.BufferedImage png = javax.imageio.ImageIO.read(in);
            int w = png.getWidth();
            int h = png.getHeight();
            int[] art = png.getRGB(0, 0, w, h, null, 0, w);
            for (int i = 0; i < art.length; i++) {
                art[i] = (art[i] >>> 24) < 128 ? 0 : art[i] | 0xFF000000;
            }
            int[] selected = RspsSprites.outline(art, w, h, 2);
            int edge = 0;
            for (int i = 0; i < art.length; i++) {
                if (art[i] == 0 && selected[i] == 0xFFFFFFFF) {
                    edge++;
                }
            }
            return edge;
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static int bits(int... b) {
        int v = 0;
        for (int i : b) {
            v |= 1 << i;
        }
        return v;
    }

    private static void reset() {
        RspsSpellFilters.args.clear();
        RspsSpellFilters.status.clear();
        RspsSpellFilters.runesOk.clear();
        RspsSpellFilters.laidOut.clear();
        RspsSpellFilters.dirty.clear();
        RspsSpellFilters.layoutSpells.clear();
        RspsSpellFilters.probing = false;
        RspsSpellFilters.panelOpen = false;
        RspsSpellFilters.forceHide = false;
        RspsSpellFilters.forcedVarp = Integer.MIN_VALUE;
    }

    private static void check(boolean condition, String what) {
        assertions++;
        if (!condition) {
            throw new AssertionError(what);
        }
    }
}
