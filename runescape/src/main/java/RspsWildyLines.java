import com.jagex.graphics.Toolkit;

/**
 * RUNELITE-PLUGINS-12/09: Wilderness Lines - the singles/multi borders drawn on the ground, as RuneLite's Multi-Lines plugin
 * (multicombat lines in magenta, optional wilderness level lines in white). RuneLite knows the multi areas from a fixed OSRS
 * polygon table; this server decides multi per chunk/region itself (multi.yml + activities), so the SERVER sends the multi
 * chunks around the player: {@code multi|<chunkX>|<chunkZ>|<plane>|<size>|<hex bits>} (size x size chunks from the south-west
 * chunk, bit = x + z * size, 1 = multi), again whenever the player enters another chunk. A border is drawn where a multi chunk
 * meets a single one, tile by tile at ground height, up to {@link #MAX_DRAW_DISTANCE} tiles from the player.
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

    private static int baseChunkX = -1;
    private static int baseChunkZ = -1;
    private static int plane = -1;
    private static int size;
    private static boolean[] multi = new boolean[0];

    private RspsWildyLines() {
    }

    static synchronized void handle(String rest) {
        String[] p = rest.split("\\|");
        if (p.length < 5) {
            return;
        }
        try {
            int cx = Integer.parseInt(p[0]);
            int cz = Integer.parseInt(p[1]);
            int level = Integer.parseInt(p[2]);
            int n = Integer.parseInt(p[3]);
            if (n <= 0 || n > 64) {
                return;
            }
            boolean[] bits = new boolean[n * n];
            String hex = p[4];
            for (int i = 0; i < bits.length; i++) {
                int nibble = i / 4;
                if (nibble >= hex.length()) {
                    break;
                }
                int v = Character.digit(hex.charAt(nibble), 16);
                bits[i] = v >= 0 && ((v >> (3 - i % 4)) & 1) != 0;
            }
            baseChunkX = cx;
            baseChunkZ = cz;
            plane = level;
            size = n;
            multi = bits;
        } catch (NumberFormatException ignored) {
        }
    }

    static synchronized void reset() {
        baseChunkX = -1;
        size = 0;
        multi = new boolean[0];
    }

    /** Tests: whether the chunk at world chunk coordinates is multi in the last message (false outside it). */
    static synchronized boolean isMulti(int chunkX, int chunkZ) {
        int i = chunkX - baseChunkX;
        int j = chunkZ - baseChunkZ;
        if (baseChunkX < 0 || i < 0 || j < 0 || i >= size || j >= size) {
            return false;
        }
        return multi[i + j * size];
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
        if (!"HIDE".equals(RspsHudConfig.get(PLUGIN + ".multicombatZoneVisibility")) && baseChunkX >= 0 && plane == level) {
            int colour = 0xFF000000 | RspsHudConfig.colour(PLUGIN + ".multicombatColor");
            for (int i = 0; i < size; i++) {
                for (int j = 0; j < size; j++) {
                    boolean here = multi[i + j * size];
                    // east border of chunk (i, j)
                    if (i + 1 < size && here != multi[i + 1 + j * size]) {
                        int x = (baseChunkX + i + 1) * 8;
                        int z = (baseChunkZ + j) * 8;
                        for (int t = 0; t < 8; t++) {
                            segment(level, x, z + t, x, z + t + 1, selfX, selfZ, colour, screenX, screenY);
                        }
                    }
                    // north border of chunk (i, j)
                    if (j + 1 < size && here != multi[i + (j + 1) * size]) {
                        int x = (baseChunkX + i) * 8;
                        int z = (baseChunkZ + j + 1) * 8;
                        for (int t = 0; t < 8; t++) {
                            segment(level, x + t, z, x + t + 1, z, selfX, selfZ, colour, screenX, screenY);
                        }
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
