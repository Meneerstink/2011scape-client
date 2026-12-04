import com.jagex.graphics.Toolkit;

/**
 * RUNELITE-PLUGINS-12: RuneLite Perspective.getCanvasTilePoly + OverlayUtil.renderPolygon for the scene overlays of the RuneLite
 * plugins (Tile Indicators, Ground Markers): a tile's four corners projected at ground height, outlined with a border width and
 * filled with an (alpha) colour. Same projection as RspsToaExtended / RspsQuestHelperHints. Only call it from RspsHud.render (the
 * scene camera is still set there).
 */
public final class RspsSceneDraw {

    private RspsSceneDraw() {
    }

    /** A fine local point at ground height on the screen, or null when it is behind the camera / off the view. */
    static int[] project(int level, int fineX, int fineZ, int screenX, int screenY) {
        Static418.method7860(level, fineZ, 0, fineX, 0);
        if (OverlayManager.hitmarkpos[0] < 0) {
            return null;
        }
        return new int[]{screenX + OverlayManager.hitmarkpos[0], screenY + OverlayManager.hitmarkpos[1]};
    }

    /** The projected corners of local scene tile (tileX, tileZ) on [level], size x size tiles from its south-west corner; null when a corner is off screen. */
    static int[][] tilePoly(int level, int tileX, int tileZ, int size, int screenX, int screenY) {
        int x0 = tileX * 512;
        int z0 = tileZ * 512;
        int x1 = x0 + size * 512;
        int z1 = z0 + size * 512;
        int[][] c = {
            project(level, x0, z0, screenX, screenY),
            project(level, x1, z0, screenX, screenY),
            project(level, x1, z1, screenX, screenY),
            project(level, x0, z1, screenX, screenY),
        };
        for (int[] corner : c) {
            if (corner == null) {
                return null;
            }
        }
        return c;
    }

    /** OverlayUtil.renderPolygon: fill first, then the border ([width] pixels, RuneLite BasicStroke). Alpha 0 = not drawn. */
    static void renderPolygon(int[][] c, int outline, int fill, double width) {
        if (c == null || Toolkit.active == null) {
            return;
        }
        if ((fill >>> 24) != 0) {
            fillPolygon(c, fill);
        }
        if ((outline >>> 24) == 0 || width <= 0) {
            return;
        }
        int n = Math.max(1, (int) Math.round(width));
        for (int k = 0; k < c.length; k++) {
            int[] a = c[k];
            int[] b = c[(k + 1) % c.length];
            boolean steep = Math.abs(b[1] - a[1]) > Math.abs(b[0] - a[0]);
            for (int i = 0; i < n; i++) {
                int d = i - (n - 1) / 2;
                int dx = steep ? d : 0;
                int dy = steep ? 0 : d;
                Toolkit.active.line(a[0] + dx, a[1] + dy, b[0] + dx, b[1] + dy, outline, 1);
            }
        }
    }

    /** Scanline fill of a convex polygon with Toolkit.fillRect (alpha-blended on every renderer), as RspsToaExtended. */
    static void fillPolygon(int[][] c, int colour) {
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (int[] p : c) {
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        if (maxY - minY > 2000) {
            return;
        }
        for (int y = minY; y < maxY; y++) {
            double sy = y + 0.5;
            double left = Double.MAX_VALUE;
            double right = -Double.MAX_VALUE;
            for (int k = 0; k < c.length; k++) {
                int[] a = c[k];
                int[] b = c[(k + 1) % c.length];
                if ((a[1] <= sy && b[1] > sy) || (b[1] <= sy && a[1] > sy)) {
                    double x = a[0] + (sy - a[1]) * (b[0] - a[0]) / (double) (b[1] - a[1]);
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                }
            }
            if (left < right) {
                int x0 = (int) Math.ceil(left - 0.5);
                int x1 = (int) Math.ceil(right - 0.5);
                if (x1 > x0) {
                    Toolkit.active.fillRect(x0, y, x1 - x0, 1, colour);
                }
            }
        }
    }
}
