import com.jagex.InterfaceScale;
import com.jagex.StretchedMode;
import com.jagex.game.runetek6.client.GameShell;

import java.awt.Canvas;

/** Interface scaling keeps the GL canvas full size while changing resize layout and pointer coordinates. */
public final class InterfaceScalingRegressionTest {
    public static void main(String[] args) {
        GameShell.canvas = new Canvas();
        StretchedMode.glToolkit(true);
        StretchedMode.toolkitChanged(true);
        StretchedMode.configure(false, false, false, false, 50);

        window(1874, 989, false);
        check(GameShell.canvasWid == 1874 && GameShell.canvasHei == 989, "default layout");
        check(StretchedMode.mouseX(935) == 935, "default pointer");

        System.setProperty("rsps.interfaceScale", "150");
        window(1874, 989, false);
        check(GameShell.canvasWid == 1249 && GameShell.canvasHei == 659, "150% logical layout");
        check(StretchedMode.canvasWidth() == 1874 && StretchedMode.canvasHeight() == 989, "native canvas");
        check(StretchedMode.renderSize(GameShell.canvas).equals(GameShell.canvas.getSize()), "native GL target");
        check(StretchedMode.frameWidth() == 1874 && StretchedMode.frameHeight() == 989, "native frame capture");
        check(StretchedMode.mouseX(1873) == 1248 && StretchedMode.mouseY(988) == 658, "last pointer pixel");
        check(StretchedMode.mouseX(-1) == -1 && StretchedMode.mouseX(1874) == 1249, "outside canvas");
        InterfaceScale scale = StretchedMode.interfaceScale();
        for (int x = 1; x < scale.logicalWidth; x++) {
            int edge = scale.physicalX(x);
            check(StretchedMode.mouseX(edge - 1) == x - 1 && StretchedMode.mouseX(edge) == x, "horizontal clip edge " + x);
        }
        for (int y = 1; y < scale.logicalHeight; y++) {
            int edge = scale.physicalY(y);
            check(StretchedMode.mouseY(edge - 1) == y - 1 && StretchedMode.mouseY(edge) == y, "vertical clip edge " + y);
        }
        StretchedMode.glSamples(4);
        check(StretchedMode.renderSize(GameShell.canvas).equals(GameShell.canvas.getSize()), "native multisample target");
        StretchedMode.glSamples(0);

        StretchedMode.configure(true, true, false, true, 50);
        window(1874, 989, false);
        check(!StretchedMode.active(), "no whole-frame stretch");
        check(GameShell.canvasWid == 1249 && GameShell.canvasHei == 659, "UI scale takes precedence");

        // 100% = off: the whole-frame Stretched Mode the player switched on works again (the setting's default is 100 for everyone).
        System.setProperty("rsps.interfaceScale", "100");
        window(1874, 989, false);
        // (Integer scaling on: Stretched Mode's 1249x659 layout is shown 1:1, so active() stays false - its layout is the proof.)
        check(StretchedMode.interfaceScale() == null && GameShell.canvasWid == 1249 && GameShell.canvasHei == 659,
            "100% is off, Stretched Mode lays the game out again");
        StretchedMode.configure(false, false, false, false, 50);
        window(1874, 989, false);
        check(!StretchedMode.active() && GameShell.canvasWid == 1874 && GameShell.canvasHei == 989, "100% identity");
        System.clearProperty("rsps.interfaceScale");

        // The player's setting (RspsHudConfig stretchedmode.interfaceScaling) without the test switch.
        check(StretchedMode.configure(false, false, false, false, 50, 150), "a new Interface scaling is a change");
        window(1874, 989, false);
        check(GameShell.canvasWid == 1249 && GameShell.canvasHei == 659 && StretchedMode.interfaceScale() != null, "setting 150%");
        check(!StretchedMode.configure(false, false, false, false, 50), "the five-value configure keeps the Interface scaling");
        window(1874, 989, false);
        check(GameShell.canvasWid == 1249, "setting kept");
        StretchedMode.configure(false, false, false, false, 50, 999);
        window(1874, 989, false);
        check(GameShell.canvasWid == 953 && GameShell.canvasHei == 503, "setting capped at 400% then by the usable layout");
        StretchedMode.configure(false, false, false, false, 50, 100);
        window(1874, 989, false);
        check(StretchedMode.interfaceScale() == null && GameShell.canvasWid == 1874, "setting back to 100% = off");

        System.setProperty("rsps.interfaceScale", "200");
        window(944, 581, false);
        check(GameShell.canvasWid == 817 && GameShell.canvasHei == 503, "clamp to usable layout after resize");
        window(1874, 989, false);
        check(GameShell.canvasWid == 953 && GameShell.canvasHei == 503, "requested scale restored in larger window");

        StretchedMode.configure(true, false, false, false, 50);
        window(1874, 989, true);
        check(StretchedMode.active() && StretchedMode.interfaceScale() == null, "fixed keeps its whole-frame stretch");
        check(GameShell.canvasWid == 765 && GameShell.canvasHei == 503, "fixed layout");

        System.clearProperty("rsps.interfaceScale");
        StretchedMode.configure(false, false, false, false, 50);
        StretchedMode.configure(false, false, false, false, 50, 150);
        StretchedMode.glToolkit(false);
        StretchedMode.d3dToolkit(true);
        checkUnsupportedRenderer("DirectX");
        StretchedMode.d3dToolkit(false);
        StretchedMode.swToolkit(true);
        checkUnsupportedRenderer("Java");
        StretchedMode.swToolkit(false);
        StretchedMode.glToolkit(true);
        window(1874, 989, false);
        check(GameShell.canvasWid == 1249 && GameShell.canvasHei == 659 && StretchedMode.interfaceScale() != null,
            "returning to OpenGL restores the saved scale");
        System.out.println("Interface scaling layout regression PASS");
    }

    private static void checkUnsupportedRenderer(String renderer) {
        window(1874, 989, false);
        check(GameShell.canvasWid == 1874 && GameShell.canvasHei == 989, renderer + " keeps the 100% layout");
        check(StretchedMode.interfaceScale() == null, renderer + " clears the interface transform");
        check(StretchedMode.mouseX(935) == 935 && StretchedMode.mouseY(450) == 450, renderer + " keeps pointer coordinates");
    }

    private static void window(int width, int height, boolean fixed) {
        GameShell.frameWid = width;
        GameShell.frameHei = height;
        GameShell.canvasWid = fixed ? 765 : width;
        GameShell.canvasHei = fixed ? 503 : height;
        GameShell.leftMargin = fixed ? (width - 765) / 2 : 0;
        GameShell.topMargin = 0;
        StretchedMode.layout(fixed);
        GameShell.canvas.setSize(StretchedMode.canvasWidth(), StretchedMode.canvasHeight());
    }

    private static void check(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
