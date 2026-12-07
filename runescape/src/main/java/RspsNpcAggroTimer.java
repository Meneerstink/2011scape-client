import com.jagex.graphics.Toolkit;
import com.jagex.game.runetek6.config.npctype.NPCType;

/**
 * RUNELITE-PLUGINS-12/29 (nachtrun 06-12): RuneLite's NPC Aggression Timer (net.runelite.client.plugins.npcunaggroarea,
 * "NPC Aggression Timer", enabled by default; config group "npcUnaggroArea").
 * <p>
 * RuneLite works out OSRS's two unknown 21x21 areas from where the player walks. THIS server knows them exactly (server
 * NpcAggressionTolerance, OSRS Wiki Tolerance; AGRESSIE-TOLERANTIE-OSRS/02): the two most recent 21x21 areas, each centred on the
 * tile where the player stepped outside the older ones; an aggressive npc stops attacking 1000 ticks (10 minutes,
 * NpcParams.DEFAULT_AGGRO_TIMER) after the latest area began. The client applies the same rule to the player's world tile every
 * frame ({@link #update}) and draws the outline of both areas - no calibration ("Uncalibrated" infobox) needed.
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
    /**
     * AGRESSIE-TOLERANTIE-OSRS/02: server NpcAggressionTolerance (OSRS Wiki Tolerance) - the two most recent 21x21 areas (centre +- 10);
     * stepping outside both starts a new area around the player's tile and restarts the 1000-tick clock. Map builds no longer matter.
     */
    static final int RADIUS = 10;
    /** RuneLite: ItemID.ARCEUUS_CORPSE_DEMON_INITIAL (Ensouled demon head) is not in this cache; Infernal ashes, the arch demon's. */
    static final int ICON_ITEM = 20268;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF6666; // RuneLite Color.RED.brighter()

    /** When the latest area was established (RspsHud.now() ms), 0 = none yet. */
    static long builtAt;
    static boolean active;
    private static boolean notifyOnce;
    /** World tile centres {x, z} of the latest and the previous area (server latestCenter / previousCenter); null = none. */
    static int[] latest;
    static int[] previous;

    private RspsNpcAggroTimer() {
    }

    /** The client loaded a new map (Static684): only checks the player's tile now; a map build alone no longer restarts the clock. */
    static void mapBuilt() {
        PlayerEntity self = PlayerEntity.self;
        if (self != null) {
            update(WorldMap.areaBaseX + self.pathX[0], WorldMap.areaBaseZ + self.pathZ[0], RspsHud.now());
        }
    }

    /** Server NpcAggressionTolerance.update: a tile outside both areas becomes the new latest area and restarts the clock. */
    static void update(int x, int z, long now) {
        if (contains(latest, x, z) || contains(previous, x, z)) {
            return;
        }
        previous = latest;
        latest = new int[]{x, z};
        builtAt = now;
        notifyOnce = true;
    }

    static boolean contains(int[] c, int x, int z) {
        return c != null && Math.abs(c[0] - x) <= RADIUS && Math.abs(c[1] - z) <= RADIUS;
    }

    /** A one-tile edge piece (world tile-edge corners) that runs strictly inside area [c] (not on its border) is hidden. */
    static boolean insideEdge(int[] c, int x0, int z0, int x1, int z1) {
        if (c == null) {
            return false;
        }
        int ax = c[0] - RADIUS;
        int az = c[1] - RADIUS;
        int bx = c[0] + RADIUS + 1;
        int bz = c[1] + RADIUS + 1;
        return Math.min(x0, x1) >= ax && Math.max(x0, x1) <= bx && Math.min(z0, z1) >= az && Math.max(z0, z1) <= bz
            && !(x0 == x1 && (x0 == ax || x0 == bx)) && !(z0 == z1 && (z0 == az || z0 == bz));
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
        if (self != null) {
            // Every frame, like the server every tick (PlayerPreSynchronizationTask): the player's world tile.
            update(WorldMap.areaBaseX + self.pathX[0], WorldMap.areaBaseZ + self.pathZ[0], RspsHud.now());
        }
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

    /** Scene pass: the outline of the two tolerance areas, in the aggressive or unaggressive colour. */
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
        // RuneLite NpcAggroAreaOverlay: the outline of the two areas together - an edge piece inside the other area is not drawn.
        // Corner points in world tile-edge coordinates; drawn in local coordinates (world - areaBase), one tile per piece.
        int bx = WorldMap.areaBaseX;
        int bz = WorldMap.areaBaseZ;
        for (int a = 0; a < 2; a++) {
            int[] c = a == 0 ? latest : previous;
            int[] o = a == 0 ? previous : latest;
            if (c == null) {
                continue;
            }
            int x0 = c[0] - RADIUS;
            int z0 = c[1] - RADIUS;
            int x1 = c[0] + RADIUS + 1;
            int z1 = c[1] + RADIUS + 1;
            for (int t = x0; t < x1; t++) {
                for (int z : new int[]{z0, z1}) {
                    if (!insideEdge(o, t, z, t + 1, z)) {
                        segment(self.level, t - bx, z - bz, t + 1 - bx, z - bz, colour, screenX, screenY);
                    }
                }
            }
            for (int t = z0; t < z1; t++) {
                for (int x : new int[]{x0, x1}) {
                    if (!insideEdge(o, x, t, x, t + 1)) {
                        segment(self.level, x - bx, t - bz, x - bx, t + 1 - bz, colour, screenX, screenY);
                    }
                }
            }
        }
    }

    private static void segment(int level, int x0, int z0, int x1, int z1, int colour, int screenX, int screenY) {
        // The previous area can lie (partly) outside the loaded 104x104 scene after a teleport: only scene points are projected.
        if (Math.min(Math.min(x0, x1), Math.min(z0, z1)) < 0 || Math.max(Math.max(x0, x1), Math.max(z0, z1)) > 103) {
            return;
        }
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
        latest = null;
        previous = null;
    }
}
