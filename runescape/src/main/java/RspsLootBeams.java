import com.jagex.graphics.Toolkit;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * RUNELITE-PLUGINS-12/27 (nachtrun 06-12, eigenaar 05-12 'lootbeam tier styles'): the plugin-hub plugin Loot Beams Deluxe (miccou):
 * eight value tiers plus highlighted items, each with its own gp threshold, beam colour, secondary colour, style and drop fanfare.
 * While it is on it replaces the Ground Items beam (RspsHudGroundItems.buildTile asks {@link #pick}); its lists and value are the
 * Ground Items ones (donor "Use Ground Items lists" on, "Price mode" = Ground Items' value), plus "Also highlight".
 * <p>The donor's styles are OSRS models and spotanims (Yama meteor, Kree'arra tornado...) that our cache does not have; here the
 * styles are drawn: Light (one column), Modern (core + lattice in the secondary colour), Fire (flickering bands), Electric (bolts
 * around a core), Cloud (a wide soft glow). Fanfares: Lightning strike, Rising column (played once when the beam first appears).
 */
final class RspsLootBeams {

    static final String PLUGIN = "lootbeamsdeluxe";
    static final String[] STYLES = {"LIGHT", "MODERN", "FIRE", "ELECTRIC", "CLOUD"};
    static final String[] STYLE_NAMES = {"Light", "Modern", "Fire", "Electric", "Cloud"};
    static final String[] TIER_STYLES = {"DEFAULT", "LIGHT", "MODERN", "FIRE", "ELECTRIC", "CLOUD"};
    static final String[] TIER_STYLE_NAMES = {"Same as default", "Light", "Modern", "Fire", "Electric", "Cloud"};
    static final String[] FANFARES = {"OFF", "LIGHTNING", "RISING_COLUMN"};
    static final String[] FANFARE_NAMES = {"Off", "Lightning strike", "Rising column"};
    static final String[] TIER_FANFARES = {"DEFAULT", "OFF", "LIGHTNING", "RISING_COLUMN"};
    static final String[] TIER_FANFARE_NAMES = {"Same as default", "Off", "Lightning strike", "Rising column"};
    static final int TIERS = 8;
    /** LootBeamsDeluxeConfig tierNValue / BeamColor / SecondaryColor defaults. */
    static final int[] TIER_VALUES = {20_000, 100_000, 500_000, 1_000_000, 5_000_000, 10_000_000, 50_000_000, 100_000_000};
    static final String[] TIER_BEAM = {"ff66b2ff", "ff99ff99", "ff00e5d0", "ffffb000", "ffff6040", "ffff66e0", "ffb266ff", "fff5f5f5"};
    static final String[] TIER_SECONDARY = {"ff99ccff", "ffccffcc", "ff66fff0", "ffffd066", "ffff9980", "ffff99ec", "ffd1a6ff", "fffff0b0"};

    private static final int BEAM_HEIGHT = 1100;
    private static final long FANFARE_MS = 1200;
    /** Per tile (level/x/z): when its beam was first and last drawn; the fanfare plays in its first FANFARE_MS. */
    private static final Map<Long, long[]> seen = new HashMap<Long, long[]>();
    private static long prunedAt;

    private RspsLootBeams() {
    }

    static boolean active() {
        return RspsHudConfig.enabled(PLUGIN);
    }

    /** What one tile's beam looks like: colour, secondary, style index, fanfare index. */
    static final class Beam {
        int colour;
        int secondary;
        int style;
        int fanfare;
    }

    private static int index(String[] values, String value, int def) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return def;
    }

    private static int style(String key) {
        String v = RspsHudConfig.get(key);
        if (v == null || "DEFAULT".equals(v)) {
            v = RspsHudConfig.get(PLUGIN + ".defaultStyle");
        }
        return index(STYLES, v, 1);
    }

    private static int fanfare(String key) {
        String v = RspsHudConfig.get(key);
        if (v == null || "DEFAULT".equals(v)) {
            v = RspsHudConfig.get(PLUGIN + ".fanfareStyle");
        }
        return index(FANFARES, v, 0);
    }

    /** The highest tier this stack value reaches, -1 none (a tier with value 0 is off). */
    static int tierOf(long value) {
        int best = -1;
        for (int t = 0; t < TIERS; t++) {
            int min = RspsHudConfig.integer(PLUGIN + ".tier" + (t + 1) + "Value");
            if (min > 0 && value >= min) {
                best = t;
            }
        }
        return best;
    }

    static boolean alsoHighlighted(String name) {
        String list = RspsHudConfig.text(PLUGIN + ".additionalHighlights");
        if (list == null || list.trim().isEmpty() || name == null) {
            return false;
        }
        for (String part : list.split(",")) {
            String p = part.trim();
            int gt = p.indexOf('>');
            if (gt >= 0) {
                p = p.substring(0, gt).trim();
            }
            if (!p.isEmpty() && RspsNpcIndicators.wildcard(p, name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The beam for one tile, or null: a highlighted item (Ground Items list or "Also highlight") when "Show beam" is on, else the
     * most valuable stack not on the hidden list in the highest tier it reaches (TierResolver).
     */
    static Beam pick(boolean anyHighlighted, long bestValue) {
        Beam beam = new Beam();
        if (anyHighlighted && RspsHudConfig.bool(PLUGIN + ".showHighlightBeam")) {
            beam.colour = RspsHudConfig.colour(PLUGIN + ".highlightBeamColor");
            beam.secondary = RspsHudConfig.colour(PLUGIN + ".highlightSecondaryColor");
            beam.style = style(PLUGIN + ".highlightStyle");
            beam.fanfare = fanfare(PLUGIN + ".highlightFanfare");
            return beam;
        }
        int tier = tierOf(bestValue);
        if (tier < 0) {
            return null;
        }
        String t = PLUGIN + ".tier" + (tier + 1);
        beam.colour = RspsHudConfig.colour(t + "BeamColor");
        beam.secondary = RspsHudConfig.colour(t + "SecondaryColor");
        beam.style = style(t + "Style");
        beam.fanfare = fanfare(t + "Fanfare");
        return beam;
    }

    private static long key(int level, int x, int z) {
        return ((long) level << 40) | ((long) x << 20) | z;
    }

    /** Forgets tiles whose beam has not been drawn for 3 s (the item was picked up or the player walked away). */
    private static void prune(long now) {
        for (Iterator<Map.Entry<Long, long[]>> it = seen.entrySet().iterator(); it.hasNext(); ) {
            if (now - it.next().getValue()[1] > 3_000L) {
                it.remove();
            }
        }
    }

    static long tileKey(int level, int x, int z) {
        return key(level, x, z);
    }

    /** Draws one tile's beam (plus its fanfare in the first 1.2 s) - [base] / [top] are the projected ground and beam top. */
    static void draw(long tile, Beam beam, int[] base, int[] top, int[] sky) {
        long now = RspsHud.now();
        if (now - prunedAt > 1_000L) {
            prune(now);
            prunedAt = now;
        }
        long[] times = seen.get(tile);
        if (times == null) {
            times = new long[]{now, now};
            seen.put(tile, times);
        }
        times[1] = now;
        long age = now - times[0];
        int rgb = beam.colour & 0xFFFFFF;
        int rgb2 = beam.secondary & 0xFFFFFF;
        int x = base[0];
        int y0 = top[1];
        int h = base[1] - top[1];
        if (h <= 0) {
            return;
        }
        if (age < FANFARE_MS && beam.fanfare != 0) {
            fanfare(beam.fanfare, x, base[1], sky == null ? y0 - h : sky[1], rgb, rgb2, age);
            if (beam.fanfare == 2 && age < FANFARE_MS / 2) {
                return; // the column rises first, the beam takes over after it
            }
        }
        int phase = (int) ((now / 60) % 64);
        switch (beam.style) {
            case 0: // Light: one even column
                Toolkit.active.fillRect(x - 3, y0, 7, h, 0x60000000 | rgb);
                Toolkit.active.fillRect(x - 1, y0, 3, h, 0xB0000000 | rgb);
                break;
            case 2: { // Fire: bands that flicker upwards
                Toolkit.active.fillRect(x - 4, y0, 9, h, 0x40000000 | rgb);
                int band = Math.max(6, h / 8);
                for (int yy = base[1] - ((phase * 3) % band); yy > y0; yy -= band) {
                    int w = 3 + ((yy * 7 + phase) & 3);
                    Toolkit.active.fillRect(x - w, Math.max(y0, yy - band / 3), w * 2 + 1, Math.min(band / 3, yy - y0), 0xA0000000 | rgb2);
                }
                Toolkit.active.fillRect(x - 1, y0, 3, h, 0xC0000000 | rgb);
                break;
            }
            case 3: { // Electric: a core with bolts in the secondary colour
                Toolkit.active.fillRect(x - 1, y0, 3, h, 0xC0000000 | rgb);
                int seg = Math.max(5, h / 10);
                int px = x;
                int py = base[1];
                int seed = (int) (now / 90);
                while (py > y0) {
                    int nx = x + (((seed = seed * 1103515245 + 12345) >>> 16) % 9) - 4;
                    int ny = Math.max(y0, py - seg);
                    Toolkit.active.line(px, py, nx, ny, 0xFF000000 | rgb2, 1);
                    px = nx;
                    py = ny;
                }
                break;
            }
            case 4: // Cloud: a wide soft glow
                Toolkit.active.fillRect(x - 8, y0, 17, h, 0x28000000 | rgb);
                Toolkit.active.fillRect(x - 5, y0, 11, h, 0x30000000 | rgb);
                Toolkit.active.fillRect(x - 2, y0, 5, h, 0x50000000 | rgb);
                break;
            default: { // Modern: a bright core inside a lattice in the secondary colour
                Toolkit.active.fillRect(x - 4, y0, 9, h, 0x30000000 | rgb);
                Toolkit.active.fillRect(x - 1, y0, 3, h, 0xC0000000 | rgb);
                int step = Math.max(6, h / 12);
                int off = (phase % step);
                for (int yy = base[1] - off; yy - step > y0; yy -= step) {
                    Toolkit.active.line(x - 5, yy, x + 5, yy - step, 0x90000000 | rgb2, 1);
                    Toolkit.active.line(x + 5, yy, x - 5, yy - step, 0x90000000 | rgb2, 1);
                }
                break;
            }
        }
    }

    private static void fanfare(int which, int x, int groundY, int skyY, int rgb, int rgb2, long age) {
        float f = age / (float) FANFARE_MS;
        if (which == 1) { // Lightning strike: a bolt from the sky, then a flash on the tile
            int seed = (int) (age / 70) + x;
            int px = x;
            int py = Math.min(skyY, groundY - 40);
            int seg = Math.max(8, (groundY - py) / 9);
            while (py < groundY) {
                int nx = x + (((seed = seed * 1103515245 + 12345) >>> 16) % 15) - 7;
                int ny = Math.min(groundY, py + seg);
                Toolkit.active.line(px, py, nx, ny, 0xFF000000 | rgb2, 2);
                Toolkit.active.line(px, py, nx, ny, 0xFFFFFFFF, 1);
                px = nx;
                py = ny;
            }
            int r = (int) (6 + 18 * f);
            int a = (int) (200 * (1 - f));
            Toolkit.active.fillRect(x - r, groundY - r / 3, r * 2 + 1, r * 2 / 3 + 1, (a << 24) | rgb);
        } else if (which == 2) { // Rising column: a wide column grows from the tile and fades
            int h = (int) ((groundY - skyY) * Math.min(1f, f * 2));
            int a = (int) (180 * (1 - f));
            Toolkit.active.fillRect(x - 10, groundY - h, 21, h, (a << 24) | rgb2);
            Toolkit.active.fillRect(x - 4, groundY - h, 9, h, (Math.min(255, a + 60) << 24) | rgb);
        }
    }

    static void clearForTest() {
        seen.clear();
    }

    static int beamHeight() {
        return BEAM_HEIGHT;
    }
}
