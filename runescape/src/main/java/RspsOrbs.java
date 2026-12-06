import com.jagex.graphics.Font;
import com.jagex.graphics.Fonts;
import com.jagex.graphics.Sprite;
import com.jagex.graphics.Toolkit;
import com.jagex.game.runetek6.client.GameShell;
import com.jagex.game.runetek6.config.vartype.TimedVarDomain;
import rs2.client.event.mouse.MouseMonitor;

import java.awt.Rectangle;

/**
 * RUNELITE-PLUGINS-12/26 + 33 + 34 (nachtrun 06-12; eigenaar 06-12 'rond de minimap de orbs osrs heeft special attack orb ... die
 * wil ik ook hebben en dan de summoning orb naar rechts verplaatsen' + 'de orbs moet je ook kunnen verplaatsen met alt ... en
 * resetten enzo net zoals de hud'):
 * <ul>
 * <li>The OSRS special attack orb (OSRS cache sprites orb_frame 1071 / 1072 hovered, orb_filler 1059 empty / 1607 special / 1608
 * special activated, orb_icon 1610) on the summoning orb's old spot under the run orb: the value is varp 300 / 10, the fill rises
 * with it, the number goes green -> yellow -> red like the other orbs, a click = a click on the special attack bar ('hud spec').</li>
 * <li>The summoning orb moves to the right-hand side of the minimap.</li>
 * <li>Every orb (hitpoints, prayer, run, summoning, special) and the XP total box are placed through RspsOverlayLayout: Alt + drag
 * moves one, Alt + right-click puts it back, the spot is kept per window mode (fixed / resizable) after a relog.</li>
 * </ul>
 * The game's own orbs are moved by changing their slot component's x / y after InterfaceManager.reposition (one frame late while
 * dragging, like every overlay here).
 */
final class RspsOrbs {

    private static final int FIXED = 548;
    private static final int RESIZABLE = 746;
    /** hitpoints, prayer, run, summoning, XP total box (InterfaceDestination HP_ORB..SUMMONING_ORB, RspsXpDrops.COUNTER_*). */
    static final String[] NAMES = {"hp", "prayer", "run", "summoning", "xp"};
    private static final int[] FIXED_CHILDREN = {183, 185, 186, 188, 27};
    private static final int[] RESIZABLE_CHILDREN = {177, 178, 179, 180, 190};
    private static final int RUN = 2;
    private static final int SUMMONING = 3;

    /** The summoning orb's default spot on the right of the minimap, as a shift from its 667 spot (fixed / resizable). */
    // 667 frame: hp / prayer / run / summoning already stand in an arc on the RIGHT of the minimap (174,14 / 190,53 / 190,92 /
    // 174,127 in the 249x168 minimap corner). The spec orb takes the summoning orb's spot under run (OSRS arc); the summoning orb
    // goes to the free left side of the corner (2,80), between the XP button and the world map orb - keuze agent 06-12, eigenaar nakijken.
    static int[] summonShiftFixed = {2 - 174, 80 - 127};
    static int[] summonShiftResizable = {2 - 174, 80 - 127};

    static final int SPEC_WIDTH = 57;
    static final int SPEC_HEIGHT = 34;
    private static final int SPECIAL_VARP = 301;
    private static final int ENERGY_VARP = 300;

    /** Per slot (index into NAMES, fixed 0..4, resizable 5..9): the game's own x / y and the shift applied to it. */
    private static final int[][] base = new int[10][];
    private static final int[][] applied = new int[10][2];
    private static final String[] traced = new String[10];
    /** Where the spec orb is drawn (screen) and whether it was placed this frame. */
    private static int specX = -1;
    private static int specY = -1;
    private static long specPlacedAt;

    private RspsOrbs() {
    }

    static int resourceFrame() {
        return RspsSprites.osrs("orb-frame");
    }

    private static int index(int slot) {
        int iface = slot >>> 16;
        int child = slot & 0xFFFF;
        int[] children = iface == FIXED ? FIXED_CHILDREN : iface == RESIZABLE ? RESIZABLE_CHILDREN : null;
        if (children == null) {
            return -1;
        }
        for (int i = 0; i < children.length; i++) {
            if (children[i] == child) {
                return (iface == FIXED ? 0 : NAMES.length) + i;
            }
        }
        return -1;
    }

    private static int slot(int index) {
        return index < NAMES.length ? (FIXED << 16) | FIXED_CHILDREN[index] : (RESIZABLE << 16) | RESIZABLE_CHILDREN[index - NAMES.length];
    }

    private static String id(int index) {
        return "orb." + NAMES[index % NAMES.length] + (index < NAMES.length ? ".fixed" : ".resizable");
    }

    private static int[] defaultShift(int index) {
        if (index % NAMES.length != SUMMONING) {
            return new int[]{0, 0};
        }
        return index < NAMES.length ? summonShiftFixed : summonShiftResizable;
    }

    /** InterfaceManager.reposition: remember the game's own spot and apply the orb's shift. */
    static void reposition(Component component) {
        int i = index(component.slot);
        if (i < 0) {
            return;
        }
        base[i] = new int[]{component.x, component.y};
        component.x += applied[i][0];
        component.y += applied[i][1];
    }

    private static Rectangle bounds(Component c) {
        if (c == null || c.rectangle < 0 || c.rectangle >= InterfaceManager.rectangles.length || TimeUtilsNow.stale(c)) {
            return null;
        }
        Rectangle r = InterfaceManager.rectangles[c.rectangle];
        return r == null || r.width <= 0 || r.height <= 0 ? null : r;
    }

    /** Once per client loop (next to RspsOverlayLayout.tick): place every orb that was drawn and move its slot when it changed. */
    static void tick() {
        int mode = InterfaceManager.topLevelInterface;
        int canvasW = GameShell.canvasWid;
        int canvasH = GameShell.canvasHei;
        int from = mode == FIXED ? 0 : mode == RESIZABLE ? NAMES.length : -1;
        if (from < 0 || canvasW <= 0) {
            return;
        }
        int[] specDefault = null;
        for (int i = from; i < from + NAMES.length; i++) {
            Component c = InterfaceList.getComponent(slot(i), -1);
            Rectangle r = bounds(c);
            if (r == null || base[i] == null) {
                continue;
            }
            // The game's own spot on screen = where it is now minus the shift applied.
            String seen = r.x + "," + r.y + " " + r.width + "x" + r.height + " base=" + base[i][0] + "," + base[i][1] + " type=" + c.type;
            if (!seen.equals(traced[i])) {
                traced[i] = seen;
                AvTrace.log("orbs " + id(i) + " at " + seen);
            }
            // The orb's rectangle is its parent layer's (the minimap corner, 516,0 249x168 in fixed): the orb itself sits at its
            // own x / y inside it, and is clipped to it - so an orb is moved inside that corner.
            int gameX = r.x + base[i][0];
            int gameY = r.y + base[i][1];
            int w = Math.min(c.width, r.width);
            int h = Math.min(c.height, r.height);
            if (i % NAMES.length == SUMMONING) {
                specDefault = new int[]{gameX, gameY, r.x, r.y, r.width, r.height};
            }
            int[] shift = defaultShift(i);
            int[] at = RspsOverlayLayout.place(id(i), gameX + shift[0], gameY + shift[1], w, h, r.x, r.y, r.width, r.height);
            int dx = at[0] - gameX;
            int dy = at[1] - gameY;
            if (dx != applied[i][0] || dy != applied[i][1]) {
                applied[i][0] = dx;
                applied[i][1] = dy;
                c.x = base[i][0] + dx;
                c.y = base[i][1] + dy;
                InterfaceManager.redrawWithin(r.x, r.y, r.width, r.height);
                Component.redrawAll = true;
            }
        }
        if (specDefault != null) {
            int[] at = RspsOverlayLayout.place("orb.spec" + (from == 0 ? ".fixed" : ".resizable"), specDefault[0], specDefault[1], SPEC_WIDTH, SPEC_HEIGHT, specDefault[2], specDefault[3], specDefault[4], specDefault[5]);
            if (at[0] != specX || at[1] != specY) {
                if (specX >= 0) {
                    InterfaceManager.redrawWithin(specX, specY, SPEC_WIDTH, SPEC_HEIGHT);
                }
                Component.redrawAll = true;
            }
            specX = at[0];
            specY = at[1];
            specPlacedAt = System.currentTimeMillis();
            InterfaceManager.redrawWithin(specX, specY, SPEC_WIDTH, SPEC_HEIGHT);
        } else {
            specX = -1;
        }
    }


    private static boolean specShown() {
        return specX >= 0 && System.currentTimeMillis() - specPlacedAt < 500L;
    }

    private static int varp(int id) {
        try {
            return TimedVarDomain.instance == null ? -1 : TimedVarDomain.instance.getVarValueInt(id);
        } catch (RuntimeException unknown) {
            return -1;
        }
    }

    /** The orbs' number colour: green at 100%, yellow at 50%, red at 0% (OSRS orb text). */
    static int textColour(int percent) {
        int p = Math.max(0, Math.min(100, percent));
        int red = p >= 50 ? (int) ((100 - p) * 255 / 50.0) : 255;
        int green = p >= 50 ? 255 : (int) (p * 255 / 50.0);
        return 0xFF000000 | (red << 16) | (green << 8);
    }

    private static boolean hovered() {
        if (MouseMonitor.instance == null || !specShown()) {
            return false;
        }
        int mx = MouseMonitor.instance.getRecordedX();
        int my = MouseMonitor.instance.getRecordedY();
        return mx >= specX + 27 && mx < specX + 53 && my >= specY + 4 && my < specY + 30;
    }

    /** InterfaceManager.draw: the run orb's slot is drawn - the spec orb comes with it (same layer, same visibility). */
    static void drawn(Component child) {
        int i = index(child.slot);
        if (i >= 0) {
            RspsOverlayLayout.decorate(id(i));
        }
        if (i < 0 || i % NAMES.length != RUN || !specShown() || Toolkit.active == null) {
            return;
        }
        int[] clip = new int[4];
        Toolkit.active.K(clip);
        try {
            Toolkit.active.KA(0, 0, GameShell.canvasWid, GameShell.canvasHei);
            drawSpec(specX, specY);
            RspsOverlayLayout.decorate("orb.spec" + (i < NAMES.length ? ".fixed" : ".resizable"));
        } finally {
            Toolkit.active.KA(clip[0], clip[1], clip[2], clip[3]);
        }
    }

    static void drawSpec(int x, int y) {
        int energy = varp(ENERGY_VARP);
        int percent = energy < 0 ? 0 : Math.min(100, energy / 10);
        boolean on = varp(SPECIAL_VARP) == 1;
        Sprite frame = RspsSprites.sprite(RspsSprites.osrs(hovered() ? "orb-frame-hover" : "orb-frame"));
        Sprite empty = RspsSprites.sprite(RspsSprites.osrs("orb-empty"));
        Sprite fill = RspsSprites.sprite(RspsSprites.osrs(on ? "orb-spec-on" : "orb-spec"));
        Sprite icon = RspsSprites.sprite(RspsSprites.osrs("orb-spec-icon"));
        if (frame == null || empty == null || fill == null) {
            return;
        }
        frame.render(x, y);
        int ox = x + 27;
        int oy = y + 4;
        empty.render(ox, oy);
        int filled = (26 * percent + 99) / 100;
        if (filled > 0) {
            int[] clip = new int[4];
            Toolkit.active.K(clip);
            Toolkit.active.T(ox, oy + 26 - filled, ox + 26, oy + 26);
            fill.render(ox, oy);
            Toolkit.active.KA(clip[0], clip[1], clip[2], clip[3]);
        }
        if (icon != null) {
            icon.render(ox + 5, oy + 5);
        }
        Font font = Fonts.p11 != null ? Fonts.p11 : RspsHud.font();
        if (font != null) {
            String text = Integer.toString(percent);
            int tx = x + 15 - font.metrics.stringWidth(text) / 2;
            font.render(text, tx + 1, y + 27, 0, 0xFF000000);
            font.render(text, tx, y + 26, 0, textColour(percent));
        }
    }

    /** RspsOverlayLayout.mousePress (no Alt): a left click on the spec orb = a click on the special attack bar. */
    static boolean click(int x, int y, boolean left) {
        if (!left || !specShown() || x < specX + 27 || x >= specX + 53 || y < specY + 4 || y >= specY + 30) {
            return false;
        }
        RspsHud.command("hud spec");
        return true;
    }

    /** For tests: the slot of an orb index. */
    static int slotForTest(int index) {
        return slot(index);
    }

    /** Component freshness: a slot not laid out this second is not on screen (another gameframe, a cutscene). */
    private static final class TimeUtilsNow {
        static boolean stale(Component c) {
            return com.jagex.core.util.TimeUtils.clock - c.lastUpdate > 1000L;
        }
    }
}
