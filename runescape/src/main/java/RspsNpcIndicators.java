import com.jagex.game.runetek6.config.npctype.NPCType;
import com.jagex.game.runetek6.config.vartype.TimedVarDomain;
import com.jagex.game.camera.CameraMode;
import com.jagex.graphics.ClippingMask;
import com.jagex.graphics.Font;
import com.jagex.graphics.FontMetrics;
import com.jagex.graphics.Fonts;
import com.jagex.graphics.Toolkit;
import com.jagex.math.Trig1;
import rs2.client.event.keyboard.KeyboardMonitor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * RUNELITE-PLUGINS-12/28 (nachtrun 06-12, owner 05-12 'alle overige plugins'): RuneLite's NPC Indicators
 * (net.runelite.client.plugins.npchighlight, enabled by default, config group "npcindicators").
 * <ul>
 * <li>NpcIndicatorsPlugin.onMenuEntryAdded: Shift + right-click on an npc adds "Tag" / "Un-tag" (this npc, by its index) and
 * "Tag-All" / "Un-tag-All" (its name in "NPCs to highlight"; not offered when a wildcard entry already matches).</li>
 * <li>NpcSceneOverlay: per highlighted npc, in config order - hull (model outline + fill), tile, true tile, south-west tile,
 * south-west true tile, outline (model outline with feather), name above the npc. NpcMinimapOverlay: the name on the minimap.</li>
 * <li>Menu: "Highlight menu style" colours the npc's name and/or level in the right-click menu; dead tagged npcs get the
 * "Dead NPC menu color"; "Ignore dead NPCs" stops highlighting a dying npc; "Ignore pets" skips followers.</li>
 * </ul>
 * "NPCs to highlight" (WildcardMatcher: '*' = anything, case-insensitive) is a TEXT item (RspsHudConfig, kept by the client);
 * Tag-All / Un-tag-All edit it, as in RuneLite.
 * A pet = an npc with a "Pick-up" option (667 has no follower flag). Not built: the per-npc tag colour/style submenus and the
 * respawn timer (RUNELITE-PLUGINS-12 points).
 */
public final class RspsNpcIndicators {

    static final String PLUGIN = "npcindicators";

    static final int ACTION_TAG = 1870;
    static final int ACTION_UNTAG = 1871;
    static final int ACTION_TAG_ALL = 1872;
    static final int ACTION_UNTAG_ALL = 1873;
    // RUNELITE-PLUGINS-12/35: 'Tag color' / 'Tag style' rows (open a sub-menu) and their sub-menu rows.
    static final int ACTION_SUB_COLOR = 1874;
    static final int ACTION_SUB_STYLE = 1875;
    static final int ACTION_SET_COLOR = 1876;
    static final int ACTION_RESET_COLOR = 1877;
    static final int ACTION_SET_STYLE = 1878;
    static final int ACTION_RESET_STYLE = 1879;
    /** RUNELITE-PLUGINS-12/56: createTagColorMenu 'Pick color' (RuneLite colour chooser). */
    static final int ACTION_PICK_COLOR = 1880;
    /** Colours chosen in the (non-modal, Swing) picker, applied on the game thread in render. */
    private static final java.util.Queue<Runnable> pending = new java.util.concurrent.ConcurrentLinkedQueue<Runnable>();
    /** NpcIndicatorsPlugin STYLE_* and the names of its 'Tag style' sub-menu, same order. */
    static final String[] STYLES = {"hull", "tile", "truetile", "swtile", "swtruetile", "outline"};
    static final String[] STYLE_NAMES = {"Hull", "Tile", "True tile", "South-west tile", "South-west true tile", "Outline"};
    /** createTagColorMenu default colours: RED, GREEN, BLUE, YELLOW, MAGENTA (java.awt.Color). */
    static final int[] DEFAULT_COLOURS = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFFFF00FF};
    private static final int LOW = 2000;
    private static final int KEY_SHIFT = 81;
    /** Npc names are drawn this high above the npc's tile (RuneLite: npc.getLogicalHeight() + 40). */
    private static final int NAME_EXTRA_HEIGHT = 40;

    static final String[] MENU_STYLES = {"NONE", "LEVEL", "NAME", "BOTH"};
    static final String[] MENU_STYLE_NAMES = {"None", "Level", "Name", "Both"};

    /** Npc indices tagged with "Tag" (RuneLite npcTags: by index, for this session). */
    private static final Set<Integer> tagged = new HashSet<Integer>();
    /** "NPCs to highlight", in the order they were added. */
    private static final List<String> names = new ArrayList<String>();
    private static boolean loaded;

    private RspsNpcIndicators() {
    }

    // ---- which npcs ------------------------------------------------------------------------------------------------------

    static NPCType type(NPCEntity npc) {
        NPCType type = npc.type;
        if (type != null && type.multinpcs != null) {
            type = type.getMultiNPC(TimedVarDomain.instance);
        }
        return type;
    }

    static String name(NPCEntity npc) {
        NPCType type = type(npc);
        String name = type != null && npc.type != null && npc.type.multinpcs != null ? type.name : npc.name;
        return name == null ? null : name.replace(' ', ' ');
    }

    /** RuneLite WildcardMatcher.matches: '*' = any text, the rest literal, case-insensitive, whole name. */
    static boolean wildcard(String pattern, String name) {
        String[] parts = pattern.split("\\*", -1);
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                regex.append(".*");
            }
            regex.append(Pattern.quote(parts[i]));
        }
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE).matcher(name).matches();
    }

    static boolean nameMatches(String name) {
        if (name == null) {
            return false;
        }
        load();
        for (String n : names) {
            if (wildcard(n, name)) {
                return true;
            }
        }
        return false;
    }

    static boolean isPet(NPCType type) {
        if (type == null || type.op == null) {
            return false;
        }
        for (String op : type.op) {
            if (op != null && op.equalsIgnoreCase("Pick-up")) {
                return true;
            }
        }
        return false;
    }

    static boolean isDead(NPCEntity npc) {
        return npc.healthClock > 0 && npc.healthPercentage == 0;
    }

    /** True when [npc] is highlighted now (tagged or its name listed; not a pet / dead one when those are ignored). */
    static boolean highlighted(NPCEntity npc) {
        if (!RspsHudConfig.enabled(PLUGIN) || npc == null || !npc.hasType()) {
            return false;
        }
        if (!tagged.contains(npc.slot) && !nameMatches(name(npc))) {
            return false;
        }
        if (RspsHudConfig.bool(PLUGIN + ".ignorePets") && isPet(type(npc))) {
            return false;
        }
        return !(RspsHudConfig.bool(PLUGIN + ".ignoreDeadNpcs") && isDead(npc));
    }

    // ---- menu -----------------------------------------------------------------------------------------------------------

    /** MiniMenu.addNpcEntries, before the npc's own options: Shift held = Tag / Un-tag and Tag-All / Un-tag-All. */
    static void addMenuEntries(NPCEntity npc, String target) {
        if (!RspsHudConfig.enabled(PLUGIN) || npc == null) {
            return;
        }
        KeyboardMonitor keys = KeyboardMonitor.instance;
        if (keys == null || !keys.isPressed(KEY_SHIFT)) {
            return;
        }
        String name = name(npc);
        if (name == null) {
            return;
        }
        load();
        boolean nameMatch = false;
        boolean wildcardMatch = false;
        for (String n : names) {
            if (n.equalsIgnoreCase(name)) {
                nameMatch = true;
            } else if (wildcard(n, name)) {
                wildcardMatch = true;
            }
        }
        boolean idTagged = tagged.contains(npc.slot);
        // RuneLite createMenuEntry(-1), (-2), (-3), (-4): below the npc's options Tag, Tag-All, then - only for an npc that is tagged
        // (by index, name or wildcard) - 'Tag color' and 'Tag style', each opening a sub-menu. The menu lists the entry added last
        // on top, so they are added bottom-up.
        NPCType t = type(npc);
        menuNpcId = t == null ? -1 : npcId(npc);
        if ((idTagged || nameMatch || wildcardMatch) && menuNpcId >= 0) {
            subStyle = styleMenu(name);
            subColour = colourMenu(name);
            MiniMenu.addEntryInner(false, -1, npc.slot, 0, 0, "Tag style", ACTION_SUB_STYLE + LOW, true, -1, target, npc.slot, false);
            MiniMenu.addEntryInner(false, -1, npc.slot, 0, 0, "Tag color", ACTION_SUB_COLOR + LOW, true, -1, target, npc.slot, false);
        } else {
            subStyle = null;
            subColour = null;
        }
        if (!wildcardMatch) {
            MiniMenu.addEntryInner(false, -1, npc.slot, 0, 0, nameMatch ? "Un-tag-All" : "Tag-All", (nameMatch ? ACTION_UNTAG_ALL : ACTION_TAG_ALL) + LOW,
                true, -1, target, npc.slot, false);
        }
        boolean idMatch = tagged.contains(npc.slot);
        MiniMenu.addEntryInner(false, -1, npc.slot, 0, 0, idMatch ? "Un-tag" : "Tag", (idMatch ? ACTION_UNTAG : ACTION_TAG) + LOW, true, -1, target,
            npc.slot, false);
    }

    /** The target text of [npc]'s menu entries: "Highlight menu style" and the dead npc colour (RuneLite highlightedNpcMenuEntry). */
    static String menuTarget(NPCEntity npc, String plainName, String levelSuffix, String normal) {
        if (!RspsHudConfig.enabled(PLUGIN) || npc == null || (!tagged.contains(npc.slot) && !nameMatches(name(npc)))) {
            return normal;
        }
        if (isDead(npc)) {
            int dead = RspsHudConfig.colour(PLUGIN + ".deadNpcMenuColor");
            if ((dead >>> 24) != 0) {
                return "<col=" + hex(dead) + ">" + plainName + levelSuffix.replaceAll("<col=[0-9a-fA-F]+>", "<col=" + hex(dead) + ">");
            }
        }
        if (!highlighted(npc)) {
            return normal;
        }
        String style = RspsHudConfig.get(PLUGIN + ".highlightMenuStyle");
        String colour = "<col=" + hex(colour(npc)) + ">";
        boolean name = "NAME".equals(style) || "BOTH".equals(style);
        boolean level = "LEVEL".equals(style) || "BOTH".equals(style);
        if (!name && !level) {
            return normal;
        }
        String suffix = level ? levelSuffix.replaceAll("<col=[0-9a-fA-F]+>", colour) : levelSuffix;
        return (name ? colour : "<col=ffff00>") + plainName + suffix;
    }

    private static String hex(int argb) {
        return String.format("%06x", argb & 0xFFFFFF);
    }

    static boolean handle(int action, long v1) {
        int index = (int) v1;
        switch (action) {
            case ACTION_SUB_COLOR:
            case ACTION_SUB_STYLE:
                return true; // the row only opens its sub-menu
            case ACTION_SET_COLOR:
                if (menuNpcId >= 0 && index >= 0 && index < menuColours.length) {
                    RspsHudConfig.setText(colourKey(menuNpcId), String.format("%08x", menuColours[index]));
                }
                return true;
            case ACTION_PICK_COLOR:
                if (menuNpcId >= 0) {
                    final int npcId = menuNpcId;
                    int stored = storedColour(npcId);
                    int start = stored != 0 ? stored : RspsHudConfig.colour(PLUGIN + ".npcColor");
                    RspsColorPicker.pick(null, "Tag color", new java.awt.Color(start, true),
                        picked -> pending.add(() -> applyPicked(npcId, picked.getRGB())));
                }
                return true;
            case ACTION_RESET_COLOR:
                if (menuNpcId >= 0) {
                    RspsHudConfig.setText(colourKey(menuNpcId), "");
                }
                return true;
            case ACTION_SET_STYLE:
                if (menuNpcId >= 0 && index >= 0 && index < STYLES.length) {
                    RspsHudConfig.setText(styleKey(menuNpcId), STYLES[index]);
                }
                return true;
            case ACTION_RESET_STYLE:
                if (menuNpcId >= 0) {
                    RspsHudConfig.setText(styleKey(menuNpcId), "");
                }
                return true;
            case ACTION_TAG:
                tagged.add(index);
                return true;
            case ACTION_UNTAG:
                tagged.remove(index);
                return true;
            case ACTION_TAG_ALL:
            case ACTION_UNTAG_ALL: {
                NPCEntityNode node = (NPCEntityNode) NPCList.local.get(index);
                String name = node == null ? null : name(node.npc);
                if (name == null) {
                    return true;
                }
                load();
                boolean removed = false;
                for (int i = names.size() - 1; i >= 0; i--) {
                    if (names.get(i).equalsIgnoreCase(name)) {
                        names.remove(i);
                        removed = true;
                    }
                }
                if (!removed) {
                    names.add(name);
                }
                save();
                return true;
            }
            default:
                return false;
        }
    }

    // ---- respawn timer (RUNELITE-PLUGINS-12/56, NpcIndicatorsPlugin memorizeNpc / validateSpawnedNpcs, NpcRespawnOverlay) ----

    /** MAX_RESPAWN_TIME_TICKS / MAX_ACTOR_VIEW_RANGE. */
    static final int MAX_RESPAWN_TICKS = 500;
    static final int VIEW_RANGE = 15;

    /** MemorizedNpc: per npc index, its last world tile, size, the tick it died on (-1 = alive) and its learned respawn time. */
    static final class Memorized {
        int worldX, worldZ, level, size;
        int diedOnTick = -1;
        int respawnTime = -1;
        long diedAtMillis;
    }

    static final java.util.Map<Integer, Memorized> memorized = new java.util.HashMap<Integer, Memorized>();
    /** deadNpcsToDisplay: indexes whose respawn time is known and that are now dead. */
    static final java.util.Map<Integer, Memorized> dead = new java.util.HashMap<Integer, Memorized>();

    /** The server tick count (NPCList.clock counts the npc update packets, one per tick). */
    static int tick() {
        return NPCList.clock;
    }

    private static boolean inView(int worldX, int worldZ) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null) {
            return false;
        }
        int sx = self.pathX[0] + WorldMap.areaBaseX;
        int sz = self.pathZ[0] + WorldMap.areaBaseZ;
        return Math.max(Math.abs(sx - worldX), Math.abs(sz - worldZ)) < VIEW_RANGE;
    }

    /** onNpcSpawned + validateSpawnedNpcs: a highlighted npc (re)appears; learn the respawn time if it died in view. */
    static void npcSpawned(NPCEntity npc) {
        if (npc == null || npc.type == null || !highlighted(npc)) {
            return;
        }
        Memorized mn = memorized.get(npc.slot);
        if (mn == null) {
            mn = new Memorized();
            memorized.put(npc.slot, mn);
        }
        int wx = npc.pathX[0] + WorldMap.areaBaseX;
        int wz = npc.pathZ[0] + WorldMap.areaBaseZ;
        if (mn.diedOnTick != -1 && inView(wx, wz)) {
            int respawn = tick() - mn.diedOnTick;
            if ((mn.respawnTime == -1 || respawn < mn.respawnTime) && respawn > 0 && respawn <= MAX_RESPAWN_TICKS) {
                mn.respawnTime = respawn;
            }
        }
        mn.diedOnTick = -1;
        mn.worldX = wx;
        mn.worldZ = wz;
        mn.level = npc.level;
        mn.size = Math.max(1, npc.type.size);
        dead.remove(npc.slot);
    }

    /** onNpcDespawned: a highlighted npc that disappears in view (died) starts its countdown when its respawn time is known. */
    static void npcDespawned(NPCEntity npc) {
        if (npc == null || npc.type == null) {
            return;
        }
        // RuneLite onNpcDespawned looks at memorizedNpcs, not at the highlight: a dying npc is no longer 'highlighted' while
        // 'Ignore dead NPCs' is on (the default), so check the tag / name list itself.
        String name = name(npc);
        if (!RspsHudConfig.enabled(PLUGIN) || !(tagged.contains(npc.slot) || memorized.containsKey(npc.slot) || (name != null && nameMatches(name)))) {
            return;
        }
        int wx = npc.pathX[0] + WorldMap.areaBaseX;
        int wz = npc.pathZ[0] + WorldMap.areaBaseZ;
        if (!inView(wx, wz)) {
            return;
        }
        // RuneLite memorizes an npc as soon as it is tagged / its name is listed (onMenuOptionClicked, rebuild); here at the
        // latest when it dies, so the first kill after tagging already teaches the respawn time.
        Memorized mn = memorized.get(npc.slot);
        if (mn == null) {
            mn = new Memorized();
            mn.worldX = wx; // until it respawns somewhere: then the respawn tile (getPossibleRespawnLocations)
            mn.worldZ = wz;
            mn.level = npc.level;
            mn.size = Math.max(1, npc.type.size);
            memorized.put(npc.slot, mn);
        }
        mn.diedOnTick = tick();
        mn.diedAtMillis = System.currentTimeMillis();
        if (mn.respawnTime != -1) {
            dead.put(npc.slot, mn);
        }
    }

    /** NpcRespawnOverlay: the respawn tile and the seconds left ("#0.0"), white. */
    static void renderRespawns(int screenX, int screenY) {
        if (dead.isEmpty() || !RspsHudConfig.bool(PLUGIN + ".showRespawnTimer")) {
            return;
        }
        PlayerEntity self = PlayerEntity.self;
        int fill = RspsHudConfig.colour(PLUGIN + ".fillColor");
        int outline = RspsHudConfig.colour(PLUGIN + ".npcColor");
        double width = RspsHudConfig.decimal(PLUGIN + ".borderWidth", 2.0);
        long now = System.currentTimeMillis();
        for (java.util.Iterator<Memorized> it = dead.values().iterator(); it.hasNext(); ) {
            Memorized mn = it.next();
            // removeOldHighlightedRespawns
            if (mn.diedOnTick + mn.respawnTime <= tick() + 1 && now - mn.diedAtMillis > mn.respawnTime * 600L) {
                it.remove();
                continue;
            }
            if (self == null || mn.level != self.level) {
                continue;
            }
            int lx = mn.worldX - WorldMap.areaBaseX;
            int lz = mn.worldZ - WorldMap.areaBaseZ;
            if (lx < 0 || lz < 0 || lx >= Static720.mapWidth || lz >= Static501.mapLength) {
                continue;
            }
            RspsSceneDraw.renderPolygon(RspsSceneDraw.tilePoly(mn.level, lx, lz, mn.size, screenX, screenY), outline, fill, width);
            double left = Math.max(0.0, mn.respawnTime * 0.6 - (now - mn.diedAtMillis) / 1000.0);
            String text = respawnText(left);
            int[] p = RspsSceneDraw.project(mn.level, lx * 512 + mn.size * 256, lz * 512 + mn.size * 256, screenX, screenY);
            if (p != null) {
                FontMetrics metrics = RspsHud.metrics();
                RspsHud.text(RspsHud.font(), text, p[0] - RspsHud.width(metrics, text) / 2, p[1] + 5, 0xFFFFFFFF, true);
            }
        }
    }

    /** TIME_LEFT_FORMATTER "#0.0" (Locale-independent: always a dot). */
    static String respawnText(double seconds) {
        long tenths = Math.round(seconds * 10);
        return (tenths / 10) + "." + (tenths % 10);
    }

    /** Called when an npc index is freed (RuneLite onNpcDespawned keeps tags only while the npc exists). */
    static void forget(int index) {
        tagged.remove(index);
    }

    // ---- scene ----------------------------------------------------------------------------------------------------------

    /** RspsModelOutline.npcRendered: "Highlight hull" (outline + fill) / "Highlight outline" (feathered outline), or null. */
    static RspsModelOutline.Request outlineFor(NPCEntity npc) {
        if (!highlighted(npc)) {
            return null;
        }
        int colour = colour(npc);
        int width = (int) Math.max(1, Math.round(RspsHudConfig.decimal(PLUGIN + ".borderWidth", 2.0)));
        if (drawsStyle(npc, 0)) {
            return new RspsModelOutline.Request(colour, width, 0, RspsHudConfig.colour(PLUGIN + ".fillColor"));
        }
        if (drawsStyle(npc, 5)) {
            return new RspsModelOutline.Request(colour, width, RspsHudConfig.integer(PLUGIN + ".outlineFeather"), 0);
        }
        return null;
    }

    /** RspsHud.render, scene pass: tiles and names of the highlighted npcs on the player's level. */
    static void render(int screenX, int screenY) {
        runPending();
        PlayerEntity self = PlayerEntity.self;
        if (self == null || RspsCinematic.active || !RspsHudConfig.enabled(PLUGIN) || Toolkit.active == null) {
            return;
        }
        boolean drawNames = RspsHudConfig.bool(PLUGIN + ".drawNames");
        int fill = RspsHudConfig.colour(PLUGIN + ".fillColor");
        double width = RspsHudConfig.decimal(PLUGIN + ".borderWidth", 2.0);
        for (int i = 0; i < NPCList.size; i++) {
            NPCEntityNode node = (NPCEntityNode) NPCList.local.get(NPCList.slots[i]);
            if (node == null) {
                continue;
            }
            NPCEntity npc = node.npc;
            if (npc.level != self.level || !highlighted(npc)) {
                continue;
            }
            // RUNELITE-PLUGINS-12/35 (highlightedNpc): a 'Tag style' of this npc id replaces the global style settings.
            boolean tile = drawsStyle(npc, 1);
            boolean trueTile = drawsStyle(npc, 2);
            boolean sw = drawsStyle(npc, 3);
            boolean swTrue = drawsStyle(npc, 4);
            if (!tile && !trueTile && !sw && !swTrue && !drawNames) {
                continue;
            }
            int outline = colour(npc);
            NPCType type = type(npc);
            int size = type == null ? 1 : Math.max(1, type.size);
            // npc.x / npc.z = the fine centre of its footprint (smooth movement); pathX[0] / pathZ[0] = its south-west server tile.
            if (tile) {
                RspsSceneDraw.renderPolygon(finePoly(npc.level, npc.x - size * 256, npc.z - size * 256, size, screenX, screenY), outline, fill, width);
            }
            if (trueTile) {
                RspsSceneDraw.renderPolygon(RspsSceneDraw.tilePoly(npc.level, npc.pathX[0], npc.pathZ[0], size, screenX, screenY), outline, fill, width);
            }
            if (sw) {
                // RuneLite renderSouthWestTile: one tile at the (smooth) south-west corner of the npc's footprint.
                RspsSceneDraw.renderPolygon(finePoly(npc.level, npc.x - size * 256, npc.z - size * 256, 1, screenX, screenY), outline, fill, width);
            }
            if (swTrue) {
                RspsSceneDraw.renderPolygon(RspsSceneDraw.tilePoly(npc.level, npc.pathX[0], npc.pathZ[0], 1, screenX, screenY), outline, fill, width);
            }
            if (drawNames) {
                drawName(npc, outline, screenX, screenY);
            }
        }
        renderRespawns(screenX, screenY);
    }

    /** A size x size square whose south-west corner is the fine point (fineX, fineZ), projected; null when a corner is off screen. */
    private static int[][] finePoly(int level, int fineX, int fineZ, int size, int screenX, int screenY) {
        int[][] c = {
            RspsSceneDraw.project(level, fineX, fineZ, screenX, screenY),
            RspsSceneDraw.project(level, fineX, fineZ + size * 512, screenX, screenY),
            RspsSceneDraw.project(level, fineX + size * 512, fineZ + size * 512, screenX, screenY),
            RspsSceneDraw.project(level, fineX + size * 512, fineZ, screenX, screenY),
        };
        for (int[] p : c) {
            if (p == null) {
                return null;
            }
        }
        return c;
    }

    private static void drawName(NPCEntity npc, int colour, int screenX, int screenY) {
        String name = name(npc);
        if (name == null) {
            return;
        }
        Static418.method7860(npc.level, npc.z, npc.getY() + NAME_EXTRA_HEIGHT, npc.x, 0);
        if (OverlayManager.hitmarkpos[0] < 0) {
            return;
        }
        Font font = Fonts.p12 != null ? Fonts.p12 : RspsHud.font();
        FontMetrics metrics = Fonts.p12Metrics != null ? Fonts.p12Metrics : RspsHud.metrics();
        int x = screenX + OverlayManager.hitmarkpos[0] - RspsHud.width(metrics, name) / 2;
        int y = screenY + OverlayManager.hitmarkpos[1];
        RspsHud.text(font, name, x, y, colour | 0xFF000000, false);
    }

    /** Minimap.java, after the ground markers: "Draw names on minimap" (NpcMinimapOverlay, the name at the npc's dot). */
    static void drawMinimap(Toolkit toolkit, Component component, ClippingMask mask, int screenX, int screenY, int selfX, int selfZ) {
        PlayerEntity self = PlayerEntity.self;
        if (toolkit == null || self == null || !RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".drawMinimapNames")) {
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
        int radius = Math.min(component.width, component.height) / 2 - 4;
        Font font = Fonts.p11 != null ? Fonts.p11 : RspsHud.font();
        FontMetrics metrics = Fonts.p11Metrics != null ? Fonts.p11Metrics : RspsHud.metrics();
        for (int i = 0; i < NPCList.size; i++) {
            NPCEntityNode node = (NPCEntityNode) NPCList.local.get(NPCList.slots[i]);
            if (node == null || node.npc.level != self.level || !highlighted(node.npc)) {
                continue;
            }
            NPCEntity npc = node.npc;
            int dx = npc.x / 128 - selfX / 128;
            int dz = npc.z / 128 - selfZ / 128;
            int px = cx + (cos * dx + sin * dz >> 14);
            int py = cy - (cos * dz - sin * dx >> 14);
            if ((px - cx) * (px - cx) + (py - cy) * (py - cy) > radius * radius) {
                continue;
            }
            String name = name(npc);
            if (name != null) {
                RspsHud.text(font, name, px - RspsHud.width(metrics, name) / 2, py - 2, colour(npc) | 0xFF000000, false);
            }
        }
    }

    // ---- per npc id: 'Tag color' / 'Tag style' (RUNELITE-PLUGINS-12/35) ------------------------------------------------

    /** The npc's id for the per-id settings (RuneLite npc.getId(): the base type, not a transformed one). */
    static int npcId(NPCEntity npc) {
        return npc == null || npc.type == null ? -1 : npc.type.id;
    }

    /** RuneLite config keys highlightcolor_<id> / tagstyle_<id>, kept beside "NPCs to highlight" (client text settings). */
    static String colourKey(int npcId) {
        return PLUGIN + ".highlightcolor_" + npcId;
    }

    static String styleKey(int npcId) {
        return PLUGIN + ".tagstyle_" + npcId;
    }

    /** getNpcHighlightColor: the colour stored for [npcId] (ARGB), or 0 when none. */
    static int storedColour(int npcId) {
        String v = npcId < 0 ? "" : RspsHudConfig.text(colourKey(npcId));
        if (v.isEmpty()) {
            return 0;
        }
        try {
            return (int) Long.parseLong(v, 16);
        } catch (NumberFormatException bad) {
            return 0;
        }
    }

    /** getNpcTagStyle: the style index (STYLES) stored for [npcId], or -1. */
    static int storedStyle(int npcId) {
        String v = npcId < 0 ? "" : RspsHudConfig.text(styleKey(npcId));
        for (int i = 0; i < STYLES.length; i++) {
            if (STYLES[i].equals(v)) {
                return i;
            }
        }
        return -1;
    }

    /** MoreObjects.firstNonNull(getNpcHighlightColor(id), config.highlightColor()). */
    static int colour(NPCEntity npc) {
        int c = storedColour(npcId(npc));
        return c != 0 ? c : RspsHudConfig.colour(PLUGIN + ".npcColor");
    }

    private static final String[] STYLE_KEYS = {"highlightHull", "highlightTile", "highlightTrueTile", "highlightSouthWestTile",
        "highlightSouthWestTrueTile", "highlightOutline"};

    /** highlightedNpc: style [style] (STYLES index) is drawn for [npc] - its own 'Tag style' if set, else the global setting. */
    static boolean drawsStyle(NPCEntity npc, int style) {
        int own = storedStyle(npcId(npc));
        return own >= 0 ? own == style : RspsHudConfig.bool(PLUGIN + "." + STYLE_KEYS[style]);
    }

    /** The npc id of the menu that is open now (its sub-menus act on it), and the colours its 'Tag color' sub-menu offers. */
    private static int menuNpcId = -1;
    private static int[] menuColours = new int[0];
    private static MiniMenuEntry subColour;
    private static MiniMenuEntry subStyle;

    /** 'Pick color' result (RuneLite: configManager.setConfiguration(highlightcolor_<id>)), run on the game thread. */
    static void applyPicked(int npcId, int argb) {
        RspsHudConfig.setText(colourKey(npcId), String.format("%08x", argb));
    }

    /** For the regression test: run what the colour picker queued. */
    static void runPending() {
        for (Runnable r; (r = pending.poll()) != null; ) {
            r.run();
        }
    }

    /** createTagColorMenu: up to 5 colours used by npcs in view, filled up with the defaults; Reset when one is stored. */
    private static MiniMenuEntry colourMenu(String title) {
        java.util.List<Integer> colours = new ArrayList<Integer>();
        for (int i = 0; i < NPCList.size && colours.size() < 5; i++) {
            NPCEntityNode node = (NPCEntityNode) NPCList.local.get(NPCList.slots[i]);
            int c = node == null ? 0 : storedColour(npcId(node.npc));
            if (c != 0 && !colours.contains(c)) {
                colours.add(c);
            }
        }
        for (int c : DEFAULT_COLOURS) {
            if (colours.size() < 5 && !colours.contains(c)) {
                colours.add(c);
            }
        }
        menuColours = new int[colours.size()];
        MiniMenuEntry sub = new MiniMenuEntry(title);
        for (int i = 0; i < colours.size(); i++) {
            menuColours[i] = colours.get(i);
            subRow(sub, "<col=" + hex(colours.get(i)) + ">Set color", ACTION_SET_COLOR, i);
        }
        subRow(sub, "Pick color", ACTION_PICK_COLOR, 0);
        if (storedColour(menuNpcId) != 0) {
            subRow(sub, "Reset", ACTION_RESET_COLOR, 0);
        }
        return sub;
    }

    /** createTagStyleMenu: the six styles, Reset when one is stored. */
    private static MiniMenuEntry styleMenu(String title) {
        MiniMenuEntry sub = new MiniMenuEntry(title);
        for (int i = 0; i < STYLE_NAMES.length; i++) {
            subRow(sub, STYLE_NAMES[i], ACTION_SET_STYLE, i);
        }
        if (storedStyle(menuNpcId) >= 0) {
            subRow(sub, "Reset", ACTION_RESET_STYLE, 0);
        }
        return sub;
    }

    private static void subRow(MiniMenuEntry sub, String op, int action, int index) {
        sub.innerEntries.add(new MiniMenuEntryInner(op, "", -1, action, -1, index, 0, 0, false, false, 0L, true));
        sub.size++;
    }

    /** MiniMenu (mouse on a row of the open menu): the sub-menu a 'Tag color' / 'Tag style' row opens, or null. */
    static MiniMenuEntry submenu(MiniMenuEntryInner row) {
        if (row == null) {
            return null;
        }
        int a = row.action >= LOW ? row.action - LOW : row.action;
        return a == ACTION_SUB_COLOR ? subColour : a == ACTION_SUB_STYLE ? subStyle : null;
    }

    // ---- the name list --------------------------------------------------------------------------------------------------

    /** "NPCs to highlight" as RuneLite shows it: "npc1, npc2". */
    static String list() {
        load();
        StringBuilder b = new StringBuilder();
        for (String n : names) {
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(n);
        }
        return b.toString();
    }

    static final String LIST_KEY = PLUGIN + ".npcToHighlight";
    /** The text the list was parsed from last (re-parsed when the player edits the text box). */
    private static String parsedFrom;

    /** RuneLite getHighlights: the comma list of the "NPCs to highlight" text item, trimmed, empty parts dropped. */
    private static void load() {
        String text = RspsHudConfig.text(LIST_KEY);
        if (loaded && text.equals(parsedFrom)) {
            return;
        }
        loaded = true;
        parsedFrom = text;
        names.clear();
        for (String n : text.split(",")) {
            String t = n.trim();
            if (!t.isEmpty()) {
                names.add(t);
            }
        }
    }

    /** RuneLite config.setNpcToHighlight(Text.toCSV(list)). */
    private static void save() {
        String text = list();
        RspsHudConfig.setText(LIST_KEY, text);
        parsedFrom = text;
    }

    /** Tests. */
    static void clearForTest() {
        memorized.clear();
        dead.clear();
        tagged.clear();
        names.clear();
        RspsHudConfig.clearTextsForTest();
        loaded = false;
        parsedFrom = null;
    }
}
