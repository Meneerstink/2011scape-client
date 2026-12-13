import com.jagex.graphics.Font;
import com.jagex.graphics.Fonts;
import com.jagex.game.runetek6.config.objtype.ObjType;
import com.jagex.game.runetek6.config.objtype.ObjTypeList;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RUNELITE-PLUGINS-12/06: RuneLite Item Charges (net.runelite.client.plugins.itemcharges, BSD-2). ItemChargeOverlay draws the charge
 * count of an item in its slot: small font at (x - 1, y + 15), black shadow at +1,+1, colour from ItemChargePlugin.getColor (very low
 * warning red at <= 1, low warning yellow at <= 2, else white). Shown on the inventory interfaces and the equipment (showOnInventory /
 * showOnEquipment).
 * <p>
 * Difference with the donor: RuneLite finds the item in ItemWithCharge by OSRS item id. Our cache mixes 667 and imported OSRS ids, so
 * the same table is matched on the item NAME instead: every ItemWithCharge entry is "Name(n)" / "Name (n)" in both caches; the base
 * name decides the ItemChargeType (and so which setting shows it). Items whose charges RuneLite reads from chat messages
 * (ItemWithConfig) come from the server ({@link #handleServer}). Not on this server, so no setting: dodgy necklace, amulet of
 * chemistry/bounty, bracelet of slaughter, expeditious bracelet.
 */
public final class RspsItemCharges {

    static final String PLUGIN = "itemcharges";

    /** Interfaces showOnInventory + showOnEquipment cover here: inventory, bank side, deposit box, shop side, GE side, equipment. */
    private static final int[] INTERFACES = {679, 763, 11, 621, 107, 387, 670};

    /** ItemChargeType -> its show setting; index = type. */
    static final String[] TYPE_KEYS = {
        "showTeleportCharges", "showImpCharges", "showFungicideCharges", "showWateringCanCharges", "showWaterskinCharges",
        "showBellowCharges", "showBasketCharges", "showSackCharges", "showAbyssalBraceletCharges", "showPotionDoseCount",
        "showGuthixRestDoses",
        // RUNELITE-PLUGINS-12/24: ItemWithConfig - the counters the server owns and sends ("chg|forging|binding|clay|explorer|blood essence").
        "showRingOfForgingCount", "showBindingNecklaceCharges", "showBraceletOfClayCharges", "showExplorerRingCharges",
        "showBloodEssenceCharges",
    };
    static final int TELEPORT = 0, IMPBOX = 1, FUNGICIDE = 2, WATERCAN = 3, WATERSKIN = 4, BELLOWS = 5, BASKET = 6, SACK = 7,
        ABYSSAL_BRACELET = 8, POTION = 9, GUTHIX_REST = 10, FORGING = 11, BINDING = 12, CLAY = 13, EXPLORER = 14, BLOOD_ESSENCE = 15;

    /** The last server counters, index type - FORGING; -1 = not known yet (nothing is drawn). */
    static final int[] server = {-1, -1, -1, -1, -1};

    /** RspsHud "chg": forging|binding|clay|explorer|blood essence (ItemChargeHud). */
    static synchronized void handleServer(String rest) {
        String[] parts = rest.split("\\|");
        for (int i = 0; i < server.length; i++) {
            try {
                server[i] = i < parts.length ? Integer.parseInt(parts[i].trim()) : -1;
            } catch (NumberFormatException e) {
                server[i] = -1;
            }
        }
    }

    /**
     * RUNELITE-PLUGINS-12/45: ItemChargeConfig 'Notifications' - a notification when a charged jewellery item breaks, read from the
     * game message as ItemChargePlugin.onChatMessage does. Only the items whose break message this server sends; the match ignores
     * case and colour tags so both the OSRS wording and ours count. Index = NOTIFY_KEYS.
     */
    static final String[] NOTIFY_KEYS = {"recoilNotification", "bindingNotification", "ringOfForgingNotification", "braceletOfClayNotification"};
    /** The notifier texts of ItemChargePlugin.onChatMessage, word for word. */
    static final String[] NOTIFY_TEXT = {"Your Ring of Recoil has shattered", "Your Binding necklace has disintegrated.",
        "Your ring of forging has melted.", "Your bracelet of clay has crumbled to dust"};

    /** The NOTIFY_KEYS index of a break message, or -1. */
    static int breakType(String message) {
        if (message == null) {
            return -1;
        }
        String m = message.replaceAll("<[^>]*>", "").trim().toLowerCase();
        if (m.startsWith("your ring of recoil has shattered")) {
            return 0;
        }
        if (m.startsWith("your binding necklace has disintegrated")) {
            return 1;
        }
        if (m.startsWith("your ring of forging has") && (m.contains("melted") || m.contains("crumbled"))) {
            return 2;
        }
        if (m.startsWith("your bracelet of clay") && (m.contains("crumble") || m.contains("dust"))) {
            return 3;
        }
        return -1;
    }

    /** Game message hook (ServerConnectionReader, next to RspsToaExtended.chatMessage). */
    static void chatMessage(int type, String message) {
        if ((type != 0 && type != 109) || !RspsHudConfig.enabled(PLUGIN)) { // 109 = filtered game message
            return;
        }
        int t = breakType(message);
        if (t >= 0 && RspsHudConfig.bool(PLUGIN + "." + NOTIFY_KEYS[t])) {
            // RUNELITE-PLUGINS-12/53: this hook runs before the client adds the server's line; shown on the next frame, so the
            // notification comes AFTER the message that caused it (RuneLite notifies after onChatMessage).
            pendingNotify = NOTIFY_TEXT[t];
        }
    }

    private static volatile String pendingNotify;

    /** Every frame (RspsHud): the notification of the last break message, now that its chat line is there. */
    static void flushNotify() {
        String text = pendingNotify;
        if (text != null) {
            pendingNotify = null;
            RspsHud.notify(text);
        }
    }

    static synchronized void resetServer() {
        java.util.Arrays.fill(server, -1);
    }

    /** The type of an item whose charges the server sends (by name, both caches), or -1. */
    static int serverType(String name) {
        if (name == null) {
            return -1;
        }
        String n = name.trim().toLowerCase();
        if (n.equals("ring of forging")) {
            return FORGING;
        }
        if (n.equals("binding necklace")) {
            return BINDING;
        }
        if (n.equals("bracelet of clay")) {
            return CLAY;
        }
        if (n.startsWith("explorer's ring") || n.startsWith("explorers ring")) {
            return EXPLORER;
        }
        if (n.equals("blood essence (active)")) { // one active essence per player (BloodEssence.activate)
            return BLOOD_ESSENCE;
        }
        return -1;
    }

    /** Base names (lower case) of ItemWithCharge entries per type; POTION = any other "(1)".."(4)" item with a Drink option. */
    private static final String[][] NAMES = {
        {"amulet of glory", "amulet of eternal glory", "burning amulet", "combat bracelet", "skills necklace", "enchanted lyre",
            "teleport crystal", "digsite pendant", "games necklace", "necklace of passage", "ring of dueling", "ring of duelling", "ring of returning",
            "ring of wealth", "slayer ring"},
        {"imp-in-a-box"},
        {"fungicide spray"},
        {"watering can"},
        {"waterskin"},
        {"ogre bellows"},
        {"apples", "bananas", "oranges", "strawberries", "tomatoes"},
        {"cabbages", "onions", "potatoes"},
        {"abyssal bracelet"},
        {},
        {"guthix rest"},
    };

    private static final Pattern CHARGES = Pattern.compile("^(.*?)\\s*\\((\\d+)\\)$");

    /** item id -> {type, charges}; {-1, 0} = no charges. Names never change while the client runs. */
    private static final Map<Integer, int[]> CACHE = new HashMap<Integer, int[]>();

    private static final int[] NONE = {-1, 0};

    private RspsItemCharges() {
    }

    /** Called right after an item sprite of {@code child} was drawn at (x, y). */
    /**
     * The interface a drawn item belongs to. The backpack slots are cc_create children (ScriptRunner: {@code cc.layer = parent.slot},
     * {@code cc.id = <child index>}), so their own id has no interface in it - rb 05-12 measured if=0 for every inventory item.
     */
    static int interfaceOf(int id, int layer) {
        return (id >>> 16) != 0 ? id >>> 16 : layer >>> 16;
    }

    static void draw(Component child, int x, int y) {
        if (child.invObject == -1 || !RspsHudConfig.enabled(PLUGIN) || !shownOn(interfaceOf(child.id, child.layer))) {
            return;
        }
        int[] charge = lookup(child.invObject);
        if (charge[0] < 0 || !RspsHudConfig.bool(PLUGIN + "." + TYPE_KEYS[charge[0]])) {
            return;
        }
        Font font = Fonts.p11 != null ? Fonts.p11 : RspsHud.font();
        if (font == null) {
            return;
        }
        int count = charge[1];
        if (charge[0] >= FORGING) {
            count = server[charge[0] - FORGING];
            if (count < 0) {
                return;
            }
        }
        String text = String.valueOf(count);
        int tx = x - 1;
        int ty = y + 15;
        font.render(text, tx + 1, ty + 1, 0, 0xFF000000);
        font.render(text, tx, ty, 0, colour(count));
    }

    /** ItemChargePlugin.getColor. */
    /** The charges to show for [obj] (name count, or the server's counter for ItemWithConfig items); -1 = none / setting off. */
    static int chargesOf(int obj) {
        int[] charge = lookup(obj);
        if (charge[0] < 0 || !RspsHudConfig.bool(PLUGIN + "." + TYPE_KEYS[charge[0]])) {
            return -1;
        }
        return charge[0] >= FORGING ? server[charge[0] - FORGING] : charge[1];
    }

    /**
     * RUNELITE-PLUGINS-12/49: ItemChargeConfig "Infoboxes" (default off) - ItemChargePlugin.updateInfoboxes: one infobox per worn item
     * with charges (in equipment slot order), the item's icon, the count in the warning colour (ItemChargeInfobox.getTextColor) and
     * the item name as tooltip; no box at 0 charges.
     */
    static void addInfoboxes() {
        if (!RspsHudConfig.enabled(PLUGIN) || !RspsHudConfig.bool(PLUGIN + ".showInfoboxes")) {
            return;
        }
        ClientInventory worn = ClientInventory.get(94, false);
        if (worn == null) {
            return;
        }
        for (int obj : worn.objs) {
            if (obj < 0) {
                continue;
            }
            int count = chargesOf(obj);
            if (count <= 0) {
                continue;
            }
            ObjType type = ObjTypeList.instance == null ? null : ObjTypeList.instance.list(obj);
            RspsInfoBoxes.add(RspsSprites.item(obj), String.valueOf(count), colour(count), type == null ? null : type.name);
        }
    }

    static int colour(int charges) {
        if (charges <= RspsHudConfig.integer(PLUGIN + ".veryLowWarning")) {
            return 0xFF000000 | RspsHudConfig.colour(PLUGIN + ".veryLowWarningColor");
        }
        if (charges <= RspsHudConfig.integer(PLUGIN + ".lowWarning")) {
            return 0xFF000000 | RspsHudConfig.colour(PLUGIN + ".lowWarningColor");
        }
        return 0xFFFFFFFF;
    }

    static boolean shownOn(int interfaceId) {
        for (int id : INTERFACES) {
            if (id == interfaceId) {
                return true;
            }
        }
        return false;
    }

    static int[] lookup(int obj) {
        int[] cached = CACHE.get(obj);
        if (cached != null) {
            return cached;
        }
        int[] result = NONE;
        ObjType type = ObjTypeList.instance == null ? null : ObjTypeList.instance.list(obj);
        if (type != null && type.certtemplate == -1) {
            int fromServer = serverType(type.name);
            result = fromServer >= 0 ? new int[]{fromServer, 0} : classify(type.name, hasDrink(type.iop));
        }
        CACHE.put(obj, result);
        return result;
    }

    /** {type, charges} for an item name, or {-1, 0}. */
    static int[] classify(String name, boolean drinkable) {
        if (name == null) {
            return NONE;
        }
        Matcher m = CHARGES.matcher(name.trim());
        if (!m.matches()) {
            return NONE;
        }
        String base = m.group(1).toLowerCase();
        int charges;
        try {
            charges = Integer.parseInt(m.group(2));
        } catch (NumberFormatException e) {
            return NONE;
        }
        for (int t = 0; t < NAMES.length; t++) {
            for (String n : NAMES[t]) {
                if (n.equals(base)) {
                    return new int[]{t, charges};
                }
            }
        }
        // RuneLite ItemWithCharge POTION: every potion "(1)".."(4)" (also mixes "(1)"/"(2)").
        if (drinkable && charges >= 1 && charges <= 4) {
            return new int[]{POTION, charges};
        }
        return NONE;
    }

    private static boolean hasDrink(String[] ops) {
        if (ops == null) {
            return false;
        }
        for (String op : ops) {
            if (op != null && op.equalsIgnoreCase("Drink")) {
                return true;
            }
        }
        return false;
    }
}
