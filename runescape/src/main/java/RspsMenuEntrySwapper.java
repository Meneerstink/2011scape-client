import com.jagex.game.runetek6.config.npctype.NPCType;
import com.jagex.core.constants.MiniMenuAction;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import rs2.client.event.keyboard.KeyboardMonitor;

/**
 * RUNELITE-PLUGINS-12/03: RuneLite's Menu Entry Swapper (net.runelite.client.plugins.menuentryswapper, enabledByDefault = false):
 * "Change the default option that is displayed when hovering over objects". MenuEntrySwapperPlugin.setupSwaps builds a table of
 * built-in swaps (option -> target -> swapped option, behind a config switch) and onPostMenuSort walks the sorted menu from the
 * bottom up: when an entry's option has a swap that is switched on, the swapped option with the same target lower in the menu
 * trades places with it (so a "Talk-to Banker" left-click becomes "Bank Banker"). Strict swaps need the exact option, swapContains
 * swaps an option that contains the text. The table below is generated from RuneLite's setupSwaps (same order, same keys).
 * <p>
 * Here: MiniMenu.update after its own sort (the client rebuilds the menu every frame while it is closed, like RuneLite's
 * PostMenuSort). Not yet (points of RUNELITE-PLUGINS-12): customizable left/shift-click per item/npc/object, bank shift-click
 * withdraw/deposit, shift-click Walk here, remove dead NPC menus.
 */
public final class RspsMenuEntrySwapper {

    static final String PLUGIN = "menuentryswapper";

    /** RUNELITE-PLUGINS-12/48: 'Remove dead NPC menus' (plugin on + setting on). */
    static boolean removeDeadNpcMenus() {
        return RspsHudConfig.enabled(PLUGIN) && RspsHudConfig.bool(PLUGIN + ".removeDeadNpcMenus");
    }

    /**
     * RuneLite NpcUtil.isDying: health bar at 0, except the npcs that wait at 0 hp for a finishing item (gargoyles: rock
     * hammer, zygomites: fungicide, rockslugs: salt, desert lizards: ice cooler) - their options must stay.
     */
    static boolean isDying(NPCEntity npc) {
        return isDying(RspsNpcIndicators.isDead(npc), RspsNpcIndicators.name(npc));
    }

    static boolean isDying(boolean healthBarEmpty, String name) {
        if (!healthBarEmpty) {
            return false;
        }
        if (name == null) {
            return true;
        }
        return RspsSlayer.weaknessItem(name) == -1 && !name.toLowerCase().contains("lizard");
    }

    private static final int KEY_SHIFT = 81;

    /** {option, target (null = any), swapped option, condition, S = strict / C = contains}. Condition: config key, key=VALUE, '+' = only with Shift. */
    static final String[][] SWAPS = {
        {"talk-to", "mage of zamorak", "teleport", "swapAbyssTeleport", "S"},
        {"talk-to", null, "bank", "swapBanker", "S"},
        {"talk-to", null, "exchange", "swapExchange", "S"},
        {"talk-to", null, "help", "swapHelp", "S"},
        {"talk-to", null, "assignment", "swapAssignment", "S"},
        {"talk-to", null, "pay", "swapPay", "S"},
        {"talk-to", null, "pay (", "swapPay", "C"},
        {"talk-to", null, "trade", "swapTrade", "S"},
        {"talk-to", null, "trade-with", "swapTrade", "S"},
        {"talk-to", null, "shop", "swapTrade", "S"},
        {"talk-to", null, "travel", "swapTravel", "S"},
        {"talk-to", null, "pay-fare", "swapTravel", "S"},
        {"talk-to", null, "charter", "swapTravel", "S"},
        {"talk-to", null, "take-boat", "swapTravel", "S"},
        {"talk-to", null, "fly", "swapTravel", "S"},
        {"talk-to", null, "jatizso", "swapTravel", "S"},
        {"talk-to", null, "neitiznot", "swapTravel", "S"},
        {"talk-to", null, "rellekka", "swapTravel", "S"},
        {"talk-to", null, "ungael", "swapTravel", "S"},
        {"talk-to", null, "pirate's cove", "swapTravel", "S"},
        {"talk-to", null, "waterbirth island", "swapTravel", "S"},
        {"talk-to", null, "island of stone", "swapTravel", "S"},
        {"talk-to", null, "miscellania", "swapTravel", "S"},
        {"talk-to", null, "follow", "swapTravel", "S"},
        {"talk-to", null, "transport", "swapTravel", "S"},
        {"talk-to", null, "quick-travel", "swapQuick", "S"},
        {"talk-to", null, "deposit-items", "swapDepositItems", "S"},
        {"pass", "energy barrier", "pay-toll(2-ecto)", "swapTravel", "S"},
        {"open", "gate", "pay-toll(10gp)", "swapTravel", "S"},
        {"inspect", "trapdoor", "travel", "swapTravel", "S"},
        {"board", "travel cart", "pay-fare", "swapTravel", "S"},
        {"board", "sacrificial boat", "quick-board", "swapQuick", "S"},
        {"cage", null, "harpoon", "swapHarpoon", "S"},
        {"big net", null, "harpoon", "swapHarpoon", "S"},
        {"net", null, "harpoon", "swapHarpoon", "S"},
        {"lure", null, "bait", "swapBait", "S"},
        {"net", null, "bait", "swapBait", "S"},
        {"small net", null, "bait", "swapBait", "S"},
        {"enter", "portal", "home", "swapHomePortal=HOME", "S"},
        {"enter", "portal", "build mode", "swapHomePortal=BUILD_MODE", "S"},
        {"enter", "portal", "friend's house", "swapHomePortal=FRIENDS_HOUSE", "S"},
        {"check", null, "reset", "swapBoxTrap", "S"},
        {"dismantle", null, "reset", "swapBoxTrap", "S"},
        {"take", null, "lay", "swapBoxTrap", "S"},
        {"pick-up", null, "chase", "swapChase", "S"},
        {"enter", null, "quick-enter", "swapQuick", "S"},
        {"enter-crypt", null, "quick-enter", "swapQuick", "S"},
        {"ring", null, "quick-start", "swapQuick", "S"},
        {"pass", null, "quick-pass", "swapQuick", "S"},
        {"pass", null, "quick pass", "swapQuick", "S"},
        {"open", null, "quick-open", "swapQuick", "S"},
        {"climb-down", null, "quick-start", "swapQuick", "S"},
        {"climb-down", null, "pay", "swapQuick", "S"},
        {"admire", null, "teleport", "swapAdmire", "S"},
        {"admire", null, "spellbook", "swapAdmire", "S"},
        {"admire", null, "perks", "swapAdmire", "S"},
        {"teleport menu", null, "emir's arena", "swapJewelleryBox", "S"},
        {"teleport menu", null, "castle wars", "swapJewelleryBox", "S"},
        {"teleport menu", null, "ferox enclave", "swapJewelleryBox", "S"},
        {"teleport menu", null, "fortis colosseum", "swapJewelleryBox", "S"},
        {"teleport menu", null, "burthorpe", "swapJewelleryBox", "S"},
        {"teleport menu", null, "barbarian outpost", "swapJewelleryBox", "S"},
        {"teleport menu", null, "corporeal beast", "swapJewelleryBox", "S"},
        {"teleport menu", null, "tears of guthix", "swapJewelleryBox", "S"},
        {"teleport menu", null, "wintertodt camp", "swapJewelleryBox", "S"},
        {"teleport menu", null, "warriors' guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "champions' guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "monastery", "swapJewelleryBox", "S"},
        {"teleport menu", null, "ranging guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "fishing guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "mining guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "crafting guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "cooking guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "woodcutting guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "farming guild", "swapJewelleryBox", "S"},
        {"teleport menu", null, "miscellania", "swapJewelleryBox", "S"},
        {"teleport menu", null, "grand exchange", "swapJewelleryBox", "S"},
        {"teleport menu", null, "falador park", "swapJewelleryBox", "S"},
        {"teleport menu", null, "dondakan's rock", "swapJewelleryBox", "S"},
        {"teleport menu", null, "edgeville", "swapJewelleryBox", "S"},
        {"teleport menu", null, "karamja", "swapJewelleryBox", "S"},
        {"teleport menu", null, "draynor village", "swapJewelleryBox", "S"},
        {"teleport menu", null, "al kharid", "swapJewelleryBox", "S"},
        {"shared", null, "private", "swapPrivate", "S"},
        {"pick", null, "pick-lots", "swapPick", "S"},
        {"view offer", null, "abort offer", "+swapGEAbort", "S"},
        {"value", null, "buy 1", "+shopBuy=BUY_1", "S"},
        {"value", null, "buy 5", "+shopBuy=BUY_5", "S"},
        {"value", null, "buy 10", "+shopBuy=BUY_10", "S"},
        {"value", null, "buy 50", "+shopBuy=BUY_50", "S"},
        {"value", null, "sell 1", "+shopSell=SELL_1", "S"},
        {"value", null, "sell 5", "+shopSell=SELL_5", "S"},
        {"value", null, "sell 10", "+shopSell=SELL_10", "S"},
        {"value", null, "sell 50", "+shopSell=SELL_50", "S"},
        {"wear", null, "tele to poh", "swapTeleToPoh", "S"},
        {"wear", null, "rub", "swapTeleportItem", "S"},
        {"wear", null, "teleport", "swapTeleportItem", "S"},
        {"wield", null, "teleport", "swapTeleportItem", "S"},
        {"wield", null, "invoke", "swapTeleportItem", "S"},
        {"wear", null, "teleports", "swapTeleportItem", "S"},
        {"wear", null, "farm teleport", "swapArdougneCloak=FARM", "S"},
        {"wear", null, "monastery teleport", "swapArdougneCloak=MONASTERY", "S"},
        {"wear", null, "gem mine", "swapKaramjaGloves=GEM_MINE", "S"},
        {"wear", null, "slayer master", "swapKaramjaGloves=SLAYER_MASTER", "S"},
        {"equip", null, "kourend woodland", "swapRadasBlessing=KOUREND_WOODLAND", "S"},
        {"equip", null, "mount karuulm", "swapRadasBlessing=MOUNT_KARUULM", "S"},
        {"wear", null, "ecto teleport", "swapMorytaniaLegs=ECTOFUNTUS", "S"},
        {"wear", null, "burgh teleport", "swapMorytaniaLegs=BURGH_DE_ROTT", "S"},
        {"wear", null, "nardah", "swapDesertAmulet=NARDAH", "S"},
        {"wear", null, "kalphite cave", "swapDesertAmulet=KALPHITE_CAVE", "S"},
        {"bury", null, "use", "swapBones", "S"},
        {"clean", null, "use", "swapHerbs", "S"},
        {"collect-note", null, "collect-item", "swapGEItemCollect=ITEMS", "S"},
        {"collect-notes", null, "collect-items", "swapGEItemCollect=ITEMS", "S"},
        {"collect-item", null, "collect-note", "swapGEItemCollect=NOTES", "S"},
        {"collect-items", null, "collect-notes", "swapGEItemCollect=NOTES", "S"},
        {"collect to inventory", null, "collect to bank", "swapGEItemCollect=BANK", "S"},
        {"collect", null, "bank", "swapGEItemCollect=BANK", "S"},
        {"collect-note", null, "bank", "swapGEItemCollect=BANK", "S"},
        {"collect-notes", null, "bank", "swapGEItemCollect=BANK", "S"},
        {"collect-item", null, "bank", "swapGEItemCollect=BANK", "S"},
        {"collect-items", null, "bank", "swapGEItemCollect=BANK", "S"},
        {"tan 1", null, "tan all", "swapTan", "S"},
        // setupSwaps lines with a lambda (hand-copied): essence mine npcs, fairy rings, birdhouses, stairs.
        {"talk-to", "aubury", "teleport", "swapEssenceMineTeleport", "S"},
        {"talk-to", "archmage sedridor", "teleport", "swapEssenceMineTeleport", "S"},
        {"talk-to", "wizard distentor", "teleport", "swapEssenceMineTeleport", "S"},
        {"talk-to", "wizard cromperty", "teleport", "swapEssenceMineTeleport", "S"},
        {"talk-to", "brimstail", "teleport", "swapEssenceMineTeleport", "S"},
        {"zanaris", null, "last-destination", "swapFairyRing=LAST_DESTINATION", "C"},
        {"zanaris", null, "configure", "swapFairyRing=CONFIGURE", "C"},
        {"tree", null, "last-destination", "swapFairyRing=LAST_DESTINATION", "C"},
        {"tree", null, "configure", "swapFairyRing=CONFIGURE", "C"},
        {"configure", null, "last-destination", "swapFairyRing=LAST_DESTINATION", "C"},
        {"configure", null, "last-destination", "swapFairyRing=ZANARIS", "C"},
        {"tree", null, "zanaris", "swapFairyRing=ZANARIS", "C"},
        {"interact", "*birdhouse", "empty", "swapBirdhouseEmpty", "S"},
        {"climb", null, "climb-up", "STAIRS=CLIMB_UP", "S"},
        {"climb", null, "climb-down", "STAIRS=CLIMB_DOWN", "S"},
    };

    static final String[] FAIRY_RING = {"ZANARIS", "LAST_DESTINATION", "CONFIGURE", "OFF"};
    static final String[] FAIRY_RING_NAMES = {"Zanaris", "Last-Destination", "Configure", "Off"};
    static final String[] HOUSE = {"ENTER", "HOME", "BUILD_MODE", "FRIENDS_HOUSE"};
    static final String[] HOUSE_NAMES = {"Enter", "Home", "Build mode", "Friend's House"};
    static final String[] GE_COLLECT = {"DEFAULT", "ITEMS", "NOTES", "BANK"};
    static final String[] GE_COLLECT_NAMES = {"Default", "Collect-items", "Collect-notes", "Bank"};
    static final String[] BUY = {"OFF", "BUY_1", "BUY_5", "BUY_10", "BUY_50"};
    static final String[] SELL = {"OFF", "SELL_1", "SELL_5", "SELL_10", "SELL_50"};
    static final String[] STAIRS = {"CLIMB", "CLIMB_UP", "CLIMB_DOWN"};
    static final String[] ARDOUGNE = {"WEAR", "MONASTERY", "FARM"};
    static final String[] KARAMJA = {"WEAR", "GEM_MINE", "SLAYER_MASTER"};
    static final String[] MORYTANIA = {"WEAR", "ECTOFUNTUS", "BURGH_DE_ROTT"};
    static final String[] MORYTANIA_NAMES = {"WEAR", "ECTOFUNTUS", "Burgh de Rott"};
    static final String[] RADAS = {"EQUIP", "KOUREND_WOODLAND", "MOUNT_KARUULM"};
    static final String[] DESERT = {"WEAR", "NARDAH", "KALPHITE_CAVE"};

    /** option -> rows, as RuneLite's ArrayListMultimap. */
    private static final Map<String, List<String[]>> BY_OPTION = new HashMap<String, List<String[]>>();

    static {
        for (String[] row : SWAPS) {
            List<String[]> list = BY_OPTION.get(row[0]);
            if (list == null) {
                list = new ArrayList<String[]>();
                BY_OPTION.put(row[0], list);
            }
            list.add(row);
        }
    }

    private RspsMenuEntrySwapper() {
    }

    /** MiniMenu.update, right after its own sort, only while the menu is closed. */
    /**
     * True when the last swap() put a Shift-only choice on top (Shift-click Walk here, bank shift-click). The 667 client's own
     * Shift rule (MiniMenu.update: Shift + more than 2 entries = left-click does the SECOND entry) then must not apply, otherwise
     * Shift + left-click would do the entry just below the chosen one.
     */
    static boolean shiftTop;

    static void swap() {
        shiftTop = false;
        if (MiniMenu.open || !RspsHudConfig.enabled(PLUGIN) || MiniMenu.innerEntryCount < 2) {
            return;
        }
        List<MiniMenuEntryInner> entries = new ArrayList<MiniMenuEntryInner>(MiniMenu.innerEntryCount);
        for (MiniMenuEntryInner e = (MiniMenuEntryInner) MiniMenu.innerEntryQueue.first(); e != null; e = (MiniMenuEntryInner) MiniMenu.innerEntryQueue.next()) {
            entries.add(e);
        }
        boolean shift = shift();
        boolean walked = customize(entries, shift);
        walked |= walkHere(entries, shift);
        walked |= bankShift(entries, shift);
        shiftTop = shift && walked && shiftChoiceOnTop;
        if (!apply(entries, shift) && !walked) {
            return;
        }
        for (MiniMenuEntryInner e : entries) {
            e.unlink();
        }
        for (MiniMenuEntryInner e : entries) {
            MiniMenu.innerEntryQueue.addLast(e);
        }
    }

    private static final int[] LOC_OPS = {MiniMenuAction.OPLOC1, MiniMenuAction.OPLOC2, MiniMenuAction.OPLOC3, MiniMenuAction.OPLOC4, MiniMenuAction.OPLOC5};
    private static final int[] NPC_OPS = {MiniMenuAction.OPNPC1, MiniMenuAction.OPNPC2, MiniMenuAction.OPNPC3, MiniMenuAction.OPNPC4, MiniMenuAction.OPNPC5};
    private static final int[] OBJ_OPS = {MiniMenuAction.OPOBJ1, MiniMenuAction.OPOBJ2, MiniMenuAction.OPOBJ3, MiniMenuAction.OPOBJ4, MiniMenuAction.OPOBJ5};

    private static boolean in(int[] set, int action) {
        for (int a : set) {
            if (a == action) {
                return true;
            }
        }
        return false;
    }

    /**
     * RUNELITE-PLUGINS-12/14 Shift-click Walk here (MenuEntrySwapperPlugin.onMenuEntryAdded: objectShiftClickWalkHere,
     * npcShiftClickWalkHere, groundItemShiftClickWalkHere -> menuEntry.setDeprioritized(true)). Deprioritised entries sort below every
     * normal one (the 667 "+2000"); here, after the sort, they move to the bottom of the list (index 0) in their own order, so
     * "Walk here" becomes the left-click. Examine (OPLOC6/OPNPC6/OPOBJ6) is not one of the donor's types. True when anything moved.
     */
    static boolean walkHere(List<MiniMenuEntryInner> entries, boolean shift) {
        if (!shift) {
            return false;
        }
        boolean locs = RspsHudConfig.bool(PLUGIN + ".objectShiftClickWalkHere");
        boolean npcs = RspsHudConfig.bool(PLUGIN + ".npcShiftClickWalkHere");
        boolean objs = RspsHudConfig.bool(PLUGIN + ".groundItemShiftClickWalkHere");
        if (!locs && !npcs && !objs) {
            return false;
        }
        // The bottom block (action >= 1000: examine, entries already deprioritised) stays at the bottom; the newly deprioritised
        // entries go right above it, the rest above them.
        List<MiniMenuEntryInner> bottom = new ArrayList<MiniMenuEntryInner>();
        List<MiniMenuEntryInner> low = new ArrayList<MiniMenuEntryInner>();
        List<MiniMenuEntryInner> rest = new ArrayList<MiniMenuEntryInner>();
        for (MiniMenuEntryInner e : entries) {
            int action = e.action >= 2000 ? e.action - 2000 : e.action;
            boolean deprioritised = (locs && in(LOC_OPS, action)) || (npcs && in(NPC_OPS, action)) || (objs && in(OBJ_OPS, action));
            (deprioritised ? low : e.action >= 1000 ? bottom : rest).add(e);
        }
        if (low.isEmpty()) {
            return false;
        }
        List<MiniMenuEntryInner> sorted = new ArrayList<MiniMenuEntryInner>(bottom);
        sorted.addAll(low);
        sorted.addAll(rest);
        boolean moved = !sorted.equals(entries);
        entries.clear();
        entries.addAll(sorted);
        return moved;
    }

    // ---- RUNELITE-PLUGINS-12/14: Customizable left-click / shift-click on items (MenuEntrySwapperConfig leftClickCustomization /
    // shiftClickCustomization, default on). Shift + right-click a backpack item: 'Left-click <op>' / 'Shift-click <op>' (+ Reset)
    // - RuneLite shows these in a 'Swap left click' / 'Swap shift click' sub-menu; the 667 menu has none, so they are plain rows
    // above Cancel. The choice is kept per item id on this machine (as RuneLite's config: 'item_<id>' / 'item_<id>_shift'). ----

    static final int ACTION_SWAP_LEFT = 1930;
    static final int ACTION_SWAP_SHIFT = 1931;
    static final int ACTION_RESET_LEFT = 1932;
    static final int ACTION_RESET_SHIFT = 1933;
    /** 667 backpack (679) and the OSRS-layout one some windows use (149). */
    private static final int[] INVENTORY_INTERFACES = {679, 149};
    /** The ops offered in the menu that is open now (index = v1 % 32 of the custom rows). */
    private static final List<String> offered = new ArrayList<String>();
    private static final Properties custom = new Properties();
    private static boolean customLoaded;
    /** True when the last Shift move put a choice on top that IS the Shift-click (not just extra rows). */
    private static boolean shiftChoiceOnTop;

    static boolean inventoryItem(MiniMenuEntryInner e) {
        if (e.objId <= 0 || (e.action != MiniMenuAction.IF_BUTTONX1 && e.action != MiniMenuAction.IF_BUTTONX2)) {
            return false;
        }
        int group = e.v3 >>> 16;
        for (int id : INVENTORY_INTERFACES) {
            if (id == group) {
                return true;
            }
        }
        return false;
    }

    /**
     * The stored-choice key of what [e] targets, as RuneLite's config keys: item_<id> (backpack item), npc_<id> (npcLeftClick-
     * Customization), object_<id> (objectLeftClickCustomization) - null when it is none of these or that switch is off.
     */
    static String targetKey(MiniMenuEntryInner e, boolean shift) {
        if (inventoryItem(e)) {
            boolean on = RspsHudConfig.bool(PLUGIN + (shift ? ".shiftClickCustomization" : ".leftClickCustomization"));
            return on ? "item_" + e.objId : null;
        }
        int action = e.action >= 2000 ? e.action - 2000 : e.action;
        if (indexOf(NPC_OPS, action) >= 0 && RspsHudConfig.bool(PLUGIN + ".npcLeftClickCustomization")) {
            int id = npcType((int) e.v1);
            return id < 0 ? null : "npc_" + id;
        }
        if (indexOf(LOC_OPS, action) >= 0 && RspsHudConfig.bool(PLUGIN + ".objectLeftClickCustomization")) {
            return "object_" + (int) ((e.v1 >>> 32) & 0x7FFFFFFFL);
        }
        return null;
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return -1;
    }

    /** The (multi-npc resolved) type id of the local npc at [index], -1 when it is gone. */
    private static int npcType(int index) {
        try {
            NPCEntityNode node = (NPCEntityNode) NPCList.local.get(index);
            NPCType type = node == null ? null : RspsNpcIndicators.type(node.npc);
            return type == null ? -1 : type.id;
        } catch (RuntimeException | LinkageError notLoaded) { // unit test: no npc list
            return -1;
        }
    }

    /** Same target as [top]: the same item slot, npc or loc (their ops differ only in op and action). */
    private static boolean sameTarget(MiniMenuEntryInner e, MiniMenuEntryInner top) {
        if (inventoryItem(top)) {
            return e.objId == top.objId && e.v2 == top.v2 && e.v3 == top.v3;
        }
        // only the npc's / loc's own ops (OPNPC1-5 / OPLOC1-5, also deprioritised) - not client rows like NPC Indicators' Tag
        int action = e.action >= 2000 ? e.action - 2000 : e.action;
        int[] ops = indexOf(NPC_OPS, top.action >= 2000 ? top.action - 2000 : top.action) >= 0 ? NPC_OPS : LOC_OPS;
        return e.v1 == top.v1 && e.v2 == top.v2 && e.v3 == top.v3 && indexOf(ops, action) >= 0;
    }

    static String customOp(String key, boolean shift) {
        loadCustom();
        return custom.getProperty(key + (shift ? "_shift" : ""));
    }

    static String customOp(int item, boolean shift) {
        return customOp("item_" + item, shift);
    }

    static boolean customize(List<MiniMenuEntryInner> entries, boolean shift) {
        shiftChoiceOnTop = false;
        if (entries.size() < 2) {
            return false;
        }
        MiniMenuEntryInner top = entries.get(entries.size() - 1);
        String key = targetKey(top, shift);
        String leftKey = shift ? targetKey(top, false) : key;
        if (key == null && leftKey == null) {
            return false;
        }
        boolean moved = false;
        String chosen = key == null ? null : customOp(key, shift);
        if (chosen != null) {
            for (int i = entries.size() - 2; i >= 0; i--) {
                MiniMenuEntryInner e = entries.get(i);
                if (sameTarget(e, top) && clean(e.op).equalsIgnoreCase(chosen)) {
                    entries.remove(i);
                    if (e.action == MiniMenuAction.IF_BUTTONX2) {
                        e.action = MiniMenuAction.IF_BUTTONX1; // as bankShift: a menu-only op can not be the left-click
                    } else if (e.action >= 2000) {
                        e.action -= 2000; // a deprioritised npc/loc op (MiniMenu.doAction strips the 2000 too)
                    }
                    entries.add(e);
                    moved = true;
                    shiftChoiceOnTop = shift;
                    break;
                }
            }
        }
        if (shift) {
            // SPELER-20261206-3 (eigenaar 06-12: 'de shift knop in combinatie met menu entry swapper precies osrs voor elke item'):
            // with Shift held a backpack item's Shift-click is on top of the menu, as RuneLite's swap does - the stored choice, else
            // Drop (OSRS shift-click drop, MenuEntrySwapperPlugin.defaultOp(item, true)). The 667 rule 'Shift = the second entry'
            // never applies to a backpack item (an item without Drop keeps its left-click).
            boolean item = inventoryItem(top);
            String leftNow = leftKey == null ? null : customOp(leftKey, false);
            if (leftNow == null) {
                leftNow = clean(top.op);
            }
            String shiftNow = key == null ? null : customOp(key, true);
            // the ops to choose from: the target's own (not Examine / Cancel), in the menu's own order top to bottom (before
            // the Shift move, as RuneLite lists an item's actions in their own order)
            offered.clear();
            offeredKey = key != null ? key : leftKey;
            for (int i = entries.size() - 1; i >= 0; i--) {
                MiniMenuEntryInner e = entries.get(i);
                String op = e.op.replaceAll("<[^>]*>", "").trim(); // as shown (clean() lower-cases)
                if (sameTarget(e, top) && !op.equalsIgnoreCase("Examine") && !offered.contains(op) && offered.size() < 32) {
                    offered.add(op);
                }
            }
            if (item) {
                if (!moved) {
                    for (int i = entries.size() - 2; i >= 0; i--) {
                        MiniMenuEntryInner e = entries.get(i);
                        if (sameTarget(e, top) && clean(e.op).equals("drop")) {
                            entries.remove(i);
                            if (e.action == MiniMenuAction.IF_BUTTONX2) {
                                e.action = MiniMenuAction.IF_BUTTONX1; // as above: a menu-only op can not be the left-click
                            }
                            entries.add(e);
                            shiftNow = "drop";
                            break;
                        }
                    }
                }
                moved = true;
                shiftChoiceOnTop = true;
            }
            // RuneLite: 'Swap left-click <name>' / 'Swap shift-click <name>' right below Examine, each with a sub-menu of the ops
            // (an item's current choice left out, as configureItems does) and Reset when a choice is stored.
            String name = top.opBase;
            subLeft = leftKey == null ? null : submenu(name, leftNow, item, customOp(leftKey, false) != null, ACTION_SWAP_LEFT, ACTION_RESET_LEFT);
            subShift = key == null ? null : submenu(name, shiftNow, item, customOp(key, true) != null, ACTION_SWAP_SHIFT, ACTION_RESET_SHIFT);
            int at = -1;
            for (int i = 0; i < entries.size(); i++) {
                if (sameTargetOrExamine(entries.get(i), top) && clean(entries.get(i).op).equals("examine")) {
                    at = i;
                }
            }
            if (at < 0) {
                at = entries.isEmpty() || entries.get(0).action != 1012 ? 0 : 1;
            }
            int added = 0;
            if (subLeft != null) {
                entries.add(at, row("Swap left-click", name, ACTION_SUB_LEFT, 0));
                added++;
            }
            if (subShift != null) {
                entries.add(at, row("Swap shift-click", name, ACTION_SUB_SHIFT, 0));
                added++;
            }
            MiniMenu.innerEntryCount += added;
            moved |= added > 0;
        } else {
            subLeft = null;
            subShift = null;
        }
        return moved;
    }

    /** RuneLite's sub-menus: rows 'Swap left-click' / 'Swap shift-click' open these when the mouse is on them (MiniMenu). */
    static final int ACTION_SUB_LEFT = 1934;
    static final int ACTION_SUB_SHIFT = 1935;
    private static MiniMenuEntry subLeft;
    private static MiniMenuEntry subShift;

    private static MiniMenuEntry submenu(String title, String current, boolean item, boolean stored, int swap, int reset) {
        MiniMenuEntry sub = new MiniMenuEntry(title);
        for (int i = 0; i < offered.size(); i++) {
            if (item && offered.get(i).equalsIgnoreCase(current == null ? "" : current)) {
                continue;
            }
            MiniMenuEntryInner child = row(offered.get(i), "", swap, i);
            sub.innerEntries.add(child);
            sub.size++;
        }
        if (stored) {
            sub.innerEntries.add(row("Reset", "", reset, 0));
            sub.size++;
        }
        return sub.size == 0 ? null : sub;
    }

    /** MiniMenu (mouse on a row of the open menu): the sub-menu that row opens, or null. */
    static MiniMenuEntry submenu(MiniMenuEntryInner row) {
        if (row == null) {
            return null;
        }
        return row.action == ACTION_SUB_LEFT ? subLeft : row.action == ACTION_SUB_SHIFT ? subShift : null;
    }

    private static boolean sameTargetOrExamine(MiniMenuEntryInner e, MiniMenuEntryInner top) {
        if (inventoryItem(top)) {
            return e.objId == top.objId && e.v2 == top.v2 && e.v3 == top.v3;
        }
        return e.v1 == top.v1 && e.v2 == top.v2 && e.v3 == top.v3;
    }

    /** The stored-choice key of the menu that is open now (item_/npc_/object_<id>). */
    private static String offeredKey;

    private static MiniMenuEntryInner row(String op, String target, int action, int index) {
        return new MiniMenuEntryInner(op, target, -1, action, -1, index, 0, 0, false, false, 0L, true);
    }

    /** MiniMenu.doAction: a click on one of the rows above. */
    static boolean handle(int action, long v1) {
        if (action == ACTION_SUB_LEFT || action == ACTION_SUB_SHIFT) {
            return true; // the row only opens its sub-menu
        }
        if (action < ACTION_SWAP_LEFT || action > ACTION_RESET_SHIFT) {
            return false;
        }
        loadCustom();
        if (offeredKey == null) {
            return true;
        }
        int index = (int) v1;
        String key = offeredKey + (action == ACTION_SWAP_SHIFT || action == ACTION_RESET_SHIFT ? "_shift" : "");
        if (action == ACTION_RESET_LEFT || action == ACTION_RESET_SHIFT) {
            custom.remove(key);
        } else if (index < offered.size()) {
            custom.setProperty(key, offered.get(index));
        }
        saveCustom();
        return true;
    }

    static File customFile() {
        String preferences = System.getProperty("rsps.preferencesDir");
        File dir = preferences != null ? new File(preferences) : new File(System.getProperty("user.home"), ".rsps78");
        return new File(dir, "menuentryswapper.properties");
    }

    private static void loadCustom() {
        if (customLoaded) {
            return;
        }
        customLoaded = true;
        File f = customFile();
        if (f.isFile()) {
            try (InputStream in = new FileInputStream(f)) {
                custom.load(in);
            } catch (IOException unreadable) {
                // keep what we have
            }
        }
    }

    private static void saveCustom() {
        File f = customFile();
        f.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(f)) {
            custom.store(out, "RuneLite Menu Entry Swapper - custom left/shift-click per item");
        } catch (IOException unwritable) {
            // the choice still holds for this session
        }
    }

    /** Test hook: forget the stored choices (unit test only). */
    static void resetCustom() {
        custom.clear();
        customLoaded = true;
    }

    /** ShiftWithdrawMode / ShiftDepositMode (config values) and their menu option, normalised (lower case, no spaces/dashes). */
    static final String[] WITHDRAW_MODES = {"OFF", "WITHDRAW_1", "WITHDRAW_5", "WITHDRAW_10", "WITHDRAW_X", "WITHDRAW_ALL", "WITHDRAW_ALL_BUT_1", "WITHDRAW_PLACEHOLDER"};
    static final String[] WITHDRAW_NAMES = {"Off", "Withdraw-1", "Withdraw-5", "Withdraw-10", "Withdraw-X", "Withdraw-All", "Withdraw-All-But-1", "Placeholder"};
    private static final String[][] WITHDRAW_OPS = {{}, {"withdraw1"}, {"withdraw5"}, {"withdraw10"}, {"withdrawx"}, {"withdrawall"},
        {"withdrawallbut1", "withdrawallbutone"}, {"placeholder"}};
    static final String[] DEPOSIT_MODES = {"OFF", "DEPOSIT_1", "DEPOSIT_5", "DEPOSIT_10", "DEPOSIT_X", "DEPOSIT_ALL", "EXTRA_OP"};
    static final String[] DEPOSIT_NAMES = {"Off", "Deposit-1", "Deposit-5", "Deposit-10", "Deposit-X", "Deposit-All", "Eat/Wield/Etc."};
    private static final String[][] DEPOSIT_OPS = {{}, {"deposit1", "store1"}, {"deposit5", "store5"}, {"deposit10", "store10"}, {"depositx", "storex"},
        {"depositall", "storeall"}, {"eat", "wield", "wear", "drink", "equip"}};
    /** Bank, bank inventory side, deposit box. */
    private static final int[] BANK_INTERFACES = {762, 763, 11};

    static String norm(String option) {
        return clean(option).toLowerCase().replace(" ", "").replace("-", "");
    }

    /**
     * RUNELITE-PLUGINS-12/14 Bank withdraw / deposit shift-click (MenuEntrySwapperPlugin.swapBank, bankWithdrawShiftClick /
     * bankDepositShiftClick, default Off): with Shift held on a bank item whose left-click is Withdraw-n / Deposit-n, the chosen
     * option of the SAME item becomes the left-click. Matched on the option text (the 667 and OSRS bank ops differ in number, not in
     * name). True when anything moved.
     */
    static boolean bankShift(List<MiniMenuEntryInner> entries, boolean shift) {
        if (!shift || entries.size() < 2) {
            return false;
        }
        MiniMenuEntryInner top = entries.get(entries.size() - 1);
        int iface = top.v3 >>> 16;
        boolean bank = false;
        for (int id : BANK_INTERFACES) {
            bank |= id == iface;
        }
        if (!bank) {
            return false;
        }
        String topOp = norm(top.op);
        String[] wanted;
        if (topOp.startsWith("withdraw")) {
            wanted = WITHDRAW_OPS[indexOf(WITHDRAW_MODES, RspsHudConfig.get(PLUGIN + ".bankWithdrawShiftClick"))];
        } else if (topOp.startsWith("deposit") || topOp.startsWith("store")) {
            wanted = DEPOSIT_OPS[indexOf(DEPOSIT_MODES, RspsHudConfig.get(PLUGIN + ".bankDepositShiftClick"))];
        } else {
            return false;
        }
        for (int i = entries.size() - 2; i >= 0; i--) {
            MiniMenuEntryInner e = entries.get(i);
            if (e.v3 != top.v3 || e.v2 != top.v2) {
                continue;
            }
            String op = norm(e.op);
            for (String w : wanted) {
                if (op.equals(w)) {
                    entries.remove(i);
                    // IF_BUTTONX2 (1002) = menu-only op: the client never runs it as a left-click and sorts it below the rest.
                    // Same packet as IF_BUTTONX1 (MiniMenu.doAction -> ifButtonXSend), so like the donor (CC_OP_LOW_PRIORITY ->
                    // CC_OP in bankModeSwap) it becomes a normal op.
                    if (e.action == com.jagex.core.constants.MiniMenuAction.IF_BUTTONX2) {
                        e.action = com.jagex.core.constants.MiniMenuAction.IF_BUTTONX1;
                    }
                    entries.add(e);
                    return true;
                }
            }
        }
        return false;
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return i;
            }
        }
        return 0;
    }

    /** onPostMenuSort / swapMenuEntry for every entry, bottom (index 0) to top. True when anything moved. */
    static boolean apply(List<MiniMenuEntryInner> entries, boolean shift) {
        boolean moved = false;
        for (int index = 0; index < entries.size(); index++) {
            MiniMenuEntryInner entry = entries.get(index);
            String option = clean(entry.op);
            String target = clean(entry.opBase);
            List<String[]> rows = BY_OPTION.get(option);
            if (rows == null) {
                continue;
            }
            for (String[] row : rows) {
                if (!targetMatches(row[1], target) || !enabled(row[3], shift)) {
                    continue;
                }
                int other = findIndex(entries, index, row[2], target, "S".equals(row[4]));
                if (other >= 0) {
                    entries.set(index, entries.get(other));
                    entries.set(other, entry);
                    moved = true;
                    break;
                }
            }
        }
        return moved;
    }

    /** MenuEntrySwapperPlugin.findIndex: the top-most entry below [limit] with that option (or containing it) and the same target. */
    private static int findIndex(List<MiniMenuEntryInner> entries, int limit, String option, String target, boolean strict) {
        for (int i = limit - 1; i >= 0; i--) {
            MiniMenuEntryInner e = entries.get(i);
            String o = clean(e.op);
            if ((strict ? o.equals(option) : o.contains(option)) && clean(e.opBase).equals(target)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean targetMatches(String want, String target) {
        if (want == null) {
            return true;
        }
        if (want.startsWith("*")) {
            return target.endsWith(want.substring(1));
        }
        return target.equals(want);
    }

    static boolean enabled(String condition, boolean shift) {
        if (condition.startsWith("+")) {
            if (!shift) {
                return false;
            }
            condition = condition.substring(1);
        }
        int eq = condition.indexOf('=');
        if (eq < 0) {
            return RspsHudConfig.bool(PLUGIN + "." + condition);
        }
        String key = condition.substring(0, eq);
        String value = condition.substring(eq + 1);
        if ("STAIRS".equals(key)) {
            key = shift ? "swapStairsShiftClick" : "swapStairsLeftClick";
        }
        return value.equals(RspsHudConfig.get(PLUGIN + "." + key));
    }

    /** Text.removeTags + toLowerCase. */
    static String clean(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        boolean tag = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') {
                tag = true;
            } else if (c == '>' && tag) {
                tag = false;
            } else if (!tag) {
                out.append(c);
            }
        }
        return out.toString().replace(' ', ' ').trim().toLowerCase();
    }

    private static boolean shift() {
        KeyboardMonitor keys = KeyboardMonitor.instance;
        return keys != null && keys.isPressed(KEY_SHIFT);
    }
}
