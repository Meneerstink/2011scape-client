import com.jagex.core.util.TimeUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The loot beams of Ground Items (RuneLite 1.13.10 Lootbeam: Light / Modern) and of the plugin-hub plugin Loot Beams Deluxe (miccou,
 * BSD-2, e381141a; copyright notice in {@link RspsBeamRecipe}). SPELER-20261212-5: the same OSRS models and animations as RuneLite
 * shows, as objects in the scene ({@link RspsDeluxeBeam}), instead of lines drawn over it.
 * <p>Which tile gets which beam is decided in RspsHudGroundItems.buildTile ({@link #resolve} = the donor's TierResolver); this class
 * starts, changes and removes the effects (BeamManager + LootBeamsDeluxePlugin: fanfare, preview tile). While Loot Beams Deluxe is on
 * it replaces the Ground Items beam, so a tile never carries two.
 */
final class RspsLootBeams {

    static final String PLUGIN = "lootbeamsdeluxe";
    /** BeamStyle / FanfareStyle names, in the order of RspsBeamRecipe.STYLES / FANFARES. */
    static final String[] STYLES = {"LIGHT", "MODERN", "FIRE", "ELECTRIC", "CLOUD", "SMOKE", "MIASMA", "MOKHAIOTL", "LEVEL_UP_FIREWORKS", "SHADES",
        "QUEST_CAPE_UFO", "KREE_TORNADO", "SUN_KERIS", "YAMA_SHADOW", "ELEMENTAL_FRAGMENT"};
    static final String[] STYLE_NAMES = {"Light", "Modern", "Fire", "Electric", "Cloud", "Smoke", "Miasma", "Mokhaiotl glow", "Level up fireworks",
        "Dancing shade", "Quest cape", "Kree'arra tornado", "Sun keris spec", "Yama shadow", "Elemental fragment"};
    static final String[] FANFARES = {"LIGHTNING", "RISING_COLUMN", "TROPHY_TELEPORT", "DRAKAN_INCINERATE", "REVENANT_HEAL", "YAMA_METEOR",
        "YAMA_FLAME", "YAMA_SHADOW_STOMP", "BLOOD_TORVA"};
    static final String[] FANFARE_NAMES = {"Lightning strike", "Rising column", "Trophy teleport", "Drakan incinerate", "Revenant heal", "Yama meteor",
        "Yama flame", "Yama shadow stomp", "Blood torva"};
    static final String[] TIER_STYLES = with(STYLES, "DEFAULT");
    static final String[] TIER_STYLE_NAMES = with(STYLE_NAMES, "Same as default");
    static final String[] TIER_FANFARES = with(FANFARES, "OFF", "DEFAULT");
    static final String[] TIER_FANFARE_NAMES = with(FANFARE_NAMES, "Off", "Same as default");
    static final String[] PRICE_MODES = {"GRAND_EXCHANGE", "HIGH_ALCHEMY", "HIGHEST"};
    static final String[] PRICE_MODE_NAMES = {"Grand Exchange", "High Alchemy", "Highest"};
    static final String[] OWNERSHIPS = {"SYNC", "ALL", "TAKEABLE", "DROPS"};
    static final String[] OWNERSHIP_NAMES = {"Ground Items", "All", "Takeable", "Drops"};
    static final String[] DIRECTIONS = {"NORTH", "EAST", "SOUTH", "WEST"};
    static final String[] DIRECTION_NAMES = {"North", "East", "South", "West"};
    static final int TIERS = 8;
    /** LootBeamsDeluxeConfig tierNValue / BeamColor / SecondaryColor defaults. */
    static final int[] TIER_VALUES = {20_000, 100_000, 500_000, 1_000_000, 5_000_000, 10_000_000, 50_000_000, 100_000_000};
    static final String[] TIER_BEAM = {"ff66b2ff", "ff99ff99", "ff00e5d0", "ffffb000", "ffff6040", "ffff66e0", "ffb266ff", "fff5f5f5"};
    static final String[] TIER_SECONDARY = {"ff99ccff", "ffccffcc", "ff66fff0", "ffffd066", "ffff9980", "ffff99ec", "ffd1a6ff", "fffff0b0"};

    /** BeamManager.FANFARE_TIMEOUT_TICKS: the beam shows after this long even when the fanfare never reported its end. */
    private static final long FANFARE_TIMEOUT_MS = 12 * 600L;
    /** Items that were already lying there (map load, login, plugin switched on) get no fanfare. */
    private static final long SUPPRESS_MS = 1200L;

    private RspsLootBeams() {
    }

    private static String[] with(String[] values, String... first) {
        String[] all = new String[first.length + values.length];
        System.arraycopy(first, 0, all, 0, first.length);
        System.arraycopy(values, 0, all, first.length, values.length);
        return all;
    }

    static boolean active() {
        return RspsHudConfig.enabled(PLUGIN);
    }

    // ---- what a tile shows (TierResolver) ---------------------------------------------------------------------------------

    /** One tile's outcome: the beam, its colours and the fanfare a fresh drop gets (null = none). */
    static final class Resolution {
        final RspsBeamRecipe recipe;
        final int primary;
        final int secondary;
        final RspsBeamRecipe fanfare;

        Resolution(RspsBeamRecipe recipe, int primary, int secondary, RspsBeamRecipe fanfare) {
            this.recipe = recipe;
            this.primary = primary;
            this.secondary = secondary;
            this.fanfare = fanfare;
        }
    }

    /** One stack on the tile as the resolver sees it (TrackedItem). */
    static final class Stack {
        final String name;
        final long count;
        final long ge;
        final long ha;
        final boolean mine;

        Stack(String name, long count, long ge, long ha, boolean mine) {
            this.name = name;
            this.count = count;
            this.ge = ge;
            this.ha = ha;
            this.mine = mine;
        }
    }

    /** ItemThreshold: "name", "name*", "name>5" or "name<5". */
    private static final class Threshold {
        final String name;
        final long quantity;
        final boolean less;
        final boolean wildcard;

        Threshold(String entry) {
            this.wildcard = entry.contains("*");
            String name = entry;
            long quantity = 0;
            boolean less = false;
            int at = Math.max(entry.lastIndexOf('<'), entry.lastIndexOf('>'));
            if (at >= 0 && at + 1 < entry.length()) {
                try {
                    quantity = Integer.parseInt(entry.substring(at + 1).trim());
                    less = entry.charAt(at) == '<';
                    name = entry.substring(0, at);
                } catch (NumberFormatException partOfTheName) {
                    quantity = 0;
                }
            }
            this.name = name.trim();
            this.quantity = quantity;
            this.less = less;
        }

        boolean holds(long count) {
            return this.less ? count < this.quantity : count > this.quantity;
        }
    }

    /** ItemListSync: 1 = highlighted, 2 = hidden, 0 = neither; an exact name beats a wildcard, then highlighted beats hidden. */
    private static int listed(List<Threshold> highlights, List<Threshold> hidden, Stack stack) {
        int hl = matches(highlights, stack);
        if (hl == 2) {
            return 1;
        }
        int hi = matches(hidden, stack);
        if (hi == 2) {
            return 2;
        }
        return hl == 1 ? 1 : hi == 1 ? 2 : 0;
    }

    private static int matches(List<Threshold> list, Stack stack) {
        int found = 0;
        for (Threshold t : list) {
            if (!t.holds(stack.count)) {
                continue;
            }
            if (!t.wildcard && t.name.equalsIgnoreCase(stack.name)) {
                return 2;
            }
            if (t.wildcard && RspsHudConfig.wildcard(t.name).matcher(stack.name).matches()) {
                found = 1;
            }
        }
        return found;
    }

    private static List<Threshold> parse(List<String> names) {
        List<Threshold> out = new ArrayList<Threshold>();
        for (String name : names) {
            if (name != null && !name.trim().isEmpty()) {
                out.add(new Threshold(name.trim()));
            }
        }
        return out;
    }

    private static int listsRevision = -1;
    private static List<Threshold> highlights = new ArrayList<Threshold>();
    private static List<Threshold> hidden = new ArrayList<Threshold>();

    private static void readLists() {
        if (listsRevision == RspsHudConfig.revision) {
            return;
        }
        listsRevision = RspsHudConfig.revision;
        List<String> lit = new ArrayList<String>();
        List<String> hide = new ArrayList<String>();
        if (RspsHudConfig.bool(PLUGIN + ".syncGroundItems")) {
            lit.addAll(RspsHudConfig.names(false));
            hide.addAll(RspsHudConfig.names(true));
        }
        String also = RspsHudConfig.text(PLUGIN + ".additionalHighlights");
        if (also != null) {
            for (String part : also.split(",")) {
                lit.add(part);
            }
        }
        highlights = parse(lit);
        hidden = parse(hide);
    }

    private static int index(String[] values, String value, int def) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return def;
    }

    private static RspsBeamRecipe style(String key) {
        String v = RspsHudConfig.get(key);
        if (v == null || "DEFAULT".equals(v)) {
            v = RspsHudConfig.get(PLUGIN + ".defaultStyle");
        }
        return RspsBeamRecipe.STYLES[index(STYLES, v, 1)];
    }

    private static RspsBeamRecipe fanfare(String key) {
        String v = RspsHudConfig.get(key);
        if (v == null || "OFF".equals(v)) {
            return null;
        }
        if ("DEFAULT".equals(v)) {
            v = RspsHudConfig.get(PLUGIN + ".fanfareStyle");
        }
        return RspsBeamRecipe.FANFARES[index(FANFARES, v, 0)];
    }

    /** The tier with the highest threshold this stack value reaches, -1 none (a tier with value 0 is off). */
    static int tierOf(long value) {
        int best = -1;
        int bestMin = 0;
        for (int t = 0; t < TIERS; t++) {
            int min = RspsHudConfig.integer(PLUGIN + ".tier" + (t + 1) + "Value");
            if (min > bestMin && value >= min) {
                best = t;
                bestMin = min;
            }
        }
        return best;
    }

    static Resolution tier(int tier) {
        String t = PLUGIN + ".tier" + (tier + 1);
        return new Resolution(style(t + "Style"), RspsHudConfig.colour(t + "BeamColor"), RspsHudConfig.colour(t + "SecondaryColor"), fanfare(t + "Fanfare"));
    }

    static Resolution highlight() {
        String h = PLUGIN + ".highlight";
        return new Resolution(style(h + "Style"), RspsHudConfig.colour(h + "BeamColor"), RspsHudConfig.colour(h + "SecondaryColor"), fanfare(h + "Fanfare"));
    }

    /**
     * TierResolver.resolve: stacks outside the ownership filter are skipped, a highlighted one wins outright, hidden ones are skipped,
     * otherwise the priciest stack picks the tier. Null = no beam.
     */
    static Resolution resolve(List<Stack> stacks) {
        readLists();
        String ownership = RspsHudConfig.get(PLUGIN + ".ownershipFilter");
        if ("SYNC".equals(ownership)) {
            ownership = RspsHudConfig.get("grounditems.ownershipFilterMode");
        }
        // "Takeable" only hides other players' items from an ironman; this server has no ironmen, so it equals "All".
        boolean onlyMine = "DROPS".equals(ownership);
        boolean showHighlight = RspsHudConfig.bool(PLUGIN + ".showHighlightBeam");
        String prices = RspsHudConfig.get(PLUGIN + ".priceMode");
        long highest = -1;
        for (Stack stack : stacks) {
            if (onlyMine && !stack.mine) {
                continue;
            }
            int listed = listed(highlights, hidden, stack);
            if (listed == 1 && showHighlight) {
                return highlight();
            }
            if (listed == 2) {
                continue;
            }
            long value = "GRAND_EXCHANGE".equals(prices) ? stack.ge : "HIGH_ALCHEMY".equals(prices) ? stack.ha : Math.max(stack.ge, stack.ha);
            highest = Math.max(highest, value);
        }
        int tier = tierOf(highest);
        return tier < 0 ? null : tier(tier);
    }

    /** Ground Items' own beam in one colour. */
    static Resolution groundItems(int colour) {
        RspsBeamRecipe recipe = RspsHudConfig.is("grounditems.lootbeamStyle", "LIGHT") ? RspsBeamRecipe.GROUND_LIGHT : RspsBeamRecipe.GROUND_MODERN;
        return new Resolution(recipe, colour, colour, null);
    }

    // ---- the effects (BeamManager) ----------------------------------------------------------------------------------------

    private static final int BEAM = 0;
    private static final int WARNING = 1;
    private static final int FANFARE = 2;

    private static final class State {
        Resolution resolution;
        RspsDeluxeBeam effect;
        int stage;
        long startedAt;
        RspsBeamRecipe fanfare;
        int fanfarePrimary;
        int fanfareSecondary;
    }

    private static final Map<Long, State> states = new HashMap<Long, State>();
    private static int baseX = -1;
    private static int baseZ = -1;
    private static int configRevision = -1;
    private static long suppressUntil;
    private static int lastClock;
    private static String previewSettings;
    private static long previewTile = -1L;

    /** Halfway to white, so the tinted warning still reads as a flash. */
    static int lighten(int rgb) {
        return ((rgb >> 16 & 255) + 255) / 2 << 16 | ((rgb >> 8 & 255) + 255) / 2 << 8 | ((rgb & 255) + 255) / 2;
    }

    private static int tileX(long key) {
        return (int) (key & 0x3FFF);
    }

    private static int tileZ(long key) {
        return (int) (key >> 14 & 0x3FFF);
    }

    private static int tileLevel(long key) {
        return (int) (key >> 28 & 0x3);
    }

    private static RspsDeluxeBeam effect(long key, RspsBeamRecipe recipe, int primary, int secondary) {
        return new RspsDeluxeBeam(recipe, primary, secondary, tileLevel(key), tileX(key) - WorldMap.areaBaseX, tileZ(key) - WorldMap.areaBaseZ);
    }

    private static void showBeam(long key, State state) {
        state.stage = BEAM;
        state.effect = effect(key, state.resolution.recipe, state.resolution.primary, state.resolution.secondary);
    }

    private static void handleTile(long key, Resolution resolution, boolean playFanfare, long now) {
        State state = states.get(key);
        if (state != null) {
            state.resolution = resolution;
            // A running fanfare is not restarted, only what it turns into changes.
            if (state.stage == BEAM && !state.effect.same(resolution.recipe, resolution.primary, resolution.secondary)) {
                showBeam(key, state);
            }
            return;
        }
        state = new State();
        state.resolution = resolution;
        state.startedAt = now;
        states.put(key, state);
        if (playFanfare && resolution.fanfare != null) {
            state.fanfare = resolution.fanfare;
            state.fanfarePrimary = resolution.primary;
            state.fanfareSecondary = resolution.secondary;
            if (state.fanfare.warning) {
                int flash = lighten(resolution.secondary);
                state.stage = WARNING;
                state.effect = effect(key, state.fanfare, flash, flash);
            } else {
                playMainStage(key, state);
            }
        } else {
            showBeam(key, state);
        }
    }

    private static void playMainStage(long key, State state) {
        state.stage = FANFARE;
        state.effect = effect(key, state.fanfare, state.fanfarePrimary, state.fanfareSecondary);
    }

    static void removeAll() {
        states.clear();
        previewTile = -1L;
    }

    // ---- preview tile (LootBeamsDeluxePlugin.restartPreviewBeam) ------------------------------------------------------------

    private static String readPreviewSettings() {
        StringBuilder text = new StringBuilder();
        text.append(RspsHudConfig.get(PLUGIN + ".previewDirection")).append(' ').append(RspsHudConfig.integer(PLUGIN + ".previewDistance"));
        text.append(' ').append(RspsHudConfig.bool(PLUGIN + ".previewHighlight"));
        for (int t = 1; t <= TIERS; t++) {
            text.append(' ').append(RspsHudConfig.bool(PLUGIN + ".previewTier" + t));
        }
        return text.toString();
    }

    /** Highlight wins outright and otherwise the highest ticked tier does, same as a real tile. */
    private static Resolution previewResolution() {
        if (RspsHudConfig.bool(PLUGIN + ".previewHighlight")) {
            return highlight();
        }
        for (int t = TIERS; t >= 1; t--) {
            if (RspsHudConfig.bool(PLUGIN + ".previewTier" + t)) {
                return tier(t - 1);
            }
        }
        return null;
    }

    private static void restartPreview(long now) {
        if (previewTile != -1L) {
            states.remove(previewTile);
            previewTile = -1L;
        }
        Resolution resolution = previewResolution();
        if (resolution == null) {
            return;
        }
        int direction = index(DIRECTIONS, RspsHudConfig.get(PLUGIN + ".previewDirection"), 0);
        int distance = RspsHudConfig.integer(PLUGIN + ".previewDistance");
        int x = WorldMap.areaBaseX + (PlayerEntity.self.x >> 9) + (direction == 1 ? distance : direction == 3 ? -distance : 0);
        int z = WorldMap.areaBaseZ + (PlayerEntity.self.z >> 9) + (direction == 0 ? distance : direction == 2 ? -distance : 0);
        previewTile = (long) PlayerEntity.self.level << 28 | (long) z << 14 | x;
        states.remove(previewTile);
        handleTile(previewTile, resolution, true, now);
    }

    // ---- every client tick ------------------------------------------------------------------------------------------------

    /** From the client's spot animation pass (Static598): brings the effects in line with the tiles, plays them, puts them in the scene. */
    static void tick() {
        boolean deluxe = active();
        if (PlayerEntity.self == null || !deluxe && !RspsHudConfig.enabled("grounditems")) {
            if (!states.isEmpty()) {
                removeAll();
            }
            previewSettings = null;
            baseX = -1;
            return;
        }
        long now = RspsHud.now();
        if (baseX != WorldMap.areaBaseX || baseZ != WorldMap.areaBaseZ) {
            baseX = WorldMap.areaBaseX;
            baseZ = WorldMap.areaBaseZ;
            suppressUntil = now + SUPPRESS_MS;
            states.clear();
        }
        boolean sameConfig = configRevision == RspsHudConfig.revision;
        configRevision = RspsHudConfig.revision;

        Map<Long, Resolution> wanted = RspsHudGroundItems.beams();
        if (deluxe) {
            String preview = readPreviewSettings();
            if (!preview.equals(previewSettings)) {
                previewSettings = preview;
                restartPreview(now);
            }
        } else if (previewTile != -1L) {
            states.remove(previewTile);
            previewTile = -1L;
            previewSettings = null;
        } else {
            previewSettings = null;
        }
        for (Iterator<Long> it = states.keySet().iterator(); it.hasNext(); ) {
            long key = it.next();
            if (key != previewTile && !wanted.containsKey(key)) {
                it.remove();
            }
        }
        for (Map.Entry<Long, Resolution> entry : wanted.entrySet()) {
            if (entry.getKey() != previewTile && onMap(entry.getKey())) {
                handleTile(entry.getKey(), entry.getValue(), sameConfig && now > suppressUntil, now);
            }
        }
        if (previewTile != -1L) {
            Resolution resolution = previewResolution();
            if (resolution != null && onMap(previewTile)) {
                handleTile(previewTile, resolution, false, now);
            }
        }
        // RuneLiteObject.tick: the client ticks since the last frame, so a slow client plays the beams at the same speed.
        int ticks = Math.max(0, Math.min(50, TimeUtils.clock - lastClock));
        lastClock = TimeUtils.clock;
        for (Map.Entry<Long, State> entry : states.entrySet()) {
            play(entry.getKey(), entry.getValue(), now, ticks);
        }
    }

    private static boolean onMap(long key) {
        int x = tileX(key) - WorldMap.areaBaseX;
        int z = tileZ(key) - WorldMap.areaBaseZ;
        return x >= 0 && z >= 0 && x < Static720.mapWidth && z < Static501.mapLength;
    }

    private static void play(long key, State state, long now, int ticks) {
        state.effect.tick(ticks);
        if (state.stage != BEAM && (state.effect.finished || now - state.startedAt >= FANFARE_TIMEOUT_MS)) {
            if (state.stage == WARNING && state.effect.finished) {
                playMainStage(key, state);
            } else {
                showBeam(key, state);
            }
            state.effect.tick(0);
        }
        if (Static334.activeTiles == null || tileLevel(key) != PlayerEntity.self.level) {
            return;
        }
        for (RspsBeamObject object : state.effect.objects()) {
            if (object.active) {
                Static102.method2026(object, true);
            }
        }
    }

    /** Test view: "level,x,z stage style" per effect. */
    static List<String> describe() {
        List<String> out = new ArrayList<String>();
        for (Map.Entry<Long, State> entry : states.entrySet()) {
            long key = entry.getKey();
            out.add(tileLevel(key) + "," + tileX(key) + "," + tileZ(key) + " " + entry.getValue().stage + " model " + entry.getValue().effect.recipe.modelId);
        }
        return out;
    }
}
