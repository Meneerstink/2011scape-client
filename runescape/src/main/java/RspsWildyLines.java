import com.jagex.graphics.Toolkit;

import java.util.ArrayList;
import java.util.List;

/**
 * RUNELITE-PLUGINS-12/09: Wilderness Lines - the singles/multi borders drawn on the ground, as RuneLite's Multi-Lines plugin
 * (multicombat lines in magenta, optional wilderness level lines in white). RuneLite knows the multi areas from a fixed OSRS
 * polygon table; this server decides multi itself (the tile-exact Deadman surface map, multi.yml chunks/regions, activities),
 * so the SERVER sends the borders around the player whenever the player enters another chunk:
 * {@code multi|<baseX>|<baseZ>|<plane>|<seq>|<segments>} - seq 0 starts a new set, 1.. add to it; a segment is
 * {@code h<dx>.<dz>.<len>} (a border along x at z = baseZ + dz, from x = baseX + dx, len tiles) or {@code v<dx>.<dz>.<len>} (along
 * z at x = baseX + dx), separated by ','. Borders are drawn tile by tile at ground height, up to {@link #MAX_DRAW_DISTANCE} tiles away.
 */
final class RspsWildyLines {

    static final String PLUGIN = "wildylines";

    /** RuneLite MultiIndicatorsConfig ZoneVisibility; this is a Deadman (PvP) world, so SHOW_IN_PVP shows everywhere. */
    static final String[] VISIBILITY = {"HIDE", "SHOW_IN_PVP", "SHOW_EVERYWHERE"};
    static final String[] VISIBILITY_NAMES = {"Hide", "Show in PvP", "Show everywhere"};

    private static final int MAX_DRAW_DISTANCE = 32;

    /** Wilderness level lines: level 1 starts at z 3520, one level per 8 tiles, x 2944..3391 (the surface Wilderness). */
    private static final int WILDY_MIN_X = 2944;
    private static final int WILDY_MAX_X = 3392;
    private static final int WILDY_MIN_Z = 3520;
    private static final int WILDY_MAX_Z = 3968;

    /** World segments {horizontal 1/0, x, z, len}. */
    private static final List<int[]> segments = new ArrayList<int[]>();
    private static int plane = -1;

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
            } else if (level != plane) {
                return;
            }
            if (p.length < 5 || p[4].isEmpty()) {
                return;
            }
            for (String s : p[4].split(",")) {
                if (s.length() < 2 || (s.charAt(0) != 'h' && s.charAt(0) != 'v')) {
                    continue;
                }
                String[] n = s.substring(1).split("\\.");
                if (n.length != 3) {
                    continue;
                }
                int len = Integer.parseInt(n[2]);
                if (len > 0 && len <= 512) {
                    segments.add(new int[]{s.charAt(0) == 'h' ? 1 : 0, baseX + Integer.parseInt(n[0]), baseZ + Integer.parseInt(n[1]), len});
                }
            }
        } catch (NumberFormatException ignored) {
        }
    }

    static synchronized void reset() {
        segments.clear();
        plane = -1;
    }

    /** Tests: the segments as "h|v x z len". */
    static synchronized List<String> describe() {
        List<String> out = new ArrayList<String>();
        for (int[] s : segments) {
            out.add((s[0] == 1 ? "h " : "v ") + s[1] + " " + s[2] + " " + s[3]);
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
        int selfX = WorldMap.areaBaseX + self.pathX[0];
        int selfZ = WorldMap.areaBaseZ + self.pathZ[0];
        int level = self.level;
        if (!"HIDE".equals(RspsHudConfig.get(PLUGIN + ".multicombatZoneVisibility")) && plane == level) {
            int colour = 0xFF000000 | RspsHudConfig.colour(PLUGIN + ".multicombatColor");
            for (int[] s : segments) {
                for (int t = 0; t < s[3]; t++) {
                    if (s[0] == 1) {
                        segment(level, s[1] + t, s[2], s[1] + t + 1, s[2], selfX, selfZ, colour, screenX, screenY);
                    } else {
                        segment(level, s[1], s[2] + t, s[1], s[2] + t + 1, selfX, selfZ, colour, screenX, screenY);
                    }
                }
            }
        }
        if (RspsHudConfig.bool(PLUGIN + ".showWildernessLevelLines") && level == 0
            && selfX >= WILDY_MIN_X && selfX < WILDY_MAX_X && selfZ >= WILDY_MIN_Z - 8 && selfZ < WILDY_MAX_Z) {
            int colour = 0xFF000000 | RspsHudConfig.colour(PLUGIN + ".wildernessLevelLinesColor");
            for (int z = WILDY_MIN_Z; z <= WILDY_MAX_Z; z += 8) {
                if (Math.abs(z - selfZ) > MAX_DRAW_DISTANCE) {
                    continue;
                }
                for (int x = Math.max(WILDY_MIN_X, selfX - MAX_DRAW_DISTANCE); x < Math.min(WILDY_MAX_X, selfX + MAX_DRAW_DISTANCE); x++) {
                    segment(level, x, z, x + 1, z, selfX, selfZ, colour, screenX, screenY);
                }
            }
        }
    }

    /** One tile-long border piece between world corner points, projected at ground height. */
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
        Toolkit.active.line(a[0], a[1] + 1, b[0], b[1] + 1, colour, 1);
    }
}
