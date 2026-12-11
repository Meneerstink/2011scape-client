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

    /*
     * RUNELITE-PLUGINS-12/42 (eigenaar 06-12 03:5x, two OSRS pictures: 'alles links in de boog net als osrs ook summoning maar wel
     * zelfde indeling als osrs'): the OSRS layout - compass top left on the rim with the XP button left of it, the orbs in an arc
     * along the LEFT of the minimap (hp, prayer, run, special, summoning last), the number box LEFT of each orb, the world map orb
     * bottom right. OSRS (cache 2686, interface 160 inside 548:25 at 516,4): XP 0,21 / hp 0,41 / prayer 0,75 / run 10,107 /
     * spec 32,132, minimap 548:22 at 570,9 (centre 126,84 in the corner). A fifth orb does not fit OSRS's spacing in the 168 px
     * corner, so the arc is a little tighter (28 px steps: an orb's visible part is 27 px of its 34 px frame) - keuze agent 06-12,
     * eigenaar nakijken. Spots are inside the minimap corner (fixed 516,0 249x168; resizable 239x186), per NAMES index.
     */
    /*
     * RUNELITE-PLUGINS-12/50 (eigenaar 06-12 'CIJFERS VALLEN BUITEN DE ORB SOMMIGE DINGEN OVERLAPPEN ELKAAR'): 27 px steps for hp /
     * prayer / run, the special attack orb in the frame's empty round socket (the 667 world map orb's hole, 31..64 x 119..153
     * since the frame moved MAP_SHIFT right) and summoning along the bottom of the ring, clear of the spec orb.
     */
    static final int[][] FIXED_SPOTS = {{0, 27}, {0, 54}, {0, 81}, {64, 134}};
    static final int[] FIXED_SPEC = {7, 119};
    /** Rows of the frame's left strip that hold the empty world-map-orb socket, refilled from a plain band of the same strip. */
    private static final int STRIP_HOLE_Y = 113;
    private static final int STRIP_HOLE_H = 44;
    private static final int STRIP_PLAIN_Y = 50;
    static final int[][] RESIZABLE_SPOTS = {{11, 32}, {8, 62}, {16, 92}, {52, 146}};
    static final int[] RESIZABLE_SPEC = {30, 120};
    /** Fixed 548 children moved with the OSRS layout: minimap +15 (OSRS centre), compass + XP button top left, world map orb bottom right. */
    // The frame picture 548:179 (sprite 12) is drawn OVER the minimap and the compass with holes at their spots, so it moves with
    // them; the strip it leaves on the left is filled with the frame's own left edge (drawn()).
    static final int MAP_SHIFT = 20;
    private static final int FIXED_FRAME = 179;
    private static final int FIXED_TOP_STRIP = 175;
    private static final int FIXED_BOTTOM_STRIP = 181;
    private static final int[][] FIXED_MOVES = {
        {176, MAP_SHIFT, 0},      // minimap (152x152 at 35,9) - centre 131,85 (OSRS 126,84)
        {FIXED_FRAME, MAP_SHIFT, 0},
        // MINIMAP-OVERLAP-FIXED (11-12): the frame picture (249x157 at 0,4) is closed by two strips that hold the ring's top and
        // its round bottom: 175 (249x4 at 0,0) and 181 (249x7 at 0,161). Left behind, the ring ended in a straight line just above
        // the tab stones and its bottom arc sat 20 px to the left (owner: 'inventory overlapt de onderkant van de minimap').
        {FIXED_TOP_STRIP, MAP_SHIFT, 0},
        {FIXED_BOTTOM_STRIP, MAP_SHIFT, 0},
        {177, MAP_SHIFT, 0},      // compass (11,8) -> 31,8, top left on the rim as OSRS
        {178, MAP_SHIFT, 0},      // compass click layer
        {190, 0, -46},            // XP button layer (0,46) -> 0,0, left of the compass
        {180, 190, 2},            // world map orb (10,124) -> 200,126, bottom right on the rim
    };
    /** The 667 orb windows (hitpoints, prayer, run, summoning): 57x34, orb left + number right; OSRS has the number on the left. */
    private static final int ORB_FRAME_SPRITE = 1206;
    private static final int ORB_WIDTH = 57;

    static final int SPEC_WIDTH = 57;
    static final int SPEC_HEIGHT = 34;
    private static final int SPECIAL_VARP = 301;
    private static final int ENERGY_VARP = 300;

    /** Per slot (index into NAMES, fixed 0..4, resizable 5..9): the game's own x / y and the shift applied to it. */
    private static final int[][] base = new int[10][];
    private static final int[][] applied = new int[10][2];
    private static final String[] traced = new String[10];
    /** Per slot: where the orb was placed this frame (x, y, w, h) and its minimap corner (x, y, w, h) - RUNELITE-PLUGINS-12/39. */
    private static final int[][] placed = new int[10][];
    private static final java.util.Set<String> partsTraced = new java.util.HashSet<String>();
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

    /** The orb's default spot (screen) in the OSRS arc; the XP total box keeps the game's own spot. */
    static int[] defaultSpot(int index, int gameX, int gameY, int parentX, int parentY) {
        int n = index % NAMES.length;
        if (n > SUMMONING) {
            return new int[]{gameX, gameY};
        }
        int[] spot = (index < NAMES.length ? FIXED_SPOTS : RESIZABLE_SPOTS)[n];
        return new int[]{parentX + spot[0], parentY + spot[1]};
    }

    /**
     * RUNELITE-PLUGINS-12/39: true for an orb slot of the active gameframe - InterfaceManager clips it (drawing and clicks) to the
     * canvas instead of the minimap corner, so an orb Alt-dragged anywhere on the screen stays visible and clickable.
     */
    static boolean free(Component c) {
        int i = index(c.slot);
        return i >= 0 && (i < NAMES.length) == (InterfaceManager.topLevelInterface == FIXED);
    }

    /** True when slot [i] was placed (partly) outside its minimap corner. */
    static boolean outsideCorner(int[] p) {
        return p != null && (p[0] < p[4] || p[1] < p[5] || p[0] + p[2] > p[4] + p[6] || p[1] + p[3] > p[5] + p[7]);
    }

    /**
     * MINIMAP-OVERLAP-FIXED (eigenaar 11-12 'overlapt me inventory met de minimap ... en de summoning orb'; summoning orb Alt-dragged
     * to 542,154, half under the tab stones that start at y 168): 548 draws the minimap corner before the tab stones and the
     * inventory, so an orb dragged over them was painted over. While a fixed-mode orb (or the spec orb) stands outside its corner,
     * InterfaceManager.draw draws the child of {@code children} that holds that orb (the orb's own 548 slot or one of the layers
     * above it) after its siblings. The minimap corner never reaches the side panel, so only the dragged orb changes; with every orb
     * at home this is -1 and the game's own order stays.
     *
     * @return the index in {@code children} to draw last, or -1
     */
    static int drawLast(Component[] children, int parent) {
        if (InterfaceManager.topLevelInterface != FIXED || children.length == 0) {
            return -1;
        }
        int orb = fixedOrbOutside();
        if (orb < 0) {
            return -1;
        }
        int orbSlot = slot(orb);
        for (int i = 0; i < children.length; i++) {
            Component child = children[i];
            if (child != null && child.layer == parent && (child.slot >>> 16) == FIXED && holds(child.slot, orbSlot)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * The fixed-mode orb (index into NAMES) placed (partly) outside its minimap corner, or -1. The spec orb is drawn with the run orb
     * ({@link #drawn}), so a spec orb outside the corner answers RUN.
     */
    static int fixedOrbOutside() {
        int[] corner = null;
        for (int i = 0; i < NAMES.length; i++) {
            int[] p = placed[i];
            if (p == null) {
                continue;
            }
            corner = p;
            if (outsideCorner(p)) {
                return i;
            }
        }
        if (corner != null && specX >= 0
            && outsideCorner(new int[]{specX, specY, SPEC_WIDTH, SPEC_HEIGHT, corner[4], corner[5], corner[6], corner[7]})) {
            return RUN;
        }
        return -1;
    }

    /** True when {@code slot} is {@code orbSlot} or one of the layers above it. */
    static boolean holds(int slot, int orbSlot) {
        int s = orbSlot;
        for (int depth = 0; depth < 32 && s != -1; depth++) {
            if (s == slot) {
                return true;
            }
            Component c = InterfaceList.getComponent(s, -1);
            if (c == null) {
                return false;
            }
            s = c.layer;
        }
        return false;
    }

    /** InterfaceManager.reposition: remember the game's own spot and apply the orb's shift. */
    static void reposition(Component component) {
        int iface = component.slot >>> 16;
        if (InterfaceManager.topLevelInterface == FIXED) {
            if (iface == FIXED && component.layer == ((FIXED << 16) | 66)) {
                int child = component.slot & 0xFFFF;
                for (int[] move : FIXED_MOVES) {
                    if (move[0] == child) {
                        component.x += move[1];
                        component.y += move[2];
                    }
                }
            } else if (iface >= 747 && iface <= 750) {
                mirror(component, iface);
            }
        }
        // RUNELITE-PLUGINS-12/50: the frame component is shared by both window modes. Fixed mode flips 1206 (number box left); the
        // flag stayed on after a switch to resizable, where the game already uses 1207 (box left), so the box went under the orb
        // and the number sat outside it. Resizable mode never flips.
        if (iface >= 747 && iface <= 750 && InterfaceManager.topLevelInterface != FIXED
            && (component.graphic == ORB_FRAME_SPRITE || component.graphic == ORB_FRAME_SPRITE + 1)) {
            component.horizontalFlip = false;
        }
        if (AvTrace.ENABLED && iface >= 747 && iface <= 750) {
            String seen = "orbpart " + (InterfaceManager.topLevelInterface == FIXED ? "fixed " : "resizable ") + iface + ":" + (component.slot & 0xFFFF)
                + " layer=" + (component.layer & 0xFFFF) + " at " + component.x + "," + component.y + " " + component.width + "x" + component.height
                + " type=" + component.type + " gfx=" + component.graphic + " flip=" + component.horizontalFlip + " hidden=" + component.hidden;
            if (partsTraced.add(seen)) {
                AvTrace.log(seen);
            }
        }
        int i = index(component.slot);
        if (i < 0) {
            return;
        }
        base[i] = new int[]{component.x, component.y};
        component.x += applied[i][0];
        component.y += applied[i][1];
    }

    /**
     * Fixed mode: an orb window's own parts (frame, orb, icon, number) are mirrored inside its 57 px so the number box is LEFT of
     * the orb, as in OSRS (resizable mode's 667 scripts already lay them out that way). Runs on every layout pass after the game
     * set x from its own value, so it never mirrors twice.
     */
    private static void mirror(Component component, int iface) {
        if (component.layer != (iface << 16) || component.width <= 0 || component.width > ORB_WIDTH) {
            return;
        }
        component.x = ORB_WIDTH - component.x - component.width;
        // RUNELITE-PLUGINS-12/50: a horizontalFlip on 1206 never showed (the box stayed under the orb, the number in the empty
        // ring); 1207 is the same frame with the box on the left, the one resizable mode uses.
        if (component.graphic == ORB_FRAME_SPRITE) {
            component.graphic = ORB_FRAME_SPRITE + 1;
            component.horizontalFlip = false;
        }
    }

    /**
     * Component.sprite: an orb window's frame is always 1207 (number box left, as OSRS). The game sets 1206 again from its own
     * scripts (hitpoints / prayer refresh it every update, RUNELITE-PLUGINS-12/50), so it is swapped where it is drawn.
     */
    static void frameSprite(Component component) {
        int iface = component.slot >>> 16;
        if (component.graphic == ORB_FRAME_SPRITE && iface >= 747 && iface <= 750) {
            component.graphic = ORB_FRAME_SPRITE + 1;
            component.horizontalFlip = false;
        }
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
                int[] spec = from == 0 ? FIXED_SPEC : RESIZABLE_SPEC;
                specDefault = new int[]{r.x + spec[0], r.y + spec[1], r.x, r.y, r.width, r.height};
            }
            int[] spot = defaultSpot(i, gameX, gameY, r.x, r.y);
            // RUNELITE-PLUGINS-12/39 (eigenaar 06-12 'net zoals de hud'): the whole canvas, not only the minimap corner.
            int[] at = RspsOverlayLayout.place(id(i), spot[0], spot[1], w, h, 0, 0, canvasW, canvasH);
            placed[i] = new int[]{at[0], at[1], w, h, r.x, r.y, r.width, r.height};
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
            int[] at = RspsOverlayLayout.place("orb.spec" + (from == 0 ? ".fixed" : ".resizable"), specDefault[0], specDefault[1], SPEC_WIDTH, SPEC_HEIGHT, 0, 0, canvasW, canvasH);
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
        if (InterfaceManager.topLevelInterface == FIXED && (child.slot >>> 16) == FIXED) {
            int part = child.slot & 0xFFFF;
            if (part == FIXED_FRAME || part == FIXED_TOP_STRIP || part == FIXED_BOTTOM_STRIP) {
                fillFrameStrip(child, part == FIXED_FRAME);
            }
        }
        int i = index(child.slot);
        if (i >= 0) {
            RspsOverlayLayout.decorate(id(i));
            int[] p = placed[i];
            // Software renderer: only dirty rectangles reach the screen - an orb outside the corner flips its own spot.
            if (outsideCorner(p)) {
                InterfaceManager.flipDirtyRectWithin(p[0], p[1], p[2], p[3]);
            }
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

    /** The minimap frame moved MAP_SHIFT px right: its own left MAP_SHIFT px drawn once more where it used to start. */
    private static void fillFrameStrip(Component frame, boolean socket) {
        Rectangle r = bounds(frame);
        Sprite sprite = frame.graphic >= 0 ? RspsSprites.sprite(frame.graphic) : null;
        if (r == null || sprite == null || Toolkit.active == null) {
            return;
        }
        int x = r.x + frame.x - MAP_SHIFT;
        int y = r.y + frame.y;
        int[] clip = new int[4];
        Toolkit.active.K(clip);
        try {
            Toolkit.active.T(x, y, x + MAP_SHIFT, y + frame.height);
            sprite.render(x, y);
            if (!socket) {
                return;
            }
            // The strip repeats the frame's left MAP_SHIFT px, which cut through the old world map orb socket: without this the
            // socket's left part showed as a black blob under the spec orb (RUNELITE-PLUGINS-12/50).
            Toolkit.active.KA(clip[0], clip[1], clip[2], clip[3]);
            Toolkit.active.T(x, y + STRIP_HOLE_Y, x + MAP_SHIFT, y + STRIP_HOLE_Y + STRIP_HOLE_H);
            sprite.render(x, y + STRIP_HOLE_Y - STRIP_PLAIN_Y);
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
