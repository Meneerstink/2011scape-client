import com.jagex.core.constants.MiniMenuAction;

/**
 * RUNELITE-PLUGINS-12/01: RuneLite's Tile Indicators (net.runelite.client.plugins.tileindicators, enabledByDefault = false):
 * "Highlight the tile you are currently moving to". TileIndicatorsOverlay draws, in this order and nothing during a cutscene:
 * the hovered tile (WorldView.getSelectedSceneTile), the destination tile (client.getLocalDestinationLocation = the minimap
 * flag) and the true tile the server has the player on (player.getWorldLocation), each with its own outline colour, fill colour
 * and border width (OverlayUtil.renderPolygon).
 * <p>
 * Here: hovered tile = the tile of the menu's "Walk here" entry (the client fills it every frame from the tile under the mouse,
 * only while the mouse is over the game world), destination = {@code Minimap.flagX/flagY}, true tile = the first step of the
 * player's path ({@code pathX[0]/pathZ[0]}, the tile the server last put him on).
 */
public final class RspsTileIndicators {

    static final String PLUGIN = "tileindicators";

    private RspsTileIndicators() {
    }

    static void render(int screenX, int screenY) {
        PlayerEntity self = PlayerEntity.self;
        if (self == null || RspsCinematic.active || !RspsHudConfig.enabled(PLUGIN)) {
            return;
        }
        int level = self.level;
        if (RspsHudConfig.bool(PLUGIN + ".highlightHoveredTile")) {
            int[] hovered = hoveredTile();
            if (hovered != null) {
                draw(level, hovered[0], hovered[1], "highlightHoveredColor", "hoveredTileFillColor", "hoveredTileBorderWidth", screenX, screenY);
            }
        }
        if (RspsHudConfig.bool(PLUGIN + ".highlightDestinationTile") && Minimap.flagX > 0 && Minimap.flagY > 0) {
            draw(level, Minimap.flagX, Minimap.flagY, "highlightDestinationColor", "destinationTileFillColor", "destinationTileBorderWidth", screenX, screenY);
        }
        if (RspsHudConfig.bool(PLUGIN + ".highlightCurrentTile")) {
            draw(level, self.pathX[0], self.pathZ[0], "highlightCurrentColor", "currentTileFillColor", "currentTileBorderWidth", screenX, screenY);
        }
    }

    private static void draw(int level, int tileX, int tileZ, String outlineKey, String fillKey, String widthKey, int screenX, int screenY) {
        int[][] poly = RspsSceneDraw.tilePoly(level, tileX, tileZ, 1, screenX, screenY);
        RspsSceneDraw.renderPolygon(poly, RspsHudConfig.colour(PLUGIN + "." + outlineKey), RspsHudConfig.colour(PLUGIN + "." + fillKey),
            RspsHudConfig.decimal(PLUGIN + "." + widthKey, 2.0));
    }

    /** The local tile of the "Walk here" entry the menu holds for the tile under the mouse, or null (mouse not over the world / menu open). */
    static int[] hoveredTile() {
        if (MiniMenu.open) {
            return null;
        }
        for (MiniMenuEntryInner e = (MiniMenuEntryInner) MiniMenu.innerEntryQueue.first(); e != null; e = (MiniMenuEntryInner) MiniMenu.innerEntryQueue.next()) {
            int action = e.action >= 2000 ? e.action - 2000 : e.action;
            if (action == MiniMenuAction.WALK) {
                return new int[]{e.v2, e.v3};
            }
        }
        return null;
    }
}
