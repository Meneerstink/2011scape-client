import com.jagex.graphics.Font;
import com.jagex.graphics.Fonts;

import java.util.HashSet;
import java.util.Set;

/**
 * RUNELITE-PLUGINS-12/30 (nachtrun 06-12): RuneLite's Slayer plugin (net.runelite.client.plugins.slayer, enabled by default).
 * <ul>
 * <li>TaskCounter infobox ("Task infobox"): the kills left on the task's icon, tooltip = task name (orange), Pts, Streak, Start; it
 * goes away "Infobox expiry" minutes after the last change (0 = never) and comes back with the next kill.</li>
 * <li>SlayerOverlay ("Count on items"): the kills left on the enchanted gem, slayer helmets and rings of slaying in the inventory
 * and worn equipment.</li>
 * <li>Target highlight ("Highlight hull" / "Highlight tile" / "Highlight outline", "Target color").</li>
 * </ul>
 * The server sends the task and which npcs in view count for it ({@code slay|...}, {@code slayt|...}, server SlayerHud: the same
 * check a kill uses), so nothing here guesses task monsters from names. The task icon is the RuneLite Task enum image where this
 * cache has that item ({@link #ICONS}), else RuneLite's default, the slayer gem.
 * <li>TargetWeaknessOverlay ("Show monster weakness", RUNELITE-PLUGINS-12/36): the finishing item above a task monster that is weak
 * enough to finish off - RuneLite Task enum: Gargoyles 9 hp (rock hammer), Mutated zygomites 7 (fungicide spray 0), Rockslugs 4
 * (bag of salt); Lizards have no threshold there. The health is the server's exact opponent health (RspsHudOpponent), so it shows
 * on the monster you fight.</li>
 * Not built: superior notification (this server has no superior slayer monsters), !task command (chat command, see register).
 */
final class RspsSlayer {

    static final String PLUGIN = "slayer";

    /** Enchanted gem, Slayer helmet (+ (charged) / (e) / (i)), Full slayer helmet variants, Ring of slaying (8)..(1). */
    static final int[] SLAYER_ITEMS = {4155, 13263, 13281, 13282, 13283, 13284, 13285, 13286, 13287, 13288, 14636, 14637, 15492, 15496, 15497, 25484};
    static final int GEM = 4155;
    private static final int TOOLTIP_ORANGE = 0xff7700;

    /**
     * RUNELITE-PLUGINS-12/36: RuneLite Task enum - the task's own image (TaskCounter infobox). Key = our task name (server
     * SlayerAssignment identifier, lower case); value = the Task's itemSpriteId where that id is the same item in this cache
     * (the pre-2008 ids up to 11200: slayer guide icons 4133-4148, Feather, Karil's coif, ...). Generated 06-12 from Task.java +
     * gameval ItemID + tools/cache667/items.py; tasks whose icon is an OSRS-only item keep the slayer gem.
     */
    static final java.util.Map<String, Integer> ICONS = new java.util.HashMap<String, Integer>();

    static {
        ICONS.put("barrows brothers", 4732); // Karil's coif
        ICONS.put("aberrant spectres", 4144); // Aberrant spectre
        ICONS.put("abyssal demons", 4149); // Abyssal demon
        ICONS.put("birds", 314); // Feather
        ICONS.put("banshees", 4135); // Banshee
        ICONS.put("bloodvelds", 4141); // Bloodveld
        ICONS.put("cave bugs", 4521); // Swamp cave bug
        ICONS.put("cave slimes", 4520); // Swamp cave slime
        ICONS.put("cave crawlers", 4134); // Cave crawler
        ICONS.put("crawling hands", 4133); // Crawling hand
        ICONS.put("cockatrice", 4137); // Cockatrice
        ICONS.put("dogs", 8132); // Guard dog
        ICONS.put("dwarves", 11200); // Dwarven helmet
        ICONS.put("gargoyles", 4147); // Gargoyle
        ICONS.put("ghosts", 552); // Ghostspeak amulet
        ICONS.put("ghouls", 6722); // Zombie head
        ICONS.put("catablepons", 9008); // Left skull half
        ICONS.put("icefiends", 4671); // Ice diamond
        ICONS.put("infernal mages", 4140); // Infernal mage
        ICONS.put("nechryaels", 4148); // Nechryael
        ICONS.put("pyrefiends", 4138); // Pyrefiend
        ICONS.put("rockslugs", 4136); // Rock slug
        ICONS.put("skeletons", 8131); // Skeleton guard
        ICONS.put("shades", 546); // Shade robe
        ICONS.put("spiders", 8135); // Huge spider
        ICONS.put("wolves", 958); // Grey wolf fur
        ICONS.put("hellhounds", 8137); // Hellhound
        ICONS.put("zombies", 6722); // Zombie head
        ICONS.put("bandits", 4625); // Bandit
        ICONS.put("black knights", 1165); // Black full helm
        ICONS.put("dark warriors", 1151); // Black med helm
        ICONS.put("dust devils", 4145); // Dust devil
        ICONS.put("ents", 8174); // Nice tree
        ICONS.put("jellies", 4142); // Jelly
        ICONS.put("magic axes", 1363); // Iron battleaxe
        ICONS.put("mammoths", 10516); // Attacker horn
        ICONS.put("pirates", 8950); // Pirate hat
        ICONS.put("rogues", 5554); // Rogue mask
        ICONS.put("chaos fanatic", 4675); // Ancient staff
        ICONS.put("kalphite", 8139); // Kalphite soldier
        ICONS.put("rats", 300); // Rat's tail
        ICONS.put("crabs", 7537); // Crab claw
        ICONS.put("hobgoblins", 8133); // Hobgoblin guard
        ICONS.put("killerwatts", 7160); // Killerwatt
        ICONS.put("mogres", 6661); // Mogre
        ICONS.put("vampyres", 1549); // Stake
        ICONS.put("wall beasts", 4519); // Swamp wallbeast
        ICONS.put("basilisks", 4139); // Basilisk
        ICONS.put("brine rats", 11047); // Brine rat
        ICONS.put("crocodiles", 10149); // Swamp lizard
        ICONS.put("dagannoth", 8141); // Dagannoth
        ICONS.put("elves", 6105); // Elf
        ICONS.put("fever spiders", 6709); // Fever spider
        ICONS.put("harpie bug swarms", 7050); // Harpie bug swarm
        ICONS.put("kurask", 4146); // Kurask
        ICONS.put("molanisks", 10997); // Molanisk
        ICONS.put("otherworldly beings", 6109); // Ghostly hood
        ICONS.put("sea snakes", 7576); // Snake corpse
        ICONS.put("shadow warriors", 1165); // Black full helm
        ICONS.put("terror dogs", 10591); // Terror dog
        ICONS.put("trolls", 8136); // Troll guard
        ICONS.put("turoth", 4143); // Turoth
        ICONS.put("werewolves", 2952); // Wolfbane
        ICONS.put("cave horrors", 8900); // Cave horror
        ICONS.put("mutated zygomites", 7420); // Mutated zygomite
        ICONS.put("skeletal wyverns", 6811); // Skeletal wyvern
        ICONS.put("dark beasts", 6637); // Dark beast
        ICONS.put("metal dragons", 8142); // Steel dragon
        ICONS.put("red dragons", 8134); // Baby red dragon
        ICONS.put("scabarites", 9028); // Golden scarab
        ICONS.put("suqahs", 9079); // Suqah tooth
        ICONS.put("waterfiends", 571); // Water orb
    }

    /** The infobox image of [taskName]: its RuneLite task icon, else the enchanted gem. */
    static int taskIcon(String taskName) {
        Integer icon = taskName == null ? null : ICONS.get(taskName.toLowerCase());
        return icon != null ? icon : GEM;
    }

    static int left;
    static int start;
    static int points;
    static int streak;
    static String task = "";
    /** RuneLite infoTimer: the last change of the task (ms, RspsHud.now()). */
    static long shownAt;
    private static final Set<Integer> targets = new HashSet<Integer>();

    private RspsSlayer() {
    }

    /** {@code <left>|<start>|<points>|<streak>|<name>}. */
    static synchronized void handle(String rest) {
        String[] p = rest.split("\\|", 5);
        if (p.length < 5) {
            return;
        }
        try {
            int newLeft = Integer.parseInt(p[0]);
            if (newLeft != left || !p[4].equals(task)) {
                shownAt = RspsHud.now();
            }
            left = newLeft;
            start = Integer.parseInt(p[1]);
            points = Integer.parseInt(p[2]);
            streak = Integer.parseInt(p[3]);
            task = p[4];
        } catch (NumberFormatException bad) {
            // an old server: no task shown
        }
    }

    /** {@code <index>,<index>...}: the npcs in view that count for the task. */
    static synchronized void handleTargets(String rest) {
        targets.clear();
        for (String s : rest.split(",")) {
            try {
                if (!s.isEmpty()) {
                    targets.add(Integer.parseInt(s.trim()));
                }
            } catch (NumberFormatException skip) {
                // ignore
            }
        }
    }

    static synchronized void reset() {
        left = 0;
        start = 0;
        task = "";
        targets.clear();
        shownAt = 0;
    }

    static synchronized boolean isTarget(NPCEntity npc) {
        return npc != null && left > 0 && targets.contains(npc.slot);
    }

    /** RuneLite capsString: "abyssal demons" -> "Abyssal demons". */
    static String caps(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static synchronized String tooltip() {
        String t = "<col=" + String.format("%06x", TOOLTIP_ORANGE) + ">" + caps(task) + "</col></br>"
            + "<col=ffff00>Pts:</col> " + points + "</br><col=ffff00>Streak:</col> " + streak;
        if (start > 0) {
            t += "</br><col=ffff00>Start:</col> " + start;
        }
        return t;
    }

    static synchronized void addInfoboxes() {
        if (!RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".infobox") || left <= 0 || task.isEmpty()) {
            return;
        }
        int timeout = RspsHudConfig.integer(PLUGIN + ".statTimeout");
        if (timeout != 0 && RspsHud.now() - shownAt >= timeout * 60_000L) {
            return;
        }
        RspsInfoBoxes.add(RspsSprites.item(taskIcon(task)), String.valueOf(left), 0xFFFFFFFF, tooltip());
    }

    /** RspsModelOutline.npcRendered: hull (outline + 50-alpha fill, RuneLite NpcOverlayService) or outline. */
    static RspsModelOutline.Request outlineFor(NPCEntity npc) {
        if (!RspsHudConfig.enabled(PLUGIN) || !isTarget(npc)) {
            return null;
        }
        int colour = RspsHudConfig.colour(PLUGIN + ".targetColor");
        if (RspsHudConfig.bool(PLUGIN + ".highlightHull")) {
            return new RspsModelOutline.Request(colour, 2, 0, (colour & 0xFFFFFF) | (50 << 24));
        }
        if (RspsHudConfig.bool(PLUGIN + ".highlightOutline")) {
            return new RspsModelOutline.Request(colour, 2, 0, 0);
        }
        return null;
    }

    /** Scene pass: "Highlight tile". */
    static void render(int screenX, int screenY) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || !RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".highlightTile") || left <= 0) {
            return;
        }
        int colour = RspsHudConfig.colour(PLUGIN + ".targetColor");
        for (int i = 0; i < NPCList.size; i++) {
            NPCEntityNode node = (NPCEntityNode) NPCList.local.get(NPCList.slots[i]);
            if (node == null || node.npc.level != self.level || !isTarget(node.npc)) {
                continue;
            }
            NPCEntity npc = node.npc;
            com.jagex.game.runetek6.config.npctype.NPCType type = RspsNpcIndicators.type(npc);
            int size = type == null ? 1 : Math.max(1, type.size);
            int[][] poly = {
                RspsSceneDraw.project(npc.level, npc.x - size * 256, npc.z - size * 256, screenX, screenY),
                RspsSceneDraw.project(npc.level, npc.x - size * 256, npc.z + size * 256, screenX, screenY),
                RspsSceneDraw.project(npc.level, npc.x + size * 256, npc.z + size * 256, screenX, screenY),
                RspsSceneDraw.project(npc.level, npc.x + size * 256, npc.z - size * 256, screenX, screenY),
            };
            for (int[] c : poly) {
                if (c == null) {
                    poly = null;
                    break;
                }
            }
            RspsSceneDraw.renderPolygon(poly, colour, (colour & 0xFFFFFF) | (50 << 24), 2.0);
        }
    }

    /** RuneLite Task enum weaknessThreshold / weaknessItem (667 ids: rock hammer 4162, fungicide spray 0 7431, bag of salt 4161). */
    static int weaknessItem(String npcName) {
        String n = npcName == null ? "" : npcName.toLowerCase();
        if (n.equals("gargoyle")) {
            return 4162;
        }
        if (n.equals("mutated zygomite") || n.equals("zygomite")) {
            return 7431;
        }
        if (n.equals("rockslug")) {
            return 4161;
        }
        return -1;
    }

    static int weaknessThreshold(String npcName) {
        String n = npcName == null ? "" : npcName.toLowerCase();
        if (n.equals("gargoyle")) {
            return 9;
        }
        if (n.equals("mutated zygomite") || n.equals("zygomite")) {
            return 7;
        }
        if (n.equals("rockslug")) {
            return 4;
        }
        return -1;
    }

    /** RuneLite TargetWeaknessOverlay: the item at the npc's logical height + 40 (x4 here: 512 units a tile, OSRS 128). */
    static void renderWeakness(int screenX, int screenY) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || !RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".weaknessPrompt") || left <= 0) {
            return;
        }
        int index = RspsHudOpponent.npcIndex();
        int health = RspsHudOpponent.npcHealth();
        if (index < 0 || health < 0) {
            return;
        }
        NPCEntityNode node = (NPCEntityNode) NPCList.local.get(index);
        if (node == null || node.npc.level != self.level || !isTarget(node.npc)) {
            return;
        }
        com.jagex.game.runetek6.config.npctype.NPCType type = RspsNpcIndicators.type(node.npc);
        String name = type == null ? null : type.name;
        int item = weaknessItem(name);
        if (item < 0 || health > weaknessThreshold(name)) {
            return;
        }
        com.jagex.graphics.Sprite icon = RspsSprites.itemIcon(com.jagex.graphics.Toolkit.active, item);
        if (icon == null) {
            return;
        }
        Static418.method7860(node.npc.level, node.npc.z, node.npc.getY() + 160, node.npc.x, 0);
        if (OverlayManager.hitmarkpos[0] < 0) {
            return;
        }
        icon.render(screenX + OverlayManager.hitmarkpos[0] - icon.getWidth() / 2, screenY + OverlayManager.hitmarkpos[1] - icon.getHeight() / 2);
    }

    static boolean isSlayerItem(int id) {
        for (int s : SLAYER_ITEMS) {
            if (s == id) {
                return true;
            }
        }
        return false;
    }

    /** InterfaceManager, next to the Item Charges overlay: "Count on items" (inventory + worn equipment). */
    static void drawItem(Component child, int x, int y) {
        if (child.invObject == -1 || left <= 0 || !RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".itemoverlay")
            || !isSlayerItem(child.invObject) || !RspsItemCharges.shownOn(RspsItemCharges.interfaceOf(child.id, child.layer))) {
            return;
        }
        Font font = Fonts.p11 != null ? Fonts.p11 : RspsHud.font();
        if (font == null) {
            return;
        }
        String text = String.valueOf(left);
        int tx = x - 1;
        int ty = y + 15;
        font.render(text, tx + 1, ty + 1, 0, 0xFF000000);
        font.render(text, tx, ty, 0, 0xFFFFFFFF);
    }
}
