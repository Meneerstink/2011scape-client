public final class DeadmanWorldMapOverlayRegressionTest {
    private static int assertions;

    public static void main(String[] args) {
        check(DeadmanWorldMapOverlay.projectX(3000, 3000, 0, 100, 50, 250) == 50,
            "the map origin projects to the left viewport edge");
        check(DeadmanWorldMapOverlay.projectX(3100, 3000, 0, 100, 50, 250) == 250,
            "an absolute world tile is converted through areaX before projection");
        check(DeadmanWorldMapOverlay.projectZ(3000, 3000, 0, 100, 50, 250) == 250,
            "the map origin projects to the lower viewport edge");
        check(DeadmanWorldMapOverlay.projectZ(3100, 3000, 0, 100, 50, 250) == 50,
            "an absolute world tile is converted through areaZ before projection");
        // Screen square 10..20 x 10..20 (y down), listed clockwise on screen.
        double[] xs = { 10, 20, 20, 10 };
        double[] ys = { 10, 10, 20, 20 };
        double[] out = new double[4];
        check(DeadmanWorldMapOverlay.crossingsAt(xs, ys, 15.5, out) == 2 && out[0] == 10 && out[1] == 20,
            "a row through the zone is filled from its left edge to its right edge");
        check(DeadmanWorldMapOverlay.crossingsAt(xs, ys, 25.5, out) == 0, "a row outside the zone is not filled");
        check(DeadmanWorldMapOverlay.signedArea2(xs, ys) > 0,
            "positive area: the (dy, -dx) normal of edge 10,10 -> 20,10 is (0, -1), i.e. outside (the red side)");
        double[] reversedX = { 10, 10, 20, 20 };
        double[] reversedY = { 10, 20, 20, 10 };
        check(DeadmanWorldMapOverlay.signedArea2(reversedX, reversedY) < 0, "the opposite winding flips the outward sign");
        // WERELDKAART-WATER-MAUVE (owner 2026-12-07 'rode laag houden, water blauw'): water tiles are repainted
        // after the red tint; water = blue-dominant overlay colour.
        check(WorldMap.isWaterColour(0xFF60769A), "OSRS/667 water overlay 0x60769A counts as water");
        check(!WorldMap.isWaterColour(0xFF4A7A2A), "grass is not water (keeps the red danger tint)");
        check(!WorldMap.isWaterColour(0xFF8C7A5A), "sand/path is not water");
        check(!WorldMap.isWaterColour(0x0060769A), "a transparent (no) overlay colour is never water");
        // River Lum (flo 111): colour 0x60769A WITH texture 669 - the map draws the texture colour, so the base colour
        // (opcode 1, stored as HSL) must still read as water after the HSL -> RGB round trip.
        com.jagex.math.ColourUtils.init(false, true);
        int river = WorldMap.hslToArgb(com.jagex.math.ColourUtils.rgbToHsl(0x60769A));
        System.out.println("river base colour round trip: " + Integer.toHexString(river));
        check(WorldMap.isWaterBaseColour(river), "textured river overlay is water by its own colour");
        check(!WorldMap.isWaterBaseColour(0xFF8A8A90), "grey stone is not water");
        check(!WorldMap.isWaterBaseColour(WorldMap.hslToArgb(com.jagex.math.ColourUtils.rgbToHsl(0x423F73))), "purple floor 0x423F73 is not water");
        check(!WorldMap.isWaterBaseColour(WorldMap.hslToArgb(com.jagex.math.ColourUtils.rgbToHsl(0x635E58))), "path overlay 0x635E58 is not water");
        check(!WorldMap.isWaterBaseColour(WorldMap.hslToArgb(com.jagex.math.ColourUtils.rgbToHsl(0x387B61))), "green overlay 0x387B61 is not water");
        System.out.println("Deadman worldmap overlay regression checks passed: " + assertions);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
