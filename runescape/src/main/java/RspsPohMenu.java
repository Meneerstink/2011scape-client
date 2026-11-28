import com.jagex.game.runetek6.config.vartype.TimedVarDomain;

/**
 * POH-REMOVE-BUITEN-BOUWMODUS (owner 2026-11-28): the rev-667 furniture locs carry "Remove" as a fixed op, so it showed on every
 * piece (chair, bed, the Otherworldly garden theme ...) also outside building mode. OSRS shows Remove only in building mode (its
 * furniture are multilocs on the building-mode varbit). Here: a loc's "Remove" / "Remove-room" op is left out of the menu while
 * the building-mode varbit 2176 is off. Only house locs carry an op named exactly "Remove" in this cache (scan 28-11: 958 locs,
 * all POH furniture/hotspot pieces); the server checks building mode on every Remove anyway.
 */
public final class RspsPohMenu {

    /** PlayerHouse.BUILD_MODE_VARBIT on the server. */
    static final int BUILD_MODE_VARBIT = 2176;

    private RspsPohMenu() {
    }

    /** Whether the loc op [op] stays out of the menu. */
    public static boolean hidden(String op) {
        if (op == null || !(op.equalsIgnoreCase("Remove") || op.equalsIgnoreCase("Remove-room"))) {
            return false;
        }
        return !buildMode();
    }

    static boolean buildMode() {
        try {
            return TimedVarDomain.instance != null && TimedVarDomain.instance.getVarBitValue(BUILD_MODE_VARBIT) == 1;
        } catch (RuntimeException e) {
            return true;
        }
    }
}
