import com.jagex.graphics.Font;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * RUNELITE-PLUGINS-12/31 (nachtrun 06-12): RuneLite's Agility plugin (net.runelite.client.plugins.agility, enabled by default).
 * <ul>
 * <li>"Show clickboxes": every agility obstacle (courses, shortcuts) outlined in "Overlay color" (AgilityOverlay); the server says
 * which objects those are ({@code agilo|...}, AgilityHud: the objects the agility code handles).</li>
 * <li>Lap counter (LapCounterOverlay / AgilitySession): "Total Laps", "Laps until goal" (xp left to the next level / the last lap's
 * xp), "Laps per hour" (average of the last 30 lap times); it hides "Hide lap count" minutes after the last lap. A lap is the
 * server's {@code agilap|<lap xp>|<xp to next level>}.</li>
 * </ul>
 * Not here (no such content on this server): marks of grace, traps, Prifddinas portals, Agility Arena, Sepulchre.
 */
final class RspsAgility {

    static final String PLUGIN = "agility";
    static final String ID = "agility.laps";
    static final int WIDTH = 129;

    private static final Set<Integer> obstacles = new HashSet<Integer>();
    private static final Set<Integer> shortcuts = new HashSet<Integer>();
    private static final ArrayDeque<Long> lapTimes = new ArrayDeque<Long>();
    static int totalLaps;
    static int lapsTillGoal;
    static int lapsPerHour;
    static long lastLap;
    private static int lapXp;

    /** RuneLite ItemID.WAA_STICK: the stick the werewolf trainer throws (werewolf_agility.plugin.kts STICK). */
    static final int STICK = 4179;

    private RspsAgility() {
    }

    /** {@code <course ids>|<shortcut ids>}. */
    static synchronized void handleObstacles(String rest) {
        obstacles.clear();
        shortcuts.clear();
        String[] parts = rest.split(java.util.regex.Pattern.quote("|"), -1);
        read(parts[0], obstacles);
        if (parts.length > 1) {
            read(parts[1], shortcuts);
        }
        AvTrace.log("[agility] obstacles " + obstacles.size() + " shortcuts " + shortcuts.size());
    }

    /** {@code agilo+|<more course ids>|<more shortcut ids>}: the next piece of the list (AgilityHud.chunks). */
    static synchronized void addObstacles(String rest) {
        String[] parts = rest.split(java.util.regex.Pattern.quote("|"), -1);
        read(parts[0], obstacles);
        if (parts.length > 1) {
            read(parts[1], shortcuts);
        }
        AvTrace.log("[agility] +obstacles " + obstacles.size() + " shortcuts " + shortcuts.size());
    }

    private static void read(String list, Set<Integer> into) {
        for (String s : list.split(",")) {
            try {
                if (!s.isEmpty()) {
                    into.add(Integer.parseInt(s.trim()));
                }
            } catch (NumberFormatException skip) {
                // ignore
            }
        }
    }

    /** AgilitySession.incrementLapCount: laps per hour from the lap times, then the lap, then laps until goal. */
    static synchronized void handleLap(String rest) {
        String[] p = rest.split("\\|");
        long now = RspsHud.now();
        if (lastLap > 0 && now - lastLap > RspsHudConfig.integer(PLUGIN + ".lapTimeout") * 60_000L
            && RspsHudConfig.integer(PLUGIN + ".lapTimeout") > 0) {
            reset(); // the counter had timed out: a new session (RuneLite clears the session on timeout)
        }
        if (lastLap > 0) {
            lapTimes.addLast(now - lastLap);
            while (lapTimes.size() > 30) {
                lapTimes.removeFirst();
            }
            long sum = 0;
            for (long t : lapTimes) {
                sum += t;
            }
            long average = sum / lapTimes.size();
            lapsPerHour = average <= 0 ? 0 : (int) (3_600_000L / average);
        }
        lastLap = now;
        totalLaps++;
        try {
            int xp = Integer.parseInt(p[0]);
            if (xp > 0) {
                lapXp = xp;
            }
            int toNext = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            lapsTillGoal = toNext > 0 && lapXp > 0 ? (int) Math.ceil(toNext / (double) lapXp) : 0;
        } catch (NumberFormatException bad) {
            lapsTillGoal = 0;
        }
    }

    static synchronized void reset() {
        totalLaps = 0;
        lapsTillGoal = 0;
        lapsPerHour = 0;
        lastLap = 0;
        lapTimes.clear();
    }

    static synchronized boolean isObstacle(int id) {
        return obstacles.contains(id) || (shortcuts.contains(id) && RspsHudConfig.bool(PLUGIN + ".highlightShortcuts"));
    }

    /** RspsModelOutline.locRendered: the obstacle's clickbox (outline + a light fill, RuneLite OverlayUtil.renderHoverableArea). */
    static RspsModelOutline.Request outlineForLoc(int id) {
        if (!RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".showClickboxes") || !isObstacle(id)) {
            return null;
        }
        int colour = RspsHudConfig.colour(PLUGIN + ".overlayColor");
        return new RspsModelOutline.Request(colour, 1, 0, (colour & 0xFFFFFF) | (50 << 24));
    }

    /** AgilityOverlay "Highlight stick": the tile of the stick on the ground, OverlayUtil.renderPolygon (2 px outline, black fill at 50). */
    static void render(int screenX, int screenY) {
        if (PlayerEntity.self == null || !RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".highlightStick")) {
            return;
        }
        long key = stickTile();
        if (key < 0) {
            return;
        }
        int level = (int) ((key >> 28) & 0x3L);
        int x = (int) (key & 0x3FFFL) - WorldMap.areaBaseX;
        int z = (int) ((key >> 14) & 0x3FFFL) - WorldMap.areaBaseZ;
        if (level != PlayerEntity.self.level || x < 0 || z < 0 || x >= Static720.mapWidth || z >= Static501.mapLength) {
            return;
        }
        RspsSceneDraw.renderPolygon(RspsSceneDraw.tilePoly(level, x, z, 1, screenX, screenY), RspsHudConfig.colour(PLUGIN + ".stickHighlightColor"), 50 << 24, 2.0);
    }

    /** The ground-item key (x | z << 14 | level << 28) of the tile the stick lies on, or -1. */
    static long stickTile() {
        for (ObjStack stack = (ObjStack) Static497.objStacks.first(); stack != null; stack = (ObjStack) Static497.objStacks.next()) {
            for (ObjStackEntry entry = (ObjStackEntry) stack.objs.first(); entry != null; entry = (ObjStackEntry) stack.objs.next()) {
                if (entry.id == STICK) {
                    return stack.key;
                }
            }
        }
        return -1;
    }

    private static boolean shown() {
        if (!RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".showLapCount") || totalLaps <= 0) {
            return false;
        }
        int timeout = RspsHudConfig.integer(PLUGIN + ".lapTimeout");
        return timeout == 0 || RspsHud.now() - lastLap < timeout * 60_000L;
    }

    private static int lines() {
        int n = 1;
        if (RspsHudConfig.bool(PLUGIN + ".lapsToLevel") && lapsTillGoal > 0) {
            n++;
        }
        if (RspsHudConfig.bool(PLUGIN + ".lapsPerHour") && lapsPerHour > 0) {
            n++;
        }
        return n;
    }

    static synchronized int height() {
        return shown() ? 8 + lines() * 15 : 0;
    }

    static synchronized void draw(int x, int y) {
        Font font = RspsHud.font();
        if (font == null || !shown()) {
            return;
        }
        RspsHud.box(x, y, WIDTH, height());
        int line = y + 16;
        line = row(font, x, line, "Total Laps:", totalLaps);
        if (RspsHudConfig.bool(PLUGIN + ".lapsToLevel") && lapsTillGoal > 0) {
            line = row(font, x, line, "Laps until goal:", lapsTillGoal);
        }
        if (RspsHudConfig.bool(PLUGIN + ".lapsPerHour") && lapsPerHour > 0) {
            row(font, x, line, "Laps per hour:", lapsPerHour);
        }
    }

    private static int row(Font font, int x, int y, String left, int value) {
        String right = Integer.toString(value);
        RspsHud.text(font, left, x + 4, y, 0xFFFFFFFF, true);
        RspsHud.text(font, right, x + WIDTH - 4 - font.metrics.stringWidth(right), y, 0xFFFFFFFF, true);
        return y + 15;
    }
}
