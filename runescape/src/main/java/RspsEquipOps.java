import com.jagex.game.runetek6.config.objtype.ObjType;
import com.jagex.game.runetek6.config.objtype.ObjTypeList;

/**
 * EQUIPBONUS-OPTIE-BROKEN (owner 27-11): the inventory next to the Equipment Bonuses screen (670:0) is built by CS2 2739 with
 * cc_setop(1, "Equip") on EVERY item, so a broken Infernal cape, food or runes showed "Equip". OSRS only offers Equip there for items
 * that can be worn. An item can be worn when one of its inventory ops is Wear / Wield / Equip (the same ops the normal inventory shows).
 */
public final class RspsEquipOps {

    private RspsEquipOps() {
    }

    public static boolean wearable(int obj) {
        try {
            ObjType type = ObjTypeList.instance.list(obj);
            if (type == null || type.iop == null) {
                return false;
            }
            for (String op : type.iop) {
                if (op == null) {
                    continue;
                }
                if (op.equalsIgnoreCase("Wear") || op.equalsIgnoreCase("Wield") || op.equalsIgnoreCase("Equip")) {
                    return true;
                }
            }
            return false;
        } catch (RuntimeException e) {
            return true; // never hide the op on a lookup problem
        }
    }
}
