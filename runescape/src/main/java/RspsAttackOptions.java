/**
 * CONTROLS-SETTINGS (owner 2026-11-28/29, design v3): the OSRS Controls Settings "Player 'Attack' options" and "NPC 'Attack' options"
 * (Depends on combat levels / Always right-click / Left-click where available / Hidden). The server keeps them per account
 * (ClientHudConfig controls.playerAttack / controls.npcAttack, values DEPENDS / RIGHT / LEFT / HIDDEN) and pushes them with the
 * other settings; MiniMenu asks here for the priority offset of every Attack entry (2000 = right-click only, 0 = left-click).
 */
final class RspsAttackOptions {
    static final int HIDE = -1;
    private static final int RIGHT_CLICK = 2000;

    private RspsAttackOptions() {
    }

    /** The offset for an npc's Attack entry; [current] is what the 667 rule gives ("Depends on combat levels"). */
    static int npc(int current) {
        return apply(RspsHudConfig.get("controls.npcAttack"), current);
    }

    /** The offset for a player's Attack entry; [current] is what the 667 rules give (levels, clan, team). */
    static int player(int current) {
        return apply(RspsHudConfig.get("controls.playerAttack"), current);
    }

    static int apply(String mode, int current) {
        if ("RIGHT".equalsIgnoreCase(mode)) {
            return RIGHT_CLICK;
        }
        if ("LEFT".equalsIgnoreCase(mode)) {
            return 0;
        }
        if ("HIDDEN".equalsIgnoreCase(mode)) {
            return HIDE;
        }
        return current;
    }
}
