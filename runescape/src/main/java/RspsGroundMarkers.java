import com.jagex.TestHook;
import com.jagex.game.camera.CameraMode;
import com.jagex.graphics.ClippingMask;
import com.jagex.graphics.Font;
import com.jagex.graphics.FontMetrics;
import com.jagex.graphics.Fonts;
import com.jagex.graphics.Toolkit;
import com.jagex.math.Trig1;
import java.awt.Color;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JColorChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import rs2.client.event.keyboard.KeyboardMonitor;

/**
 * RUNELITE-PLUGINS-12/02 + /16: RuneLite's Ground Markers (net.runelite.client.plugins.groundmarkers, enabled by default): "Enable
 * marking of tiles using the Shift key".
 * <ul>
 * <li>GroundMarkerPlugin.onMenuEntryAdded: with Shift held, the "Walk here" entry of a tile gets "Mark" / "Unmark" Tile, and on a
 * marked tile also "Label" and "Color" Tile. A new mark takes the "Tile color" of that moment (donor: config.markerColor()).</li>
 * <li>GroundMarkerOverlay: every marked tile of the player's plane within 32 tiles, outline = the tile's colour, fill = black with
 * "Fill opacity", "Border width"; the label is drawn in the tile's colour at the tile centre.</li>
 * <li>GroundMarkerMinimapOverlay ("Draw tiles on minimap", off by default): the tile outline, 1 px, in the tile's colour.</li>
 * <li>GroundMarkerSharingManager ("Show import/export/clear options", on): "Export" / "Import" / "Clear" Ground Markers on the
 * world map orb (here 548:180 fixed, 746:182 resizable), the donor's JSON (regionId, regionX, regionY, z, color "#AARRGGBB",
 * label) on the system clipboard, so markers move between RuneLite and this client.</li>
 * </ul>
 * Different from the donor (no RuneLite chatbox input or sub-menus in this client): Label asks in a small window instead of the
 * chatbox, Color opens the colour chooser at once (no sub-menu with "Reset all" and the colours already in use), and the Yes/No
 * questions of Import and Clear are a small window too. The test hook command 'answer' answers the next window.
 * Kept per player machine in {@code groundmarkers.properties} (the rsps.preferencesDir when set, else ~/.rsps78).
 */
public final class RspsGroundMarkers {

    static final String PLUGIN = "groundmarkers";

    static final int ACTION_MARK = 1990;
    static final int ACTION_UNMARK = 1991;
    static final int ACTION_LABEL = 1992;
    static final int ACTION_COLOR = 1993;
    static final int ACTION_EXPORT = 1994;
    static final int ACTION_IMPORT = 1995;
    static final int ACTION_CLEAR = 1996;
    private static final int LOW = 2000;
    private static final int KEY_SHIFT = 81;
    private static final int MAX_DRAW_DISTANCE = 32;
    /** The world map orb: fixed 548:180, resizable 746:182 (server world_map.plugin.kts). */
    static final int ORB_FIXED = (548 << 16) | 180;
    static final int ORB_RESIZABLE = (746 << 16) | 182;

    /** One marked tile: its colour (aarrggbb) and label (null = none). */
    static final class Marker {
        final int colour;
        final String label;

        Marker(int colour, String label) {
            this.colour = colour;
            this.label = label == null || label.isEmpty() ? null : label;
        }
    }

    /** Marked tiles by packed world point (see {@link #pack}); only touched on the game thread. */
    private static final Map<Long, Marker> marked = new LinkedHashMap<Long, Marker>();
    /** Answers of the Swing windows, applied on the game thread (render / menu). */
    private static final Queue<Runnable> pending = new ConcurrentLinkedQueue<Runnable>();
    private static boolean loaded;

    private RspsGroundMarkers() {
    }

    static long pack(int level, int worldX, int worldZ) {
        return ((long) level << 32) | ((long) worldX << 16) | (worldZ & 0xFFFF);
    }

    static int level(long point) {
        return (int) (point >>> 32);
    }

    static int x(long point) {
        return (int) (point >>> 16) & 0xFFFF;
    }

    static int z(long point) {
        return (int) point & 0xFFFF;
    }

    private static int defaultColour() {
        return RspsHudConfig.colour(PLUGIN + ".markerColor");
    }

    // ---- menu ----------------------------------------------------------------------------------------------------------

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
        boolean exists = marked.containsKey(point);
        // Donor order from the top: Walk here, Mark/Unmark, Label, Color. The menu lists the last added entry first.
        if (exists) {
            MiniMenu.addEntryInner(false, -1, point, localX, localZ, "Color", ACTION_COLOR + LOW, true, -1, "Tile", point, false);
            MiniMenu.addEntryInner(false, -1, point, localX, localZ, "Label", ACTION_LABEL + LOW, true, -1, "Tile", point, false);
        }
        MiniMenu.addEntryInner(false, -1, point, localX, localZ, exists ? "Unmark" : "Mark", (exists ? ACTION_UNMARK : ACTION_MARK) + LOW,
            true, -1, "Tile", point, false);
    }

    /** InterfaceManager: right-click on the world map orb (GroundMarkerSharingManager, "Show import/export/clear options"). */
    static void addOptions(Component component) {
        if (component == null || component.id != -1 || (component.slot != ORB_FIXED && component.slot != ORB_RESIZABLE)) {
            return;
        }
        if (!RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".showImportExport")) {
            return;
        }
        // Listed Export, Import, Clear from the top (last added first).
        MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, "Clear", ACTION_CLEAR + LOW, true, -1, "Ground Markers", 0L, false);
        MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, "Import", ACTION_IMPORT + LOW, true, -1, "Ground Markers", 0L, false);
        MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, "Export", ACTION_EXPORT + LOW, true, -1, "Ground Markers", 0L, false);
    }

    /** MiniMenu.doAction: our entries. */
    static boolean handle(int action, long v1) {
        switch (action) {
            case ACTION_MARK:
                load();
                marked.put(v1, new Marker(defaultColour(), null));
                save();
                return true;
            case ACTION_UNMARK:
                load();
                marked.remove(v1);
                save();
                return true;
            case ACTION_LABEL:
                load();
                labelTile(v1);
                return true;
            case ACTION_COLOR:
                load();
                colourTile(v1);
                return true;
            case ACTION_EXPORT:
                load();
                export();
                return true;
            case ACTION_IMPORT:
                load();
                promptImport();
                return true;
            case ACTION_CLEAR:
                load();
                promptClear();
                return true;
            default:
                return false;
        }
    }

    private static void labelTile(final long point) {
        final Marker existing = marked.get(point);
        if (existing == null) {
            return;
        }
        ask("Tile label", existing.label == null ? "" : existing.label, new Consumer<String>() {
            @Override
            public void accept(String input) {
                Marker now = marked.get(point);
                if (now != null) {
                    marked.put(point, new Marker(now.colour, input));
                    save();
                }
            }
        });
    }

    private static void colourTile(final long point) {
        final Marker existing = marked.get(point);
        if (existing == null) {
            return;
        }
        Consumer<Integer> apply = new Consumer<Integer>() {
            @Override
            public void accept(Integer colour) {
                Marker now = marked.get(point);
                if (now != null) {
                    marked.put(point, new Marker(colour, now.label));
                    save();
                }
            }
        };
        String answer = takeAnswer();
        if (answer != null) {
            Integer colour = parseColour(answer);
            if (colour != null) {
                apply.accept(colour);
            }
            return;
        }
        if (headless()) {
            return;
        }
        final int start = existing.colour;
        SwingUtilities.invokeLater(() -> {
            Color picked = JColorChooser.showDialog(null, "Tile marker color", new Color(start, true));
            if (picked != null) {
                pending.add(() -> apply.accept(picked.getRGB()));
            }
        });
    }

    /** The marked tiles of the loaded map (donor: the regions of client.getMapRegions()), on any level. */
    static List<Long> loadedPoints() {
        List<Long> points = new ArrayList<Long>();
        int width = Static720.mapWidth;
        int length = Static501.mapLength;
        for (long point : marked.keySet()) {
            int lx = x(point) - WorldMap.areaBaseX;
            int lz = z(point) - WorldMap.areaBaseZ;
            if (lx >= 0 && lz >= 0 && lx < width && lz < length) {
                points.add(point);
            }
        }
        return points;
    }

    private static void export() {
        List<Long> points = loadedPoints();
        if (points.isEmpty()) {
            chat("You have no ground markers to export.");
            return;
        }
        String json = toJson(points);
        // Windows: "cannot open system clipboard" while another program holds it for a moment - try again, as the donor's
        // single call would simply fail; the real reason goes to the client log.
        Throwable last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(json), null);
                last = null;
                break;
            } catch (RuntimeException | Error busy) {
                last = busy;
                try {
                    Thread.sleep(20);
                } catch (InterruptedException stop) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (last != null) {
            System.out.println("[78] ground markers: export to clipboard failed: " + last);
            chat("Unable to write to the system clipboard.");
            return;
        }
        chat(points.size() + " ground markers were copied to your clipboard.");
    }

    private static void promptImport() {
        String text;
        try {
            Object data = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            text = data == null ? null : data.toString();
        } catch (Exception | Error unreadable) {
            chat("Unable to read system clipboard.");
            return;
        }
        final Map<Long, Marker> points = text == null ? null : fromJson(text);
        if (points == null || points.isEmpty()) {
            chat("You do not have any ground markers copied in your clipboard.");
            return;
        }
        confirm("Are you sure you want to import " + points.size() + " ground markers?", () -> {
            marked.putAll(points);
            save();
            chat(points.size() + " ground markers were imported from the clipboard.");
        });
    }

    private static void promptClear() {
        final List<Long> points = loadedPoints();
        if (points.isEmpty()) {
            chat("You have no ground markers to clear.");
            return;
        }
        final int count = points.size();
        confirm("Are you sure you want to clear the " + count + " currently loaded ground markers?", () -> {
            for (long point : points) {
                marked.remove(point);
            }
            save();
            chat(count + " ground marker" + (count == 1 ? " was cleared." : "s were cleared."));
        });
    }

    // ---- small windows (donor: chatbox text input / Yes-No menu) -------------------------------------------------------

    private static boolean headless() {
        return RspsSidebar.GraphicsEnvironmentCheck.headless();
    }

    private static String takeAnswer() {
        String answer = TestHook.dialogAnswer;
        if (answer != null) {
            TestHook.dialogAnswer = null;
        }
        return answer;
    }

    /** A text question; '-' from the test hook = cancel. */
    private static void ask(final String title, final String value, final Consumer<String> done) {
        String answer = takeAnswer();
        if (answer != null) {
            if (!answer.equals("-")) {
                done.accept(answer);
            }
            return;
        }
        if (headless()) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            Object input = JOptionPane.showInputDialog(null, title, "Ground Markers", JOptionPane.PLAIN_MESSAGE, null, null, value);
            if (input != null) {
                final String text = input.toString();
                pending.add(() -> done.accept(text));
            }
        });
    }

    /** A Yes/No question; the test hook answers 'yes' or anything else (= No). */
    private static void confirm(final String question, final Runnable yes) {
        String answer = takeAnswer();
        if (answer != null) {
            if (answer.equalsIgnoreCase("yes")) {
                yes.run();
            }
            return;
        }
        if (headless()) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            int choice = JOptionPane.showConfirmDialog(null, question, "Ground Markers", JOptionPane.YES_NO_OPTION);
            if (choice == JOptionPane.YES_OPTION) {
                pending.add(yes);
            }
        });
    }

    /** Applies the answers of the windows; called from the game thread before drawing. */
    static void drainPending() {
        Runnable r;
        while ((r = pending.poll()) != null) {
            r.run();
        }
    }

    private static void chat(String message) {
        RspsHud.lastNotification = message;
        try {
            ChatHistory.add(0, 0, "", "", "", message);
        } catch (RuntimeException noChat) {
            // Not in game.
        }
    }

    // ---- drawing -------------------------------------------------------------------------------------------------------

    static boolean isMarked(int level, int worldX, int worldZ) {
        load();
        return marked.containsKey(pack(level, worldX, worldZ));
    }

    static Marker marker(int level, int worldX, int worldZ) {
        load();
        return marked.get(pack(level, worldX, worldZ));
    }

    /** RspsHud.render (scene pass): GroundMarkerOverlay. */
    static void render(int screenX, int screenY) {
        drainPending();
        PlayerEntity self = PlayerEntity.self;
        if (self == null || !RspsHudConfig.enabled(PLUGIN)) {
            return;
        }
        load();
        if (marked.isEmpty()) {
            return;
        }
        int opacity = Math.max(0, Math.min(255, RspsHudConfig.integer(PLUGIN + ".fillOpacity")));
        int fill = opacity << 24;
        double width = RspsHudConfig.decimal(PLUGIN + ".borderWidth", 2.0);
        int selfX = WorldMap.areaBaseX + self.pathX[0];
        int selfZ = WorldMap.areaBaseZ + self.pathZ[0];
        Font font = null;
        FontMetrics metrics = null;
        for (Map.Entry<Long, Marker> e : marked.entrySet()) {
            long point = e.getKey();
            int x = x(point);
            int z = z(point);
            if (level(point) != self.level || Math.max(Math.abs(x - selfX), Math.abs(z - selfZ)) >= MAX_DRAW_DISTANCE) {
                continue;
            }
            int localX = x - WorldMap.areaBaseX;
            int localZ = z - WorldMap.areaBaseZ;
            if (localX < 0 || localZ < 0 || localX >= Static720.mapWidth || localZ >= Static501.mapLength) {
                continue;
            }
            Marker m = e.getValue();
            RspsSceneDraw.renderPolygon(RspsSceneDraw.tilePoly(self.level, localX, localZ, 1, screenX, screenY), m.colour, fill, width);
            if (m.label != null) {
                // Donor: Perspective.getCanvasTextLocation(lp, label, 0) + OverlayUtil.renderTextLocation (shadowed text).
                int[] at = RspsSceneDraw.project(self.level, (localX << 9) + 256, (localZ << 9) + 256, screenX, screenY);
                if (at != null) {
                    if (font == null) {
                        font = Fonts.p11 != null ? Fonts.p11 : RspsHud.font();
                        metrics = Fonts.p11Metrics != null ? Fonts.p11Metrics : RspsHud.metrics();
                    }
                    if (font != null) {
                        int w = RspsHud.width(metrics, m.label);
                        // OverlayUtil.renderTextLocation: black shadow at +1,+1 under the text (RspsHud.text without outline).
                        RspsHud.text(font, m.label, at[0] - w / 2, at[1], m.colour | 0xFF000000, false);
                    }
                }
            }
        }
    }

    /** Minimap.draw, after the hint arrows: GroundMarkerMinimapOverlay ("Draw tiles on minimap"). */
    static void drawMinimap(Toolkit toolkit, Component component, ClippingMask mask, int screenX, int screenY, int selfX, int selfZ) {
        drainPending();
        PlayerEntity self = PlayerEntity.self;
        if (toolkit == null || self == null || !RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".drawOnMinimap")) {
            return;
        }
        load();
        if (marked.isEmpty()) {
            return;
        }
        int yaw = Camera.mode == CameraMode.MODE_FOLLOWCOORD ? (int) Camera.playerCameraYaw & 0x3FFF : (int) Camera.playerCameraYaw + Camera.yawOffset & 0x3FFF;
        int sin = Trig1.SIN[yaw];
        int cos = Trig1.COS[yaw];
        if (Camera.mode != CameraMode.MODE_FOLLOWCOORD) {
            sin = sin * 256 / (Camera.scaleOffset + 256);
            cos = cos * 256 / (Camera.scaleOffset + 256);
        }
        sin = RspsMinimapZoom.scale(sin);
        cos = RspsMinimapZoom.scale(cos);
        int cx = screenX + component.width / 2;
        int cy = screenY + component.height / 2;
        int[] px = new int[4];
        int[] py = new int[4];
        for (Map.Entry<Long, Marker> e : marked.entrySet()) {
            long point = e.getKey();
            if (level(point) != self.level) {
                continue;
            }
            int localX = x(point) - WorldMap.areaBaseX;
            int localZ = z(point) - WorldMap.areaBaseZ;
            if (localX < 0 || localZ < 0 || localX >= Static720.mapWidth || localZ >= Static501.mapLength) {
                continue;
            }
            // Corners SW, NW, NE, SE (donor mp1..mp4) in minimap pixels (4 per tile) from the player, as Minimap.drawMapElement.
            for (int i = 0; i < 4; i++) {
                int dx = (localX + (i == 2 || i == 3 ? 1 : 0)) * 4 - selfX / 128;
                int dz = (localZ + (i == 1 || i == 2 ? 1 : 0)) * 4 - selfZ / 128;
                px[i] = cx + (cos * dx + sin * dz >> 14);
                py[i] = cy - (cos * dz - sin * dx >> 14);
            }
            int colour = e.getValue().colour | 0xFF000000;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) & 3;
                toolkit.line(px[i], py[i], px[j], py[j], colour, 0, mask, screenX, screenY);
            }
        }
    }

    // ---- JSON (donor GroundMarkerPoint via Gson; color as "#AARRGGBB") ------------------------------------------------

    static String toJson(List<Long> points) {
        StringBuilder sb = new StringBuilder("[");
        for (long point : points) {
            Marker m = marked.get(point);
            int x = x(point);
            int z = z(point);
            if (sb.length() > 1) {
                sb.append(',');
            }
            sb.append("{\"regionId\":").append(((x >> 6) << 8) | (z >> 6))
                .append(",\"regionX\":").append(x & 63)
                .append(",\"regionY\":").append(z & 63)
                .append(",\"z\":").append(level(point));
            if (m != null) {
                sb.append(",\"color\":\"#").append(String.format("%08X", m.colour)).append('"');
                if (m.label != null) {
                    sb.append(",\"label\":\"").append(m.label.replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
                }
            }
            sb.append('}');
        }
        return sb.append(']').toString();
    }

    private static final Pattern OBJECT = Pattern.compile("\\{([^{}]*)\\}");
    private static final Pattern INT_FIELD = Pattern.compile("\"(regionId|regionX|regionY|z)\"\\s*:\\s*(-?\\d+)");
    private static final Pattern STRING_FIELD = Pattern.compile("\"(color|label)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    /** The points of a donor export; null when the text is not one. */
    static Map<Long, Marker> fromJson(String text) {
        String t = text.trim();
        if (!t.startsWith("[") || !t.endsWith("]")) {
            return null;
        }
        Map<Long, Marker> out = new LinkedHashMap<Long, Marker>();
        Matcher object = OBJECT.matcher(t);
        while (object.find()) {
            String body = object.group(1);
            int regionId = -1;
            int regionX = -1;
            int regionY = -1;
            int level = 0;
            Matcher f = INT_FIELD.matcher(body);
            while (f.find()) {
                int v = Integer.parseInt(f.group(2));
                switch (f.group(1)) {
                    case "regionId": regionId = v; break;
                    case "regionX": regionX = v; break;
                    case "regionY": regionY = v; break;
                    default: level = v; break;
                }
            }
            if (regionId < 0 || regionX < 0 || regionX > 63 || regionY < 0 || regionY > 63 || level < 0 || level > 3) {
                return null;
            }
            Integer colour = null;
            String label = null;
            Matcher s = STRING_FIELD.matcher(body);
            while (s.find()) {
                String v = s.group(2).replace("\\\"", "\"").replace("\\\\", "\\");
                if (s.group(1).equals("color")) {
                    colour = parseColour(v);
                } else {
                    label = v;
                }
            }
            int x = ((regionId >> 8) << 6) + regionX;
            int z = ((regionId & 0xFF) << 6) + regionY;
            out.put(pack(level, x, z), new Marker(colour == null ? defaultColour() : colour, label));
        }
        return out;
    }

    /** "#AARRGGBB", "#RRGGBB" (opaque) or without '#'; null when not a colour. */
    static Integer parseColour(String text) {
        String v = text.trim();
        if (v.startsWith("#")) {
            v = v.substring(1);
        }
        try {
            if (v.length() == 8) {
                return (int) Long.parseLong(v, 16);
            }
            if (v.length() == 6) {
                return 0xFF000000 | Integer.parseInt(v, 16);
            }
        } catch (NumberFormatException notHex) {
            // fall through
        }
        return null;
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
                    long point = Long.parseLong(value.trim());
                    Integer colour = parseColour(p.getProperty("color." + point, ""));
                    // Tiles saved before per-tile colours (02) have none: the Tile color, as the donor does for old tiles.
                    marked.put(point, new Marker(colour == null ? defaultColour() : colour, p.getProperty("label." + point)));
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
        Properties p = new Properties();
        for (Map.Entry<Long, Marker> e : marked.entrySet()) {
            long point = e.getKey();
            if (points.length() > 0) {
                points.append(',');
            }
            points.append(point);
            p.setProperty("color." + point, String.format("%08x", e.getValue().colour));
            if (e.getValue().label != null) {
                p.setProperty("label." + point, e.getValue().label);
            }
        }
        p.setProperty("points", points.toString());
        try (OutputStream out = new FileOutputStream(f)) {
            p.store(out, "RuneLite Ground Markers (RUNELITE-PLUGINS-12): level<<32 | x<<16 | z, color.<point> aarrggbb, label.<point>");
        } catch (IOException notWritable) {
            System.out.println("[78] ground markers: cannot save " + f + ": " + notWritable.getMessage());
        }
    }

    /** Tests. */
    static void clearForTest() {
        marked.clear();
        pending.clear();
        loaded = true;
    }
}
