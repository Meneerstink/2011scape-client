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
 * (ItemWithConfig: ring of forging, dodgy/binding necklace, bracelet of slaughter, ...) are not here yet.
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
    };
    static final int TELEPORT = 0, IMPBOX = 1, FUNGICIDE = 2, WATERCAN = 3, WATERSKIN = 4, BELLOWS = 5, BASKET = 6, SACK = 7,
        ABYSSAL_BRACELET = 8, POTION = 9, GUTHIX_REST = 10;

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
        String text = String.valueOf(charge[1]);
        int tx = x - 1;
        int ty = y + 15;
        font.render(text, tx + 1, ty + 1, 0, 0xFF000000);
        font.render(text, tx, ty, 0, colour(charge[1]));
    }

    /** ItemChargePlugin.getColor. */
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
            result = classify(type.name, hasDrink(type.iop));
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
