import com.jagex.StretchedMode;
import com.jagex.game.runetek6.client.GameShell;

import java.awt.Canvas;

/**
 * N187 (owner 2026-12-11 KLIK 'Precies OSRS'): our Stretched Mode layout against the owner's OWN measurement in OSRS / RuneLite
 * (work/stretched-osrs-meet/ronde2, measured with work/claude-scripts/probes/osrs_stretched_rand.py). RuneLite 1920x1080
 * maximised with the config panel open = a game canvas of 1647x1009; a restored window = a 765x503 canvas. Every row below is a
 * photo: the game's real size, the size it is drawn at and where (left, top) inside the canvas.
 * No display, server or GL context needed.
 */
public final class OsrsStretchedMeasurementTest {
    private static int assertions;

    public static void main(String[] args) {
        GameShell.canvas = new Canvas();
        StretchedMode.toolkitChanged(true);

        // photo                     fixed  aspect integer perf  scale  real        drawn        at
        meet("02-fixed-stretch",      true,  false, false, false, 50,  765, 503,  1647, 1009,   0, 0);
        meet("03-fixed-aspect",       true,  true,  false, false, 50,  765, 503,  1534, 1009,  56, 0);
        meet("04-fixed-aspect-int",   true,  true,  true,  false, 50,  765, 503,  1530, 1006,  58, 0);
        meet("05-fixed-integer",      true,  false, true,  false, 50,  765, 503,  1530, 1006,  58, 0);
        meet("06-fixed-performance",  true,  false, false, true,  50,  765, 503,  1647, 1009,   0, 0);
        meet("09-resizable-50",       false, false, false, false, 50, 1098, 672,  1647, 1009,   0, 0);
        meet("10-resizable-0",        false, false, false, false, 0,  1647, 1009, 1647, 1009,   0, 0);
        meet("11-resizable-100",      false, false, false, false, 100, 823, 504,  1647, 1009,   0, 0);
        meet("12-resizable-200",      false, false, false, false, 200, 821, 503,  1647, 1009,   0, 0);
        meet("13-resizable-50-aspect", false, true, false, false, 50, 1098, 672,  1647, 1008,   0, 0);
        meet("14-resizable-50-int",   false, false, true,  false, 50, 1098, 672,  1098, 672,  274, 0);
        meet("15-modern-50",          false, false, false, false, 50, 1098, 672,  1647, 1009,   0, 0);

        // OSRS: the slider does nothing in fixed - every value fills the window the same way.
        for (int percent : new int[] {0, 1, 25, 50, 100, 200, 999}) {
            meet("fixed slider " + percent + "%", true, false, false, false, percent, 765, 503, 1647, 1009, 0, 0);
            meet("fixed aspect slider " + percent + "%", true, true, false, false, percent, 765, 503, 1534, 1009, 56, 0);
        }

        // Restored window (07/08/16/17): RuneLite keeps the 765x503 game size, so the canvas is 765x503 and nothing is stretched.
        for (boolean fixed : new boolean[] {true, false}) {
            for (boolean aspect : new boolean[] {false, true}) {
                StretchedMode.configure(true, aspect, false, false, 50);
                window(765, 503, 765, 503);
                StretchedMode.layout(fixed);
                check(GameShell.canvasWid == 765 && GameShell.canvasHei == 503, "765x503 window " + (fixed ? "fixed" : "resizable") + " aspect=" + aspect + ": real 765x503");
                check(!StretchedMode.active(), "765x503 window " + (fixed ? "fixed" : "resizable") + " aspect=" + aspect + ": drawn 1:1");
            }
        }

        // Every window (the player's own screen): the drawn game is centred horizontally and sits at the top, never outside.
        for (int w = 765; w <= 3840; w += 37) {
            for (int h = 503; h <= 2160; h += 41) {
                for (int mode = 0; mode < 8; mode++) {
                    boolean fixed = (mode & 1) != 0, aspect = (mode & 2) != 0, integer = (mode & 4) != 0;
                    StretchedMode.configure(true, aspect, false, integer, 50);
                    window(w, h, fixed ? 765 : w, fixed ? 503 : h);
                    StretchedMode.layout(fixed);
                    int dw = StretchedMode.stretchedWidth(), dh = StretchedMode.stretchedHeight();
                    String at = w + "x" + h + " fixed=" + fixed + " aspect=" + aspect + " integer=" + integer;
                    check(dw <= w && dh <= h, at + ": inside the window");
                    check(GameShell.topMargin == 0, at + ": at the top");
                    check(GameShell.leftMargin == (w - dw) / 2, at + ": centred horizontally");
                    if (fixed && !aspect && !integer) {
                        check(dw == w && dh == h, at + ": fixed fills the window");
                    }
                }
            }
        }

        StretchedMode.configure(false, false, false, false, 50);
        System.out.println("OsrsStretchedMeasurementTest: " + assertions + " assertions passed");
    }

    private static void meet(String photo, boolean fixed, boolean aspect, boolean integer, boolean fast, int percent,
                             int realW, int realH, int drawnW, int drawnH, int x, int y) {
        StretchedMode.configure(true, aspect, fast, integer, percent);
        window(1647, 1009, fixed ? 765 : 1647, fixed ? 503 : 1009);
        StretchedMode.layout(fixed);
        String got = "real " + GameShell.canvasWid + "x" + GameShell.canvasHei + " drawn " + StretchedMode.stretchedWidth() + "x"
            + StretchedMode.stretchedHeight() + " at " + GameShell.leftMargin + "," + GameShell.topMargin;
        String want = "real " + realW + "x" + realH + " drawn " + drawnW + "x" + drawnH + " at " + x + "," + y;
        check(got.equals(want), photo + ": OSRS " + want + " - ours " + got);
        check(StretchedMode.fast() == fast, photo + ": Increased performance");
    }

    private static void window(int frameWidth, int frameHeight, int gameWidth, int gameHeight) {
        GameShell.frameWid = frameWidth;
        GameShell.frameHei = frameHeight;
        GameShell.canvasWid = gameWidth;
        GameShell.canvasHei = gameHeight;
        GameShell.leftMargin = 0;
        GameShell.topMargin = 0;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        assertions++;
    }
}
