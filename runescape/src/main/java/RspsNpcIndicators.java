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
        // RuneLite createMenuEntry(-1), (-2): below the npc's options, Tag first, then Tag-All under it. The menu lists the
        // entry added last on top, so Tag-All is added first.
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
        String colour = "<col=" + hex(RspsHudConfig.colour(PLUGIN + ".npcColor")) + ">";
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
        int colour = RspsHudConfig.colour(PLUGIN + ".npcColor");
        int width = (int) Math.max(1, Math.round(RspsHudConfig.decimal(PLUGIN + ".borderWidth", 2.0)));
        if (RspsHudConfig.bool(PLUGIN + ".highlightHull")) {
            return new RspsModelOutline.Request(colour, width, 0, RspsHudConfig.colour(PLUGIN + ".fillColor"));
        }
        if (RspsHudConfig.bool(PLUGIN + ".highlightOutline")) {
            return new RspsModelOutline.Request(colour, width, RspsHudConfig.integer(PLUGIN + ".outlineFeather"), 0);
        }
        return null;
    }

    /** RspsHud.render, scene pass: tiles and names of the highlighted npcs on the player's level. */
    static void render(int screenX, int screenY) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || RspsCinematic.active || !RspsHudConfig.enabled(PLUGIN) || Toolkit.active == null) {
            return;
        }
        boolean tile = RspsHudConfig.bool(PLUGIN + ".highlightTile");
        boolean trueTile = RspsHudConfig.bool(PLUGIN + ".highlightTrueTile");
        boolean sw = RspsHudConfig.bool(PLUGIN + ".highlightSouthWestTile");
        boolean swTrue = RspsHudConfig.bool(PLUGIN + ".highlightSouthWestTrueTile");
        boolean drawNames = RspsHudConfig.bool(PLUGIN + ".drawNames");
        if (!tile && !trueTile && !sw && !swTrue && !drawNames) {
            return;
        }
        int outline = RspsHudConfig.colour(PLUGIN + ".npcColor");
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
        int colour = RspsHudConfig.colour(PLUGIN + ".npcColor") | 0xFF000000;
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
                RspsHud.text(font, name, px - RspsHud.width(metrics, name) / 2, py - 2, colour, false);
            }
        }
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
        tagged.clear();
        names.clear();
        RspsHudConfig.clearTextsForTest();
        loaded = false;
        parsedFrom = null;
    }
}
