import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import rs2.client.event.keyboard.KeyboardMonitor;

/**
 * RUNELITE-PLUGINS-12/02: RuneLite's Ground Markers (net.runelite.client.plugins.groundmarkers, enabled by default): "Enable marking
 * of tiles using the Shift key". GroundMarkerPlugin.onMenuEntryAdded: with Shift held, the "Walk here" entry of a tile gets a
 * "Mark" / "Unmark" entry with target "Tile" (below Walk here, so a Shift + left click still walks). GroundMarkerOverlay draws every
 * marked tile of the player's plane within 32 tiles (MAX_DRAW_DISTANCE) with OverlayUtil.renderPolygon: outline = "Tile color"
 * (default yellow), fill = black with "Fill opacity" (50), "Border width" (2). RuneLite keeps the points per region in its config;
 * here they are kept per player machine in {@code groundmarkers.properties} (the rsps.preferencesDir when set, else ~/.rsps78).
 */
public final class RspsGroundMarkers {

    static final String PLUGIN = "groundmarkers";

    static final int ACTION_MARK = 1990;
    static final int ACTION_UNMARK = 1991;
    private static final int LOW = 2000;
    private static final int KEY_SHIFT = 81;
    private static final int MAX_DRAW_DISTANCE = 32;

    /** Marked tiles as packed world points (see {@link #pack}). */
    private static final Set<Long> marked = new LinkedHashSet<Long>();
    private static boolean loaded;

    private RspsGroundMarkers() {
    }

    static long pack(int level, int worldX, int worldZ) {
        return ((long) level << 32) | ((long) worldX << 16) | (worldZ & 0xFFFF);
    }

    /** MiniMenu, right after the "Walk here" entry of local tile (localX, localZ). */
    static void addMenuEntries(int localX, int localZ) {
        if (!RspsHudConfig.enabled(PLUGIN) || PlayerEntity.self == null) {
            return;
        }
        KeyboardMonitor keys = KeyboardMonitor.instance;
        if (keys == null || !keys.isPressed(KEY_SHIFT)) {
            return;
        }
        load();
        long point = pack(PlayerEntity.self.level, WorldMap.areaBaseX + localX, WorldMap.areaBaseZ + localZ);
        boolean exists = marked.contains(point);
        MiniMenu.addEntryInner(false, -1, point, localX, localZ, exists ? "Unmark" : "Mark", (exists ? ACTION_UNMARK : ACTION_MARK) + LOW,
            true, -1, "Tile", point, false);
    }

    /** MiniMenu.doAction: our Mark / Unmark entries. */
    static boolean handle(int action, long v1) {
        if (action != ACTION_MARK && action != ACTION_UNMARK) {
            return false;
        }
        load();
        if (action == ACTION_MARK) {
            marked.add(v1);
        } else {
            marked.remove(v1);
        }
        save();
        return true;
    }

    static boolean isMarked(int level, int worldX, int worldZ) {
        load();
        return marked.contains(pack(level, worldX, worldZ));
    }

    /** RspsHud.render (scene pass): GroundMarkerOverlay. */
    static void render(int screenX, int screenY) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || !RspsHudConfig.enabled(PLUGIN)) {
            return;
        }
        load();
        if (marked.isEmpty()) {
            return;
        }
        int outline = RspsHudConfig.colour(PLUGIN + ".markerColor");
        int opacity = Math.max(0, Math.min(255, RspsHudConfig.integer(PLUGIN + ".fillOpacity")));
        int fill = opacity << 24;
        double width = RspsHudConfig.decimal(PLUGIN + ".borderWidth", 2.0);
        int selfX = WorldMap.areaBaseX + self.pathX[0];
        int selfZ = WorldMap.areaBaseZ + self.pathZ[0];
        for (long point : marked) {
            int level = (int) (point >>> 32);
            int x = (int) (point >>> 16) & 0xFFFF;
            int z = (int) point & 0xFFFF;
            if (level != self.level || Math.max(Math.abs(x - selfX), Math.abs(z - selfZ)) >= MAX_DRAW_DISTANCE) {
                continue;
            }
            int localX = x - WorldMap.areaBaseX;
            int localZ = z - WorldMap.areaBaseZ;
            if (localX < 0 || localZ < 0 || localX >= Static720.mapWidth || localZ >= Static501.mapLength) {
                continue;
            }
            RspsSceneDraw.renderPolygon(RspsSceneDraw.tilePoly(level, localX, localZ, 1, screenX, screenY), outline, fill, width);
        }
    }

    // ---- storage (per machine, like RuneLite's config) ---------------------------------------------------------------------

    static File file() {
        String preferences = System.getProperty("rsps.preferencesDir");
        File dir = preferences != null ? new File(preferences) : new File(System.getProperty("user.home"), ".rsps78");
        return new File(dir, "groundmarkers.properties");
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File f = file();
        if (!f.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) {
            p.load(in);
        } catch (IOException unreadable) {
            return;
        }
        for (String value : p.getProperty("points", "").split(",")) {
            try {
                if (!value.isEmpty()) {
                    marked.add(Long.parseLong(value.trim()));
                }
            } catch (NumberFormatException skip) {
                // A hand-edited line: skip it.
            }
        }
    }

    private static void save() {
        File f = file();
        f.getParentFile().mkdirs();
        StringBuilder points = new StringBuilder();
        for (long point : marked) {
            if (points.length() > 0) {
                points.append(',');
            }
            points.append(point);
        }
        Properties p = new Properties();
        p.setProperty("points", points.toString());
        try (OutputStream out = new FileOutputStream(f)) {
            p.store(out, "RuneLite Ground Markers (RUNELITE-PLUGINS-12): level<<32 | x<<16 | z");
        } catch (IOException notWritable) {
            System.out.println("[78] ground markers: cannot save " + f + ": " + notWritable.getMessage());
        }
    }

    /** Tests. */
    static void clearForTest() {
        marked.clear();
        loaded = true;
    }
}
