import static com.jagex.core.constants.ClientScriptOpCode.*;

import java.util.ArrayList;
import java.util.List;

/**
 * E7 (owner 2026-10-03, "onze bank moet precies functioneren als osrs bank"): the OSRS bank controls the revision-667
 * cache never had, built from the client's own script engine instead of a cache edit. The server stays in charge
 * (BankOptions.kt): it names the state on the side channel, lays out the buttons and maps every op.
 *
 * <ul>
 * <p>BANK-GE-667-RESTORE (owner 11-12): the bank is the 667 bank again. Script 1453 (bank item ops) is the cache's own, no
 * placeholders; the OSRS buttons/state below are no longer sent by the server (kept only so an older server cannot break us).
 * <li>Patched 1540 (bank side inventory 763): the cache's own 667 menu (Deposit-1/5/10/&lt;X&gt;/X/All) plus op7 / op8 = the
 *     item's own Eat/Drink and Wear/Wield (SPELER-20261205-2, kept by the owner).</li>
 * <li>{@link #SCRIPT_BUTTON}: a bank button (background graphic + label with up to two ops) as dynamic children of a
 *     layer, positioned from the bottom edge when asked (the 667 bottom bar's own y mode 2).</li>
 * </ul>
 * The server sends {@code __RSPS_BANK__:state|<quantity mode 0-4>|<always placeholder 0/1>} before it opens the bank and
 * after every change, then reruns 1451 / 1448 so both menus are rebuilt with the new layout.
 */
public final class RspsBank {

    static final String PREFIX = "__RSPS_BANK__:";

    public static final int SCRIPT_BUTTON = 40110;
    static final int SCRIPT_BUTTON_HOVER = 40111;

    /** The cache scripts this class replaces. */
    static final int BANK_ITEM_OPS = 1453;
    static final int BANK_SIDE_INVENTORY = 1540;
    /** SPELER-20261205-2/09: the herb sack, open herb sack, seed box and open seed box (server Sacks.kt). */
    static final int SACK_FIRST = 25472;
    static final int SACK_LAST = 25475;
    /** SPELER-20261205-2/11: the plank sack (server MahoganyHomes.PLANK_SACK). */
    static final int PLANK_SACK = 25703;

    static final int MODE_ONE = 0;
    static final int MODE_FIVE = 1;
    static final int MODE_TEN = 2;
    static final int MODE_X = 3;
    static final int MODE_ALL = 4;

    static final int INV_BANK = 95;
    static final int INV_INVENTORY = 93;
    static final int VARP_CUSTOM_QUANTITY = 1249;
    static final int BANK_ROOT = 762 << 16;

    /** OSRS script 278: a placeholder is drawn with transparency 120. */
    static final int PLACEHOLDER_TRANSPARENCY = 120;

    /** The 667 bank's own button backgrounds (762:15 / 17 / 19 use 1431, a selected toggle 1433 - cache script 1487). */
    static final int SPRITE_BUTTON = 1431;
    static final int SPRITE_BUTTON_SELECTED = 1433;

    /** Hover transparency of the 667 bank buttons (onMouseOver 1357 with 100, onMouseLeave 1501 back to 0). */
    static final int HOVER_TRANSPARENCY = 100;

    static final int ORANGE = 0xFF981F;
    static final int WHITE = 0xFFFFFF;

    static final int HOOK_MOUSE_Y = Integer.MIN_VALUE + 2;
    static final int HOOK_SOURCE_LAYER = Integer.MIN_VALUE + 3;
    static final int HOOK_SOURCE_CHILD = Integer.MIN_VALUE + 5;
    static final int HOOK_TARGET_LAYER = Integer.MIN_VALUE + 6;

    /** Cache 1453's own drag hooks, kept as they are. */
    static final int SCRIPT_BANK_DRAG = 1454;
    static final int SCRIPT_BANK_DRAG_COMPLETE = 1482;

    /** Cache script 154: (inv, slot, component, child, drag mode, drag target; op1..op9) - one inventory item with its ops. */
    static final int SCRIPT_INVENTORY_ITEM = 154;

    /** Cache script 153: (component, inv, columns, rows, drag mode, drag target; op1..op9) - a whole inventory grid (run by 150 / 151). */
    static final int SCRIPT_INVENTORY_GRID = 153;

    /** The deposit box's inventory grid (11:17), built by 150 with the server's Deposit ops. */
    static final int DEPOSIT_BOX_GRID = (11 << 16) | 17;

    /**
     * INTERFACES-OSRS-GROOTTE/11: the grid of the OSRS deposit box 192 ported as interface 1269 (OsrsUiWindowsPort.DEPOSIT_GRID 88,
     * data/cfg/osrsui/interfaces.tsv 192 -> 1269), same ops as {@link #DEPOSIT_BOX_GRID}.
     */
    static final int DEPOSIT_BOX_GRID_OSRS = (1269 << 16) | 88;

    private static ClientScript inventoryGrid;

    private static volatile int mode = MODE_ONE;
    private static volatile boolean alwaysPlaceholder;

    private static ClientScript sideInventory;
    private static boolean gridFor = true;

    private RspsBank() {
    }

    static void handle(String payload) {
        try {
            if (payload.startsWith("state|")) {
                String[] parts = payload.substring("state|".length()).split("\\|");
                int m = Integer.parseInt(parts[0].trim());
                mode = m >= MODE_ONE && m <= MODE_ALL ? m : MODE_ONE;
                alwaysPlaceholder = parts.length > 1 && "1".equals(parts[1].trim());
                // SPELER-20261205-2/08: OSRS bank menu 'Inventory item options' (script 1428), default on; an older server sends no 3rd field.
                inventoryItemOptions = parts.length <= 2 || !"0".equals(parts[2].trim());
            }
        } catch (RuntimeException malformed) {
            mode = MODE_ONE;
            alwaysPlaceholder = false;
            inventoryItemOptions = true;
        }
    }

    /** OSRS 'Inventory item options': while on, the bank/deposit box inventory also shows Eat/Drink, Wear/Wield and Empty. */
    private static volatile boolean inventoryItemOptions = true;

    static boolean inventoryItemOptions() {
        return inventoryItemOptions;
    }

    /** Called by {@link ClientScriptList#list}: a script of ours for [id], or null for the cache's own. */
    public static synchronized ClientScript script(int id) {
        switch (id) {
            // BANK-GE-667-RESTORE (owner 11-12 'bank volledig restoren naar 667, eten en wearen vanuit bank mag blijven'): the
            // cache's own 1453 (Withdraw-1/5/10/<X>/X/All/All but one); 1540 = the cache's own 667 menu + Eat/Drink, Wear/Wield.
            case BANK_ITEM_OPS:
                return null;
            case BANK_SIDE_INVENTORY:
                return sideInventory != null ? sideInventory : (sideInventory = sideInventory());
            case SCRIPT_INVENTORY_GRID:
                if (gridFor != inventoryItemOptions) {
                    inventoryGrid = null;
                    gridFor = inventoryItemOptions;
                }
                return inventoryGrid != null ? inventoryGrid : (inventoryGrid = inventoryGrid());
            case SCRIPT_BUTTON:
                return button();
            case SCRIPT_BUTTON_HOVER:
                return hover();
            default:
                return null;
        }
    }

    /* ------------------------------------------------ scripts ------------------------------------------------ */

    /** The cache's bank layout script: lays the items of each tab out and stops at the first slot whose count is 0. */
    static final int SCRIPT_BANK_LAYOUT = 1456;

    /**
     * INV_GETNUM as the bank layout (script 1456) sees it: the 667 bank ends its list at the first count of 0 ("1000 ->
     * local0"), so a placeholder (an item with count 0, OSRS script 278) hid itself and every item after it - the owner's
     * "the bank shows placeholders really weird" (2026-10-04 031525; seen in the agent's client: after 'Placeholder' on
     * slot 1 only the coins in slot 0 were left). Inside 1456 a placeholder counts as present; its own slot still draws it
     * with no number (patched 1453).
     */
    static int layoutCount(int inv, int slot, int scriptId, int count) {
        // BANK-GE-667-RESTORE (owner 11-12): no placeholders any more - the cache's own count (the server drops count-0 stacks at login).
        return count;
    }

    /**
     * BANK-GE-667-RESTORE: the cache's own 1540 (component) instruction for instruction (cs2dis 1540: 4 x 7 grid, more than 5 =
     * Deposit-1/5/10/&lt;X&gt;/X/All, 2-5 = no Deposit-10, 1 or empty = "Deposit"), with one change: op7 / op8 are the item's own
     * "Eat"/"Drink" (iop1) and "Wear"/"Wield" (iop2) - SPELER-20261205-2, server Bank.useInventoryItem opcodes 18 / 10 - in place
     * of the 667 params 1264 / 1265 at op8 / op9 (never enabled by the server). Int locals 0 component (arg), 1 x gap, 2 y gap,
     * 3 slot, 4 size, 5 object, 6 count; string locals 0 / 1 (op7 / op8).
     */
    static ClientScript sideInventory() {
        Asm c = new Asm();
        c.iload(0).op(CC_DELETEALL);
        c.iload(0).op(IF_GETWIDTH).i(36).i(4).op(MULTIPLY).op(SUB).i(3).op(DIVIDE).op(POP_INT_LOCAL, 1);
        c.iload(0).op(IF_GETHEIGHT).i(32).i(7).op(MULTIPLY).op(SUB).i(6).op(DIVIDE).op(POP_INT_LOCAL, 2);
        c.i(0).op(POP_INT_LOCAL, 3);
        c.i(INV_INVENTORY).op(INV_SIZE).op(POP_INT_LOCAL, 4);

        int top = c.mark();
        c.iload(3).iload(4);
        int body = c.branch(BRANCH_LESS_THAN);
        int end = c.branch(BRANCH);
        c.land(body);
        c.iload(0).i(Component.TYPE_GRAPHIC).iload(3).op(CC_CREATE);
        c.i(36).i(32).i(0).i(0).op(CC_IF_SETSIZE);
        c.i(36).iload(1).op(ADD).iload(3).i(4).op(MODULO).op(MULTIPLY);
        c.iload(3).i(4).op(DIVIDE).i(32).iload(2).op(ADD).op(MULTIPLY);
        c.i(0).i(0).op(CC_IF_SETPOSITION);

        c.s("").op(POP_STRING_LOCAL, 0);
        c.s("").op(POP_STRING_LOCAL, 1);
        c.i(0).op(POP_INT_LOCAL, 6);
        c.i(INV_INVENTORY).iload(3).op(INV_GETOBJ).op(POP_INT_LOCAL, 5);
        c.iload(5).i(-1);
        int emptySlot = c.branch(BRANCH_EQUALS);
        c.i(INV_INVENTORY).iload(5).op(INV_TOTAL).op(POP_INT_LOCAL, 6);
        c.iload(5).i(1).op(OC_IOP).op(POP_STRING_LOCAL, 0);
        keepIf(c, 0, "Eat", "Drink");
        c.iload(5).i(2).op(OC_IOP).op(POP_STRING_LOCAL, 1);
        keepIf(c, 1, "Wear", "Wield");
        c.land(emptySlot);

        // More than 5: the full 667 menu.
        c.iload(6).i(5);
        int many = c.branch(BRANCH_GREATER_THAN);
        c.iload(6).i(1);
        int some = c.branch(BRANCH_GREATER_THAN);
        int one = c.branch(BRANCH);

        c.land(many);
        depositItem(c, "Deposit-1", "Deposit-5", "Deposit-10", true);
        int doneMany = c.branch(BRANCH);
        c.land(some);
        depositItem(c, "Deposit-1", "Deposit-5", "", true);
        int doneSome = c.branch(BRANCH);
        c.land(one);
        depositItem(c, "Deposit", "", "", false);
        c.land(doneMany);
        c.land(doneSome);

        c.iload(3).i(1).op(ADD).op(POP_INT_LOCAL, 3);
        c.jumpTo(top);
        c.land(end);
        c.op(RETURN);
        return c.build(BANK_SIDE_INVENTORY, 7, 2, 1, 0);
    }

    /** One slot through the cache's 154 (inv, slot, component, child, drag mode, drag target; op1..op9), as cache 1540 calls it. */
    private static void depositItem(Asm c, String op1, String op2, String op3, boolean amounts) {
        c.i(INV_INVENTORY).iload(3).iload(0).iload(3).i(1).i(-1);
        c.s(op1).s(op2).s(op3);
        if (amounts) {
            c.s("Deposit-").op(PUSH_VAR, VARP_CUSTOM_QUANTITY).op(TOSTRING).op(JOIN_STRING, 2);
            c.s("Deposit-X").s("Deposit-All");
        } else {
            c.s("").s("").s("");
        }
        c.sload(0).sload(1).s("");
        c.op(GOSUB_WITH_PARAMS, SCRIPT_INVENTORY_ITEM);
    }

    /**
     * Script 153 instruction for instruction (cs2dis 153), plus one thing: in the deposit box grids ({@link #DEPOSIT_BOX_GRID}, {@link #DEPOSIT_BOX_GRID_OSRS}) op7 / op8
     * are the item's own "Eat"/"Drink" and "Wear"/"Wield" (SPELER-20261205-2/07, OSRS Update:Eating in the Bank: "eat food, drink potions
     * and equip items from your Inventory while the Bank or Deposit Box interfaces are open"), as {@link #sideInventory} does for the
     * bank. Every other grid gets exactly the cache's ops. Int args 0-5, int locals 6 (x gap) 7 (y gap) 8 (slot) 9 (object); string
     * args 0-8, string locals 9 / 10 (op7 / op8 of this slot).
     */
    static ClientScript inventoryGrid() {
        Asm c = new Asm();
        c.iload(0).op(CC_DELETEALL);
        c.i(0).op(POP_INT_LOCAL, 6);
        c.i(0).op(POP_INT_LOCAL, 7);
        gap(c, 2, 36, IF_GETSCROLLWIDTH, IF_GETWIDTH, 6);
        gap(c, 3, 32, IF_GETSCROLLHEIGHT, IF_GETHEIGHT, 7);
        c.i(0).op(POP_INT_LOCAL, 8);
        int top = c.mark();
        c.iload(8).iload(2).iload(3).op(MULTIPLY);
        int body = c.branch(BRANCH_LESS_THAN_OR_EQUALS);
        int end = c.branch(BRANCH);
        c.land(body);
        c.iload(0).i(Component.TYPE_GRAPHIC).iload(8).op(CC_CREATE);
        c.i(36).i(32).i(0).i(0).op(CC_IF_SETSIZE);
        c.i(36).iload(6).op(ADD).iload(8).iload(2).op(MODULO).op(MULTIPLY);
        c.iload(8).iload(2).op(DIVIDE).i(32).iload(7).op(ADD).op(MULTIPLY);
        c.i(0).i(0).op(CC_IF_SETPOSITION);

        c.sload(6).op(POP_STRING_LOCAL, 9);
        c.sload(7).op(POP_STRING_LOCAL, 10);
        c.iload(0).i(DEPOSIT_BOX_GRID);
        int isDeposit = c.branch(BRANCH_EQUALS);
        c.iload(0).i(DEPOSIT_BOX_GRID_OSRS);
        int notDeposit = c.branch(BRANCH_NOT);
        c.land(isDeposit);
        c.s("").op(POP_STRING_LOCAL, 9);
        c.s("").op(POP_STRING_LOCAL, 10);
        c.iload(1).iload(8).op(INV_GETOBJ).op(POP_INT_LOCAL, 9);
        if (inventoryItemOptions) c.iload(9).i(-1); else c.i(0).i(0); // SPELER-20261205-2/08, as in sideInventory
        int emptySlot = c.branch(BRANCH_EQUALS);
        c.iload(9).i(1).op(OC_IOP).op(POP_STRING_LOCAL, 9);
        keepIf(c, 9, "Eat", "Drink");
        c.iload(9).i(2).op(OC_IOP).op(POP_STRING_LOCAL, 10);
        keepIf(c, 10, "Wear", "Wield");
        c.land(emptySlot);
        c.land(notDeposit);

        c.iload(1).iload(8).iload(0).iload(8).iload(4).iload(5);
        c.sload(0).sload(1).sload(2).sload(3).sload(4).sload(5).sload(9).sload(10).sload(8);
        c.op(GOSUB_WITH_PARAMS, SCRIPT_INVENTORY_ITEM);
        c.iload(8).i(1).op(ADD).op(POP_INT_LOCAL, 8);
        c.jumpTo(top);
        c.land(end);
        c.op(RETURN);
        return c.build(SCRIPT_INVENTORY_GRID, 10, 11, 6, 9);
    }

    /** 153's gap between cells: (scroll size, else size, - cell * count) / (count - 1) when count > 1, into [into]. */
    private static void gap(Asm c, int countLocal, int cell, int scrollOp, int sizeOp, int into) {
        c.iload(countLocal).i(1);
        int many = c.branch(BRANCH_GREATER_THAN);
        int skip = c.branch(BRANCH);
        c.land(many);
        c.iload(0).op(scrollOp).i(0);
        int scrolls = c.branch(BRANCH_GREATER_THAN);
        int plain = c.branch(BRANCH);
        c.land(scrolls);
        c.iload(0).op(scrollOp).i(cell).iload(countLocal).op(MULTIPLY).op(SUB).iload(countLocal).i(1).op(SUB).op(DIVIDE).op(POP_INT_LOCAL, into);
        int done = c.branch(BRANCH);
        c.land(plain);
        c.iload(0).op(sizeOp).i(cell).iload(countLocal).op(MULTIPLY).op(SUB).iload(countLocal).i(1).op(SUB).op(DIVIDE).op(POP_INT_LOCAL, into);
        c.land(done);
        c.land(skip);
    }

    /** String local [local] stays only when it is [a] or [b] (COMPARE = 0), else it becomes "". */
    private static void keepIf(Asm c, int local, String a, String b) {
        c.sload(local).s(a).op(COMPARE).i(0);
        int keepA = c.branch(BRANCH_EQUALS);
        c.sload(local).s(b).op(COMPARE).i(0);
        int keepB = c.branch(BRANCH_EQUALS);
        c.s("").op(POP_STRING_LOCAL, local);
        c.land(keepA);
        c.land(keepB);
    }

    /**
     * (layer, firstChild, x, y, width, height, yMode, selected, background, font; label, op1, op2, opBase): the background
     * graphic at firstChild (the bank's button sprite, or none), the label with the ops at firstChild + 1.
     */
    static ClientScript button() {
        Asm c = new Asm();
        c.iload(0).i(Component.TYPE_GRAPHIC).iload(1).op(CC_CREATE);
        c.iload(2).iload(3).i(0).iload(6).op(CC_IF_SETPOSITION);
        c.iload(4).iload(5).i(0).i(0).op(CC_IF_SETSIZE);
        c.iload(8).i(1);
        int withBackground = c.branch(BRANCH_EQUALS);
        c.i(1).op(CC_IF_SETHIDE);
        int backgroundDone = c.branch(BRANCH);
        c.land(withBackground);
        c.i(0).op(CC_IF_SETHIDE);
        c.iload(7).i(1);
        int selectedSprite = c.branch(BRANCH_EQUALS);
        c.i(SPRITE_BUTTON).op(CC_IF_SETGRAPHIC);
        int spriteDone = c.branch(BRANCH);
        c.land(selectedSprite);
        c.i(SPRITE_BUTTON_SELECTED).op(CC_IF_SETGRAPHIC);
        c.land(spriteDone);
        c.land(backgroundDone);

        c.iload(0).i(Component.TYPE_TEXT).iload(1).i(1).op(ADD).op(CC_CREATE);
        c.iload(2).iload(3).i(0).iload(6).op(CC_IF_SETPOSITION);
        c.iload(4).iload(5).i(0).i(0).op(CC_IF_SETSIZE);
        c.iload(9).op(CC_IF_SETTEXTFONT);
        c.iload(7).i(1);
        int selectedColour = c.branch(BRANCH_EQUALS);
        c.i(ORANGE).op(CC_IF_SETCOLOUR);
        int colourDone = c.branch(BRANCH);
        c.land(selectedColour);
        c.i(WHITE).op(CC_IF_SETCOLOUR);
        c.land(colourDone);
        c.i(1).op(CC_IF_SETTEXTSHADOW);
        c.i(1).i(1).i(0).op(CC_IF_SETTEXTALIGN);
        c.sload(0).op(CC_IF_SETTEXT);
        for (int op = 1; op <= 2; op++) {
            c.sload(op).op(STRING_LENGTH).i(0);
            int set = c.branch(BRANCH_GREATER_THAN);
            int skip = c.branch(BRANCH);
            c.land(set);
            c.i(op).sload(op).op(CC_IF_SETOP);
            c.land(skip);
        }
        c.sload(3).op(CC_IF_SETOPBASE);
        c.i(SCRIPT_BUTTON_HOVER).i(HOOK_SOURCE_LAYER).i(HOOK_SOURCE_CHILD).i(HOVER_TRANSPARENCY).s("iii").op(CC_IF_SETONMOUSEOVER);
        c.i(SCRIPT_BUTTON_HOVER).i(HOOK_SOURCE_LAYER).i(HOOK_SOURCE_CHILD).i(0).s("iii").op(CC_IF_SETONMOUSELEAVE);
        c.op(RETURN);
        return c.build(SCRIPT_BUTTON, 10, 4, 10, 4);
    }

    /** (layer, label child, transparency): the hovered button's background (one child below its label), like 1357 / 1501. */
    static ClientScript hover() {
        Asm c = new Asm();
        c.iload(0).iload(1).i(1).op(SUB).op(CC_FIND);
        int found = c.branch(BRANCH_IF_TRUE);
        c.op(RETURN);
        c.land(found);
        c.iload(2).op(CC_IF_SETTTRANS);
        c.op(RETURN);
        return c.build(SCRIPT_BUTTON_HOVER, 3, 0, 3, 0);
    }

    /* ------------------------------------------- tiny assembler ------------------------------------------- */

    /** As RspsGrandExchange's, plus a backward jump for loops. */
    static final class Asm {
        private final List<Integer> opcodes = new ArrayList<>();
        private final List<Integer> ints = new ArrayList<>();
        private final List<String> strings = new ArrayList<>();

        Asm op(int opcode) {
            return op(opcode, 0);
        }

        Asm op(int opcode, int operand) {
            opcodes.add(opcode);
            ints.add(operand);
            strings.add(null);
            return this;
        }

        Asm i(int value) {
            return op(PUSH_CONSTANT_INT, value);
        }

        Asm s(String value) {
            opcodes.add(PUSH_CONSTANT_STRING);
            ints.add(0);
            strings.add(value);
            return this;
        }

        Asm iload(int local) {
            return op(PUSH_INT_LOCAL, local);
        }

        Asm sload(int local) {
            return op(PUSH_STRING_LOCAL, local);
        }

        /** The index the next op will get (a loop head for {@link #jumpTo}). */
        int mark() {
            return opcodes.size();
        }

        /** A forward branch to be {@link #land}ed. */
        int branch(int opcode) {
            op(opcode, 0);
            return opcodes.size() - 1;
        }

        /** Points the branch at [at] to the next op emitted. */
        void land(int at) {
            ints.set(at, opcodes.size() - at - 1);
        }

        /** An unconditional jump back to [target] (from {@link #mark}). */
        void jumpTo(int target) {
            int at = opcodes.size();
            op(BRANCH, target - at - 1);
        }

        ClientScript build(int id, int intVars, int stringVars, int intArgs, int stringArgs) {
            ClientScript script = new ClientScript();
            int n = opcodes.size();
            script.opcodes = new int[n];
            script.intOperands = new int[n];
            script.stringOperands = new String[n];
            for (int k = 0; k < n; k++) {
                script.opcodes[k] = opcodes.get(k);
                script.intOperands[k] = ints.get(k);
                script.stringOperands[k] = strings.get(k);
            }
            script.id = id;
            script.name = "rsps_bank_" + id;
            script.intVarCount = intVars;
            script.stringVarCount = stringVars;
            script.intArgCount = intArgs;
            script.stringArgCount = stringArgs;
            return script;
        }
    }
}
