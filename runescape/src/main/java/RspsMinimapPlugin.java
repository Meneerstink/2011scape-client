import com.jagex.graphics.Sprite;
import com.jagex.graphics.Toolkit;

/**
 * RuneLite's Minimap plugin next to its zoom ({@link RspsMinimapZoom}), RUNELITE-GELIJK-1212/03: "Hide minimap" (resizable only) and
 * the seven "Minimap dot colors" (MinimapPlugin / MinimapDot, runelite 1.13.10, BSD-2). A colour the player never picked keeps the
 * game's own dot (RuneLite's Color items have no default: "Pick a color").
 */
final class RspsMinimapPlugin {

    static final String PLUGIN = "minimap";

    /** RuneLite's MapDot ids are OSRS's sprites; here the 667 "mapdots" group index -> the config item. 6 (moderator dot) has none. */
    static final String[] DOT_KEYS = {"item", "npc", "player", "friend", "team", "clan", null, "clanchat"};

    /**
     * Resizable mode, RuneLite's MAP_MINIMAP and ORBS: the corner (13: minimap, ring, compass and orbs) and the XP button left of it
     * (227; the XP total beside it is OSRS's separate XP drops window and stays).
     */
    private static final int RESIZABLE = 746;
    private static final int[] RESIZABLE_PARTS = {13, 227};

    private static final int DOT_WIDTH = 4;
    private static final int DOT_HEIGHT = 5;

    private static final Sprite[] sprites = new Sprite[DOT_KEYS.length];
    private static final int[] spriteColours = new int[DOT_KEYS.length];
    private static Toolkit spritesFor;

    /** Whether a part is hidden by this plugin (the game may hide it too; only our own hide is undone). */
    private static final boolean[] hiddenHere = new boolean[RESIZABLE_PARTS.length];

    private RspsMinimapPlugin() {
    }

    /** "Hide minimap": do not show the minimap on screen (resizable only). */
    static boolean hide(int topLevel) {
        return topLevel == RESIZABLE && RspsHudConfig.enabled(PLUGIN) && RspsHudConfig.bool(PLUGIN + ".hideMinimap");
    }

    /** Every client cycle: a window mode switch or relog builds the interface again, so the state is applied, not set once. */
    static void tick() {
        int top = InterfaceManager.topLevelInterface;
        boolean hide = hide(top);
        for (int i = 0; i < RESIZABLE_PARTS.length; i++) {
            if (!hide && !hiddenHere[i]) {
                continue;
            }
            Component part = top == RESIZABLE ? InterfaceList.getComponent((RESIZABLE << 16) | RESIZABLE_PARTS[i], -1) : null;
            if (part == null) {
                hiddenHere[i] = false;
            } else if (hide != part.hidden) {
                part.hidden = hide;
                hiddenHere[i] = hide;
                InterfaceManager.redraw(part);
                Component.redrawAll = true;
            } else if (!hide) {
                hiddenHere[i] = false;
            }
        }
    }

    /** The picked colour (rgb) of [dot], or -1 for the game's own dot. */
    static int dotColour(int dot) {
        if (dot < 0 || dot >= DOT_KEYS.length || DOT_KEYS[dot] == null || !RspsHudConfig.enabled(PLUGIN)) {
            return -1;
        }
        int argb = RspsHudConfig.colour(PLUGIN + "." + DOT_KEYS[dot]);
        return (argb >>> 24) == 0 ? -1 : argb & 0xFFFFFF;
    }

    /** Minimap.draw: the dot to draw for the 667 sprite [dot]. */
    static Sprite dot(Toolkit toolkit, int dot) {
        int rgb = dotColour(dot);
        if (rgb == -1) {
            return Sprites.mapdots[dot];
        }
        if (spritesFor != toolkit) {
            spritesFor = toolkit;
            java.util.Arrays.fill(sprites, null);
        }
        if (sprites[dot] == null || spriteColours[dot] != rgb) {
            sprites[dot] = toolkit.createSprite(DOT_WIDTH, DOT_WIDTH, DOT_HEIGHT, pixels(rgb));
            spriteColours[dot] = rgb;
        }
        return sprites[dot];
    }

    /** MinimapDot.createPixels: a 4x5 dot with a black lower edge (OSRS colour 0 = see-through, 1 = black). */
    static int[] pixels(int rgb) {
        int c = 0xFF000000 | rgb;
        int s = 0xFF000001;
        return new int[]{
            0, c, c, 0,
            c, c, c, c,
            c, c, c, c,
            s, c, c, s,
            0, s, s, 0,
        };
    }
}
