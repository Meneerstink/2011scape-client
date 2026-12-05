import com.jagex.game.runetek6.config.loctype.LocType;
import com.jagex.game.runetek6.config.loctype.LocTypeList;
import com.jagex.game.runetek6.config.vartype.TimedVarDomain;

/**
 * RUNELITE-PLUGINS-12/12: Barrows Door Highlighter (plugin hub, hansjm10/Barrows-Door-Highlighter, BSD-2, Jordan Hans). The 32
 * tunnel door leaves (BARROWS_DOOR_A..P, left and right) on plane 0: the door's impostor (multiloc child) tells whether it is
 * unlocked - the donor checks that the impostor has actions; ours: the child carries "Open" (6714/6733), the locked one has none
 * (6715/6734, server Barrows.LEFT/RIGHT_DOOR_PARENTS on varbits 469..484). Unlocked green, locked red, "Highlight Doors" BOTH by
 * default. The donor fills the wall object's convex hull and strokes it (OverlayUtil.renderPolygon: 2 px border, fill alpha 50);
 * here the same colours outline and fill the door model through RspsModelOutline (the loc render hook).
 */
final class RspsBarrowsDoors {

    static final String PLUGIN = "barrowsdoors";

    static final String[] MODES = {"LOCKED", "UNLOCKED", "BOTH", "NEITHER"};
    static final String[] MODE_NAMES = {"Locked", "Unlocked", "Both", "Neither"};

    /** Server Barrows.LEFT_DOOR_PARENTS 6716..6731 and RIGHT_DOOR_PARENTS 6735..6750 (OSRS BARROWS_DOOR_A_L..P_R). */
    static boolean isDoor(int id) {
        return (id >= 6716 && id <= 6731) || (id >= 6735 && id <= 6750);
    }

    private RspsBarrowsDoors() {
    }

    /** The outline for a rendered loc, or null. */
    static RspsModelOutline.Request request(int id) {
        if (!isDoor(id) || !RspsHudConfig.enabled(PLUGIN)) {
            return null;
        }
        PlayerEntity self = PlayerEntity.self;
        if (self == null || self.level != 0) {
            return null;
        }
        String mode = RspsHudConfig.get(PLUGIN + ".highlightDoors");
        if ("NEITHER".equals(mode)) {
            return null;
        }
        LocType type = LocTypeList.instance == null ? null : LocTypeList.instance.list(id);
        LocType impostor = type == null ? null : type.getMultiLoc(TimedVarDomain.instance);
        if (impostor == null) {
            return null;
        }
        boolean unlocked = unlocked(impostor.ops);
        if (("UNLOCKED".equals(mode) && !unlocked) || ("LOCKED".equals(mode) && unlocked)) {
            return null;
        }
        int colour = RspsHudConfig.colour(PLUGIN + (unlocked ? ".unlockedDoorColor" : ".lockedDoorColor"));
        if ((colour >>> 24) == 0) {
            return null;
        }
        return new RspsModelOutline.Request(colour, 2, 0, (colour & 0xFFFFFF) | (50 << 24));
    }

    static boolean unlocked(String[] ops) {
        if (ops == null) {
            return false;
        }
        for (String op : ops) {
            if (op != null && op.equalsIgnoreCase("Open")) {
                return true;
            }
        }
        return false;
    }
}
