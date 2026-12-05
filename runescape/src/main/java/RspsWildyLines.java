import com.jagex.graphics.Toolkit;

import java.util.ArrayList;
import java.util.List;

/**
 * RUNELITE-PLUGINS-12/09: Wilderness Lines (plugin hub "Wilderness Lines", Nightfirecat/plugin-hub-plugins
 * at.nightfirec.wildernesslines, BSD-2): the multi-combat borders (red), optionally the dragon spear range around them (orange, 5 tiles),
 * and the level 20/21 (green, off) and 30/31 (cyan, on) lines, 1 px, by default only inside the Wilderness.
 *
 * The donor knows the multi areas from a fixed OSRS rectangle table; this server decides multi itself (the tile-exact Deadman map,
 * multi.yml chunks/regions, activities), so the SERVER sends the borders around the player whenever the player enters another chunk:
 * {@code multi|<baseX>|<baseZ>|<plane>|<seq>|<tokens>} - seq 0 starts a new set, 1.. add to it; tokens, separated by ',':
 * {@code w1}/{@code w0} the player is / is not in the Wilderness (donor: varbit INSIDE_WILDERNESS); {@code h<dx>.<dz>.<len>} a multi
 * border along x at z = baseZ + dz from x = baseX + dx, {@code v<dx>.<dz>.<len>} one along z; {@code sh..}/{@code sv..} the same for
 * the spear area (multi grown by 5 tiles, donor SPEAR_RANGE). The 20 and 30 lines are the donor's own fixed lines (TWENTY_LINES /
 * THIRTY_LINES). Drawn tile by tile at ground height, up to {@link #MAX_DRAW_DISTANCE} tiles away.
 */
final class RspsWildyLines {

    static final String PLUGIN = "wildylines";

    private static final int MAX_DRAW_DISTANCE = 32;

    /** Donor TWENTY_LINES {x0, z, x1}: overworld, rev caves, wilderness slayer caves. */
    static final int[][] TWENTY_LINES = {
        {2946, 3680, 3384},
        {3202, 10080, 3205}, {3216, 10080, 3224}, {3228, 10080, 3230}, {3234, 10080, 3245},
        {3335, 10080, 3344}, {3349, 10080, 3367}, {3381, 10080, 3385}, {3394, 10080, 3397}, {3410, 10080, 3416}, {3436, 10080, 3449},
    };

    /** Donor THIRTY_LINES {x0, z, x1}. */
    static final int[][] THIRTY_LINES = {
        {2946, 3760, 3375},
        {3164, 10160, 3185}, {3194, 10160, 3221}, {3235, 10160, 3255},
        {3333, 10160, 3349}, {3356, 10160, 3368}, {3421, 10160, 3428},
    };

    /** World segments {horizontal 1/0, x, z, len, spear 1/0}. */
    private static final List<int[]> segments = new ArrayList<int[]>();
    private static int plane = -1;
    private static boolean inWilderness;

    private RspsWildyLines() {
    }

    static synchronized void handle(String rest) {
        String[] p = rest.split("\\|", 5);
        if (p.length < 4) {
            return;
        }
        try {
            int baseX = Integer.parseInt(p[0]);
            int baseZ = Integer.parseInt(p[1]);
            int level = Integer.parseInt(p[2]);
            int seq = Integer.parseInt(p[3]);
            if (seq == 0) {
                segments.clear();
                plane = level;
                inWilderness = false;
            } else if (level != plane) {
                return;
            }
            if (p.length < 5 || p[4].isEmpty()) {
                return;
            }
            for (String s : p[4].split(",")) {
                if (s.equals("w1") || s.equals("w0")) {
                    inWilderness = s.equals("w1");
                    continue;
                }
                boolean spear = s.startsWith("s");
                String t = spear ? s.substring(1) : s;
                if (t.length() < 2 || (t.charAt(0) != 'h' && t.charAt(0) != 'v')) {
                    continue;
                }
                String[] n = t.substring(1).split("\\.");
                if (n.length != 3) {
                    continue;
                }
                int len = Integer.parseInt(n[2]);
                if (len > 0 && len <= 512) {
                    segments.add(new int[]{t.charAt(0) == 'h' ? 1 : 0, baseX + Integer.parseInt(n[0]), baseZ + Integer.parseInt(n[1]), len, spear ? 1 : 0});
                }
            }
        } catch (NumberFormatException ignored) {
        }
    }

    static synchronized void reset() {
        segments.clear();
        plane = -1;
        inWilderness = false;
    }

    static synchronized boolean inWilderness() {
        return inWilderness;
    }

    /** Tests: the segments as "[s]h|v x z len". */
    static synchronized List<String> describe() {
        List<String> out = new ArrayList<String>();
        for (int[] s : segments) {
            out.add((s[4] == 1 ? "s" : "") + (s[0] == 1 ? "h " : "v ") + s[1] + " " + s[2] + " " + s[3]);
        }
        return out;
    }

    static synchronized void render(int screenX, int screenY) {
        if (!RspsHudConfig.enabled(PLUGIN) || Toolkit.active == null) {
            return;
        }
        PlayerEntity self = PlayerEntity.self;
        if (self == null) {
            return;
        }
        // WildernessLinesOverlay.render: nothing outside the Wilderness while 'Only show in Wilderness' is on.
        if (!inWilderness && RspsHudConfig.bool(PLUGIN + ".onlyShowInWilderness")) {
            return;
        }
        int selfX = WorldMap.areaBaseX + self.pathX[0];
        int selfZ = WorldMap.areaBaseZ + self.pathZ[0];
        int level = self.level;
        if (plane == level) {
            if (RspsHudConfig.bool(PLUGIN + ".showSpearLines")) {
                drawSegments(true, RspsHudConfig.colour(PLUGIN + ".spearLinesColor"), level, selfX, selfZ, screenX, screenY);
            }
            drawSegments(false, RspsHudConfig.colour(PLUGIN + ".multiLinesColor"), level, selfX, selfZ, screenX, screenY);
        }
        if (RspsHudConfig.bool(PLUGIN + ".show20Line")) {
            drawLines(TWENTY_LINES, RspsHudConfig.colour(PLUGIN + ".twentyLineColor"), level, selfX, selfZ, screenX, screenY);
        }
        if (RspsHudConfig.bool(PLUGIN + ".show30Line")) {
            drawLines(THIRTY_LINES, RspsHudConfig.colour(PLUGIN + ".thirtyLineColor"), level, selfX, selfZ, screenX, screenY);
        }
    }

    private static void drawSegments(boolean spear, int colour, int level, int selfX, int selfZ, int screenX, int screenY) {
        if ((colour >>> 24) == 0) {
            return;
        }
        for (int[] s : segments) {
            if ((s[4] == 1) != spear) {
                continue;
            }
            for (int t = 0; t < s[3]; t++) {
                if (s[0] == 1) {
                    segment(level, s[1] + t, s[2], s[1] + t + 1, s[2], selfX, selfZ, colour, screenX, screenY);
                } else {
                    segment(level, s[1], s[2] + t, s[1], s[2] + t + 1, selfX, selfZ, colour, screenX, screenY);
                }
            }
        }
    }

    private static void drawLines(int[][] lines, int colour, int level, int selfX, int selfZ, int screenX, int screenY) {
        if ((colour >>> 24) == 0 || level != 0) {
            return;
        }
        for (int[] l : lines) {
            if (Math.abs(l[1] - selfZ) > MAX_DRAW_DISTANCE) {
                continue;
            }
            for (int x = Math.max(l[0], selfX - MAX_DRAW_DISTANCE); x < Math.min(l[2], selfX + MAX_DRAW_DISTANCE); x++) {
                segment(level, x, l[1], x + 1, l[1], selfX, selfZ, colour, screenX, screenY);
            }
        }
    }

    /** One tile-long border piece between world corner points, projected at ground height (donor: BasicStroke(1)). */
    private static void segment(int level, int x0, int z0, int x1, int z1, int selfX, int selfZ, int colour, int screenX, int screenY) {
        if (Math.max(Math.abs(x0 - selfX), Math.abs(z0 - selfZ)) > MAX_DRAW_DISTANCE) {
            return;
        }
        int lx0 = x0 - WorldMap.areaBaseX;
        int lz0 = z0 - WorldMap.areaBaseZ;
        int lx1 = x1 - WorldMap.areaBaseX;
        int lz1 = z1 - WorldMap.areaBaseZ;
        if (lx0 < 1 || lz0 < 1 || lx1 < 1 || lz1 < 1 || lx0 >= Static720.mapWidth - 1 || lx1 >= Static720.mapWidth - 1
            || lz0 >= Static501.mapLength - 1 || lz1 >= Static501.mapLength - 1) {
            return;
        }
        int[] a = RspsSceneDraw.project(level, lx0 * 512, lz0 * 512, screenX, screenY);
        int[] b = RspsSceneDraw.project(level, lx1 * 512, lz1 * 512, screenX, screenY);
        if (a == null || b == null) {
            return;
        }
        Toolkit.active.line(a[0], a[1], b[0], b[1], colour, 1);
    }
}
