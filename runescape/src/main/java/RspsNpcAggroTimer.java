import com.jagex.graphics.Toolkit;
import com.jagex.game.runetek6.config.npctype.NPCType;

/**
 * RUNELITE-PLUGINS-12/29 (nachtrun 06-12): RuneLite's NPC Aggression Timer (net.runelite.client.plugins.npcunaggroarea,
 * "NPC Aggression Timer", enabled by default; config group "npcUnaggroArea").
 * <p>
 * RuneLite works out OSRS's two unknown 21x21 areas from where the player walks. THIS server's rule is different and exact
 * (server npc_aggro.plugin.kts + PlayerPreSynchronizationTask): an aggressive npc stops attacking a player 1000 ticks (10 minutes,
 * NpcParams.DEFAULT_AGGRO_TIMER) after his last map build, and the map is rebuilt when he comes within 15 tiles of the edge of the
 * 104x104 map = when he leaves the square of local tiles 16..87. So here the timer restarts at every map build ({@link #mapBuilt},
 * called from the client's map loader) and the area lines are that square - no calibration ("Uncalibrated" infobox) needed.
 * <ul>
 * <li>Active (NpcAggroAreaPlugin.checkAreaNpcs/isNpcMatch): "Always active", or an npc near by whose name is in "NPC names"
 * (wildcards) and that is not cowardly (combat level > 0 and the player's level <= 2x its level, or in the Wilderness).</li>
 * <li>AggressionTimer infobox: the time left, white, red in the last minute; tooltip "Time until NPCs become unaggressive".</li>
 * <li>NpcAggroAreaOverlay: the area lines, "Aggressive color" while the timer runs, "Unaggressive color" after; "Hide when out of
 * combat" = only while the player's health bar shows (RuneLite getHealthScale != -1).</li>
 * <li>"Notify expiration": "NPC aggression has expired!" once when the timer ends (here a chat notification, RspsHud.notify).</li>
 * </ul>
 * "Show on slayer task": an npc the server marks as a task target (RspsSlayer) makes it active too.
 */
final class RspsNpcAggroTimer {

    static final String PLUGIN = "npcunaggroarea";

    /** Server NpcParams.DEFAULT_AGGRO_TIMER: 1000 ticks = 600 s (RuneLite AGGRESSIVE_TIME_DURATION 600 s). */
    static final int AGGRESSIVE_TICKS = 1000;
    /** Server PlayerPreSynchronizationTask: rebuild at local <= 15 or >= 104 - 15 - 1 = 88. */
    static final int AREA_MIN = 16;
    static final int AREA_MAX = 88;
    /** RuneLite: ItemID.ARCEUUS_CORPSE_DEMON_INITIAL (Ensouled demon head) is not in this cache; Infernal ashes, the arch demon's. */
    static final int ICON_ITEM = 20268;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF6666; // RuneLite Color.RED.brighter()

    /** When the current map was built (RspsHud.now() ms), 0 = no map yet. */
    static long builtAt;
    static boolean active;
    private static boolean notifyOnce;

    private RspsNpcAggroTimer() {
    }

    /** The client loaded a new map (Static684): the server's tolerance clock restarts. */
    static void mapBuilt() {
        builtAt = RspsHud.now();
        notifyOnce = true;
    }

    static long endTime() {
        return builtAt + AGGRESSIVE_TICKS * 600L;
    }

    static boolean expired() {
        return builtAt == 0 || RspsHud.now() >= endTime();
    }

    /** RuneLite isNpcMatch: listed name, and not a cowardly npc for this player (outside the Wilderness). */
    static boolean matches(String name, int npcLevel, int playerLevel, boolean wilderness) {
        if (name == null) {
            return false;
        }
        boolean listed = false;
        for (String n : RspsHudConfig.text(PLUGIN + ".npcUnaggroNames").split(",")) {
            String t = n.trim();
            if (!t.isEmpty() && RspsNpcIndicators.wildcard(t, name.replace(' ', ' '))) {
                listed = true;
                break;
            }
        }
        if (!listed) {
            return false;
        }
        return !(npcLevel > 0 && playerLevel > npcLevel * 2 && !wilderness);
    }

    /** Recomputed every frame (RuneLite: on npc spawn / config change / game tick). */
    private static void updateActive(PlayerEntity self) {
        active = RspsHudConfig.bool(PLUGIN + ".npcUnaggroAlwaysActive");
        if (active) {
            return;
        }
        boolean wilderness = RspsWildyLines.inWilderness();
        for (int i = 0; i < NPCList.size; i++) {
            NPCEntityNode node = (NPCEntityNode) NPCList.local.get(NPCList.slots[i]);
            if (node == null || !node.npc.hasType()) {
                continue;
            }
            NPCType type = RspsNpcIndicators.type(node.npc);
            boolean onTask = RspsHudConfig.bool(PLUGIN + ".showOnSlayerTask") && RspsSlayer.isTarget(node.npc);
            if ((onTask || matches(RspsNpcIndicators.name(node.npc), node.npc.combatLevel, self.combatLevel, wilderness)) && type != null) {
                active = true;
                return;
            }
        }
    }

    /** Infobox of this frame + the expiry notification. */
    static void addInfoboxes() {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || !RspsHudConfig.enabled(PLUGIN) || builtAt == 0) {
            active = false;
            return;
        }
        updateActive(self);
        long now = RspsHud.now();
        long end = endTime();
        if (active && notifyOnce && now >= end) {
            if (RspsHudConfig.bool(PLUGIN + ".notifyExpire")) {
                RspsHud.notify("NPC aggression has expired!");
            }
            notifyOnce = false;
        }
        if (!active || !RspsHudConfig.bool(PLUGIN + ".npcUnaggroShowTimer") || now >= end) {
            return;
        }
        int colour = end - now < 60_000L ? RED : WHITE;
        RspsInfoBoxes.add(RspsSprites.item(ICON_ITEM), RspsHud.countdown(end), colour, "Time until NPCs become unaggressive");
    }

    /** Scene pass: the area lines (the map-build square), in the aggressive or unaggressive colour. */
    static void render(int screenX, int screenY) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || Toolkit.active == null || !RspsHudConfig.enabled(PLUGIN) || !active || builtAt == 0
            || !RspsHudConfig.bool(PLUGIN + ".npcUnaggroShowAreaLines")) {
            return;
        }
        if (RspsHudConfig.bool(PLUGIN + ".hideIfOutOfCombat") && self.healthClock <= com.jagex.core.util.TimeUtils.clock) {
            return;
        }
        int colour = RspsHudConfig.colour(PLUGIN + (expired() ? ".npcUnaggroAreaColor" : ".npcAggroAreaColor"));
        if ((colour >>> 24) == 0) {
            return;
        }
        // RuneLite MAX_LOCAL_DRAW_LENGTH: only the part of the lines near the player (20 tiles), in one-tile steps.
        int px = self.x >> 9;
        int pz = self.z >> 9;
        int from = 20;
        for (int edge : new int[]{AREA_MIN, AREA_MAX}) {
            if (Math.abs(edge - pz) <= from) {
                for (int t = Math.max(AREA_MIN, px - from); t < Math.min(AREA_MAX, px + from); t++) {
                    segment(self.level, t, edge, t + 1, edge, colour, screenX, screenY);
                }
            }
            if (Math.abs(edge - px) <= from) {
                for (int t = Math.max(AREA_MIN, pz - from); t < Math.min(AREA_MAX, pz + from); t++) {
                    segment(self.level, edge, t, edge, t + 1, colour, screenX, screenY);
                }
            }
        }
    }

    private static void segment(int level, int x0, int z0, int x1, int z1, int colour, int screenX, int screenY) {
        int[] a = RspsSceneDraw.project(level, x0 << 9, z0 << 9, screenX, screenY);
        int[] b = RspsSceneDraw.project(level, x1 << 9, z1 << 9, screenX, screenY);
        if (a != null && b != null) {
            Toolkit.active.line(a[0], a[1], b[0], b[1], colour | 0xFF000000, 1);
        }
    }

    /** Tests. */
    static void resetForTest() {
        builtAt = 0;
        active = false;
        notifyOnce = false;
    }
}
