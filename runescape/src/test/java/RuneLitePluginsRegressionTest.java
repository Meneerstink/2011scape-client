import java.util.ArrayList;
import java.util.List;

/**
 * RUNELITE-PLUGINS-12 (owner 04-12): the RuneLite plugins added to the 78 Plugins list - their defaults are RuneLite's
 * (enabledByDefault), and the logic that needs no display: Menu Entry Swapper's swap table, Status Bars' bar height and values,
 * Anti Drag's dead time, Ground Markers' packed tiles.
 */
public final class RuneLitePluginsRegressionTest {

    public static void main(String[] args) throws Exception {
        // Ground Markers saves its file: never in the real ~/.rsps78 of whoever runs the test.
        System.setProperty("rsps.preferencesDir", java.nio.file.Files.createTempDirectory("rl-plugins-test").toString());
        RspsHudConfig.resetToDefaults();

        // Defaults as RuneLite's @PluginDescriptor(enabledByDefault).
        require(!RspsHudConfig.enabled("antidrag"), "Anti Drag off by default");
        require(!RspsHudConfig.enabled("tileindicators"), "Tile Indicators off by default");
        require(!RspsHudConfig.enabled("statusbars"), "Status Bars off by default");
        require(!RspsHudConfig.enabled("menuentryswapper"), "Menu Entry Swapper off by default");
        require(RspsHudConfig.enabled("groundmarkers"), "Ground Markers on by default");
        require(RspsHudConfig.bool("tileindicators.highlightDestinationTile") && !RspsHudConfig.bool("tileindicators.highlightCurrentTile"),
            "Tile Indicators: destination on, true tile off");
        require(RspsHudConfig.integer("antidrag.dragDelay") == 30 && RspsHudConfig.bool("antidrag.onShiftOnly"), "Anti Drag: 30 ticks, shift only");
        require("HITPOINTS".equals(RspsHudConfig.get("statusbars.leftBarMode")) && "PRAYER".equals(RspsHudConfig.get("statusbars.rightBarMode")),
            "Status Bars: Hitpoints left, Prayer right");
        require(RspsHudConfig.colour("groundmarkers.markerColor") == 0xFFFFFF00, "Ground Markers: yellow tiles");
        require(RspsHudConfig.integer("groundmarkers.fillOpacity") == 50, "Ground Markers: fill opacity 50");
        require(RspsHudConfig.bool("menuentryswapper.swapBanker") && !RspsHudConfig.bool("menuentryswapper.swapBones"),
            "Menu Entry Swapper: Bank on, Bury off");

        // RUNELITE-PLUGINS-12/06 Item Charges: on by default, potion doses off; the ItemWithCharge table matched on item names.
        require(RspsHudConfig.enabled("itemcharges") && !RspsHudConfig.bool("itemcharges.showPotionDoseCount"), "Item Charges on, potion doses off");
        int[] glory = RspsItemCharges.classify("Amulet of glory(4)", false);
        require(glory[0] == RspsItemCharges.TELEPORT && glory[1] == 4, "glory(4) = 4 teleport charges");
        // rb 05-12: the 667 cache spells it "Ring of duelling(8)" (item 2552) - no number on the photo before the alias.
        require(RspsItemCharges.classify("Ring of duelling(8)", false)[1] == 8, "667 spelling duelling");
        int[] dueling = RspsItemCharges.classify("Ring of dueling (8)", false);
        require(dueling[0] == RspsItemCharges.TELEPORT && dueling[1] == 8, "ring of dueling (8) with a space = 8 charges");
        int[] potion = RspsItemCharges.classify("Super restore (3)", true);
        require(potion[0] == RspsItemCharges.POTION && potion[1] == 3, "drinkable '(3)' = potion 3 doses");
        require(RspsItemCharges.classify("Super restore (3)", false)[0] < 0, "not drinkable and unknown = no charges");
        require(RspsItemCharges.classify("Abyssal whip", false)[0] < 0, "no '(n)' = no charges");
        require(RspsItemCharges.classify("Waterskin(0)", false)[0] == RspsItemCharges.WATERSKIN, "waterskin(0) counts too");
        // RUNELITE-PLUGINS-12/45: break notifications - OSRS wording and our server's both match, recoil off by default as RuneLite.
        require(RspsItemCharges.breakType("Your binding necklace has disintegrated.") == 1, "our binding text");
        require(RspsItemCharges.breakType("<col=7f007f>Your Ring of Forging has melted.</col>") == 2, "OSRS forging text");
        require(RspsItemCharges.breakType("Your Ring of Forging has crumbled to dust.") == 2, "our forging text");
        require(RspsItemCharges.breakType("Your bracelet of clay degrades into dust.") == 3, "our clay text");
        require(RspsItemCharges.breakType("Your ring of recoil has shattered.") == 0, "recoil text");
        require(RspsItemCharges.breakType("You have 5 charges remaining in your ring of forging.") < 0, "a charge check is no break");
        require(!RspsHudConfig.bool("itemcharges.recoilNotification") && RspsHudConfig.bool("itemcharges.ringOfForgingNotification"),
            "recoil notification off, forging on");
        RspsHud.lastNotification = null;
        RspsItemCharges.chatMessage(0, "Your bracelet of clay degrades into dust.");
        require(RspsHud.lastNotification == null, "/53: not before the server's own line");
        RspsItemCharges.flushNotify();
        require("Your bracelet of clay has crumbled to dust".equals(RspsHud.lastNotification), "clay break notifies (next frame)");
        RspsHud.lastNotification = null;
        RspsItemCharges.chatMessage(2, "Your bracelet of clay degrades into dust.");
        RspsItemCharges.flushNotify();
        require(RspsHud.lastNotification == null, "public chat never notifies");
        // RUNELITE-PLUGINS-12/24: ring of forging / binding necklace / bracelet of clay / explorer's ring - counts from the server.
        require(RspsItemCharges.serverType("Ring of forging") == RspsItemCharges.FORGING && RspsItemCharges.serverType("Binding necklace") == RspsItemCharges.BINDING
            && RspsItemCharges.serverType("Bracelet of clay") == RspsItemCharges.CLAY && RspsItemCharges.serverType("Explorer's ring 3") == RspsItemCharges.EXPLORER
            && RspsItemCharges.serverType("Ring of wealth") < 0, "server-counted items found by name");
        RspsItemCharges.resetServer();
        require(RspsItemCharges.server[0] == -1, "unknown before the server sends");
        RspsItemCharges.handleServer("140|16|7|30|973");
        require(RspsItemCharges.serverType("Blood essence (active)") == RspsItemCharges.BLOOD_ESSENCE && RspsItemCharges.serverType("Blood essence") < 0
            && RspsItemCharges.server[4] == 973 && RspsHudConfig.bool("itemcharges.showBloodEssenceCharges"), "active blood essence shows the server's charges");
        RspsItemCharges.handleServer("140|16|7|30");
        require(RspsItemCharges.server[4] == -1, "an older server line has no blood essence");
        require(RspsHudConfig.bool("agility.highlightStick") && RspsHudConfig.colour("agility.stickHighlightColor") == 0xFFFF0000, "stick highlight: on and red as RuneLite");
        require(RspsItemCharges.server[0] == 140 && RspsItemCharges.server[1] == 16 && RspsItemCharges.server[2] == 7 && RspsItemCharges.server[3] == 30, "chg parsed");
        require(RspsHudConfig.bool("itemcharges.showRingOfForgingCount") && RspsHudConfig.bool("itemcharges.showExplorerRingCharges"), "new settings default on");
        RspsItemCharges.resetServer();
        // RUNELITE-PLUGINS-12/19 Hits on robes: fields 10-12 of a fighter (bottom, top, both); EITHER = bottom + top - both; fewer is green.
        RspsPvpPerformance.Stats me = RspsPvpPerformance.Stats.parse("4,2,100,30,0,0,0,1,0,2,1,1");
        RspsPvpPerformance.Stats them = RspsPvpPerformance.Stats.parse("5,3,120,40,1,1,50,0,0,0,0,0");
        require(RspsPvpPerformance.robeHits(me) == 2 && "2 (50%)".equals(RspsPvpPerformance.robe(me, them, false)), "robe hits EITHER, of 4 range/melee attacks: " + RspsPvpPerformance.robe(me, them, false));
        require(RspsPvpPerformance.Stats.parse("4,2,100,30,0,0,0,1,0").robeBottom == 0, "an older saved fight without robe fields still parses");
        // RUNELITE-PLUGINS-12/46 KO chances: fields 13-14 (count, total chance x 10000); older fights without them read 0.
        RspsPvpPerformance.Stats ko = RspsPvpPerformance.Stats.parse("4,2,100,30,0,0,0,1,0,2,1,1,3,4375");
        require(ko.koChances == 3 && "3 (43.8%)".equals(RspsPvpPerformance.ko(ko, false)) && "3".equals(RspsPvpPerformance.ko(ko, true)),
            "KO chances panel/overlay text: " + RspsPvpPerformance.ko(ko, false));
        require(me.koChances == 0 && me.koChance == 0.0, "a fight without KO fields reads 0 KO chances");
        // RUNELITE-PLUGINS-12/59: favourite field 8, live updates keep it, '::fav' / name filter, hide, delete, Fight Log rows.
        RspsPvpPerformance.reset();
        String stats = "1,1,150,24,1,1,50,0,0,0,0,0,0,0";
        // SPELER-20261212-14: on the overlay only while the fight goes on (donor currentFight), never after it ended.
        RspsPvpPerformance.handle("pvpf", "10|Dave|1|0|0|" + stats + "|" + stats + "|0");
        long seen = RspsPvpPerformance.snapshot().get(0).received;
        require(RspsPvpPerformance.current(seen + 21_000L) != null, "pvp overlay during a fight");
        require(RspsPvpPerformance.current(seen + 21_001L) == null, "pvp overlay gone 21 s after the last attack");
        RspsPvpPerformance.handle("pvpf", "10|Dave|1|9|1|" + stats + "|" + stats);
        require(RspsPvpPerformance.current(seen) == null && RspsPvpPerformance.snapshot().size() == 1, "pvp overlay gone after a death, history stays");
        RspsPvpPerformance.handle("pvpdel", "10|Dave");
        RspsPvpPerformance.handle("pvpf", "11|Bob|1|2|1|" + stats + "|" + stats + "|1");
        RspsPvpPerformance.handle("pvpf", "12|Carol Two|3|4|2|" + stats + "|" + stats + "|0");
        RspsPvpPerformance.handle("pvpf", "11|Bob|1|5|1|" + stats + "|" + stats);
        require(RspsPvpPerformance.snapshot().get(0).favourite && !RspsPvpPerformance.snapshot().get(1).favourite, "favourite kept on a live update");
        RspsPvpPerformance.filter = "::fav";
        require(RspsPvpPerformance.filtered(RspsPvpPerformance.snapshot()).size() == 1, "'::fav' shows the favourite only");
        RspsPvpPerformance.filter = "carol";
        require(RspsPvpPerformance.filtered(RspsPvpPerformance.snapshot()).get(0).opponent.equals("Carol Two"), "name filter, any case");
        RspsPvpPerformance.filter = "";
        RspsPvpPerformance.hidden.add("12|Carol Two");
        require(RspsPvpPerformance.filtered(RspsPvpPerformance.snapshot()).size() == 1, "a hidden fight is not shown");
        RspsPvpPerformance.handle("pvpdel", "11|Bob");
        require(RspsPvpPerformance.snapshot().size() == 1, "pvpdel removes the fight");
        String[] logRow = RspsPvpPerformance.logRow("2400,0,R,20,25,1,0,150", "Bob");
        require(logRow[0].equals("0:02.4") && logRow[1].equals("Bob") && logRow[2].equals("Ranged") && logRow[3].equals("0-20")
            && logRow[4].equals("25%") && logRow[6].equals("Yes") && logRow[7].equals("0") && logRow[8].equals("1.5%"), "Fight Log row: " + String.join(",", logRow));
        RspsPvpPerformance.handle("pvplog", "12|Carol Two|0,1,X,30,50,1,24,0");
        require(RspsPvpPerformance.logView != null && RspsPvpPerformance.logView[0].equals("12|Carol Two"), "pvplog opens the Fight Log view");
        RspsPvpPerformance.handle("pvpclear", "");
        require(RspsPvpPerformance.logView == null && RspsPvpPerformance.hidden.isEmpty(), "Clear all fights closes the log and the hidden list");
        // RUNELITE-PLUGINS-12/39: orbs are placed on the whole canvas; one outside its minimap corner flips its own spot.
        require(!RspsOrbs.outsideCorner(new int[]{520, 30, 57, 34, 516, 0, 249, 168}), "an orb inside the corner");
        require(RspsOrbs.outsideCorner(new int[]{100, 200, 57, 34, 516, 0, 249, 168}), "an orb dragged into the game view");
        require(!RspsOrbs.outsideCorner(null), "an orb not placed yet");
        String orbs = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/RspsOrbs.java")), "UTF-8");
        require(!orbs.contains("spot[1], w, h, r.x, r.y") && orbs.contains("spot[1], w, h, 0, 0, canvasW, canvasH") && orbs.contains("SPEC_HEIGHT, 0, 0, canvasW, canvasH"),
            "orb and spec orb placed on the canvas, not clamped to the minimap corner");
        String im = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/InterfaceManager.java")), "UTF-8");
        require(im.contains("RspsOrbs.free(child)") && im.contains("RspsOrbs.free(component)"), "free orbs: canvas clip for drawing and clicks");
        // MINIMAP-OVERLAP-FIXED (12-12): the fixed minimap frame is art made for the OSRS layout, not the 667 art shifted: every part
        // that shows through it has its hole exactly there, and no default orb spot leaves the 249x168 corner (tab stones below it).
        java.awt.image.BufferedImage frame = new java.awt.image.BufferedImage(249, 168, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        int frameY = 0;
        for (String part : RspsOrbs.FIXED_FRAME) {
            java.awt.image.BufferedImage strip = javax.imageio.ImageIO.read(RuneLitePluginsRegressionTest.class.getResourceAsStream("/osrs/" + part + ".png"));
            require(strip.getWidth() == 249, part + " is as wide as the minimap corner");
            for (int y = 0; y < strip.getHeight(); y++) {
                for (int x = 0; x < 249; x++) {
                    frame.setRGB(x, frameY + y, strip.getRGB(x, y));
                }
            }
            frameY += strip.getHeight();
        }
        require(frameY == 168, "the three strips fill the corner, " + frameY);
        int[][] holes = {{131, 84, 74}, {64, 21, 14}, {214, 140, 14}}; // map, compass, world map orb: centre + radius
        for (int y = 0; y < 168; y++) {
            for (int x = 0; x < 249; x++) {
                boolean open = (frame.getRGB(x, y) >>> 24) == 0;
                boolean inside = false;
                boolean near = false;
                for (int[] hole : holes) {
                    double d = Math.hypot(x - hole[0], y - hole[1]);
                    inside |= d <= hole[2];
                    near |= d <= hole[2] + 5;
                }
                require(!inside || open, "the frame covers the map, compass or world map orb at " + x + "," + y);
                require(near || !open, "an empty hole in the frame at " + x + "," + y);
            }
        }
        for (int i = 0; i < RspsOrbs.FIXED_SPOTS.length; i++) {
            int[] spot = RspsOrbs.FIXED_SPOTS[i];
            require(!RspsOrbs.outsideCorner(new int[]{516 + spot[0], spot[1], 57, 34, 516, 0, 249, 168}), "default orb spot " + i + " inside the corner");
        }
        require(!RspsOrbs.outsideCorner(new int[]{516 + RspsOrbs.FIXED_SPEC[0], RspsOrbs.FIXED_SPEC[1], 57, 34, 516, 0, 249, 168}), "default spec spot inside the corner");
        require(im.contains("RspsOrbs.drawLast(children, parent)"), "an orb outside the minimap corner is drawn above the tab stones");
        // HUD-ORBS-1812: hovering ANY orb (CS2 2308 -> frame 784, number box right) keeps the number box left, not only Summoning.
        for (int iface = 747; iface <= 750; iface++) {
            require(RspsOrbs.orbFrame(iface, RspsOrbs.HOVER_FRAME_BOX_RIGHT) == RspsOrbs.HOVER_FRAME_BOX_LEFT, "hover frame of orb window " + iface + " has its box left");
            require(RspsOrbs.orbFrame(iface, 1206) == 1207, "frame of orb window " + iface + " has its box left");
            require(RspsOrbs.orbFrame(iface, 1127) == 1127 && RspsOrbs.orbFrame(iface, 1207) == 1207, "left-box frames of " + iface + " stay");
        }
        require(RspsOrbs.orbFrame(548, 784) == 784 && RspsOrbs.orbFrame(746, 1206) == 1206, "sprites outside the orb windows untouched");
        require(RspsItemCharges.colour(1) == 0xFFFF0000 && RspsItemCharges.colour(2) == 0xFFFFFF00 && RspsItemCharges.colour(3) == 0xFFFFFFFF,
            "ItemChargePlugin.getColor: 1 red, 2 yellow, 3 white");

        // RUNELITE-PLUGINS-12/07 Boss Timers: on by default; a new kill of the same boss replaces its timer; 0 ticks = none.
        require(RspsHudConfig.enabled("bosstimers"), "Boss Timers on by default");
        // RUNELITE-PLUGINS-12/17 restore preview: hovering an inventory shark (server: 20 Hitpoints) previews 20.
        RspsStatusBars.handleHeals("385:20,379:12,bad,7:x");
        MiniMenu.open = false;
        MiniMenu.topEntry = new MiniMenuEntryInner("Eat", "Shark", -1, 0, 385, 1L, 0, (679 << 16), true, false, 0L, false);
        require(RspsStatusBars.restoreValue("HITPOINTS") == 20, "shark previews 20 Hitpoints levels");
        require(RspsStatusBars.restoreValue("PRAYER") == 0, "no prayer preview yet");
        MiniMenu.topEntry = new MiniMenuEntryInner("Eat", "Shark", -1, 0, 385, 1L, 0, (763 << 16), true, false, 0L, false);
        require(RspsStatusBars.restoreValue("HITPOINTS") == 0, "only the inventory itself (RuneLite InterfaceID.Inventory.ITEMS)");
        MiniMenu.topEntry = null;

        // RUNELITE-PLUGINS-12/09 Wilderness Lines: the server's multi chunks, bit = x + z * size, first bit = high bit of the hex.
        // WildernessLinesConfig defaults: only in the Wilderness, red multi, spear off (orange), 20 off (green), 30 on (cyan).
        require(RspsHudConfig.enabled("wildylines") && RspsHudConfig.bool("wildylines.onlyShowInWilderness")
            && RspsHudConfig.colour("wildylines.multiLinesColor") == 0xFFFF0000 && !RspsHudConfig.bool("wildylines.showSpearLines")
            && RspsHudConfig.colour("wildylines.spearLinesColor") == 0xFFFFC800 && !RspsHudConfig.bool("wildylines.show20Line")
            && RspsHudConfig.colour("wildylines.twentyLineColor") == 0xFF00FF00 && RspsHudConfig.bool("wildylines.show30Line")
            && RspsHudConfig.colour("wildylines.thirtyLineColor") == 0xFF00FFFF, "Wilderness Lines defaults as the donor");
        require(RspsWildyLines.TWENTY_LINES[0][1] == 3680 && RspsWildyLines.THIRTY_LINES[0][1] == 3760, "20/30 lines at z 3680 / 3760");
        RspsWildyLines.handle("3200|3600|0|0|w1,h4.10.20,v0.3.7");
        RspsWildyLines.handle("3200|3600|0|1|v5.5.2,bad,x1.2.3,sh0.1.4");
        require(RspsWildyLines.describe().equals(java.util.Arrays.asList("h 3204 3610 20", "v 3200 3603 7", "v 3205 3605 2", "sh 3200 3601 4")),
            "segments from the base, appended by seq 1, spear marked: " + RspsWildyLines.describe());
        require(RspsWildyLines.inWilderness(), "w1 = in the Wilderness");
        RspsWildyLines.handle("3200|3600|0|0|w0");
        require(RspsWildyLines.describe().isEmpty() && !RspsWildyLines.inWilderness(), "seq 0 without segments = no borders, w0 = outside");
        RspsWildyLines.reset();

        // RUNELITE-PLUGINS-12/12 Barrows Door Highlighter: the 32 door leaves, "Open" = unlocked, both highlighted by default.
        require(RspsBarrowsDoors.isDoor(6716) && RspsBarrowsDoors.isDoor(6731) && RspsBarrowsDoors.isDoor(6735) && RspsBarrowsDoors.isDoor(6750)
            && !RspsBarrowsDoors.isDoor(6714) && !RspsBarrowsDoors.isDoor(6734), "door leaves = the multiloc parents only");
        // rb 05-12: GL freed the door's vertices after upload ('GL model without vertex data'), so no outline was drawn.
        require(RspsToaExtended.keepsVertices(6746) && RspsToaExtended.keepsVertices(6716) && !RspsToaExtended.keepsVertices(6733),
            "Barrows doors keep their vertices for the outline");
        require(RspsBarrowsDoors.unlocked(new String[]{"Open", null}) && !RspsBarrowsDoors.unlocked(new String[]{null, null}) && !RspsBarrowsDoors.unlocked(null),
            "unlocked = impostor with Open");
        require("BOTH".equals(RspsHudConfig.get("barrowsdoors.highlightDoors")) && RspsHudConfig.colour("barrowsdoors.unlockedDoorColor") == 0xFF00FF00
            && RspsHudConfig.colour("barrowsdoors.lockedDoorColor") == 0xFFFF0000, "Both, green / red");

        require(RspsHudConfig.enabled("coxtimers") && "RESPECT_INGAME_SETTING".equals(RspsHudConfig.get("coxtimers.preciseTimers"))
            && RspsHudConfig.bool("coxtimers.showOlmPhaseTimers"), "CoX Timers defaults (CoxTimersConfig)");

        // rb 05-12: backpack slots are cc_create children (id = index, layer = 679:0) - Item Charges must look at the layer.
        require(RspsItemCharges.interfaceOf(3, 679 << 16) == 679 && RspsItemCharges.interfaceOf((387 << 16) | 15, -1) == 387,
            "item interface from the layer for dynamic children");

        RspsBossTimers.reset();
        RspsBossTimers.handle("12816|150|General Graardor");
        RspsBossTimers.handle("12816|150|General Graardor");
        RspsBossTimers.handle("12703|50|King Black Dragon");
        require(RspsBossTimers.count() == 2, "one timer per boss");
        RspsBossTimers.handle("bad|x|y");
        RspsBossTimers.handle("1|0|King Black Dragon");
        require(RspsBossTimers.count() == 1, "0 ticks clears that boss, bad input ignored");
        RspsBossTimers.reset();

        // Menu Entry Swapper: the menu bottom (index 0) to top; the top entry is the left-click.
        RspsHudConfig.put("menuentryswapper.enabled", "true");
        List<MiniMenuEntryInner> banker = menu("Examine", "<col=ffff00>Banker", "Collect", "<col=ffff00>Banker",
            "Bank", "<col=ffff00>Banker", "Talk-to", "<col=ffff00>Banker");
        require(RspsMenuEntrySwapper.apply(banker, false), "Talk-to Banker swapped");
        require("Bank".equals(top(banker).op), "left-click Bank on a banker (" + top(banker).op + ")");
        RspsHudConfig.put("menuentryswapper.swapBanker", "false");
        List<MiniMenuEntryInner> off = menu("Bank", "Banker", "Talk-to", "Banker");
        require(!RspsMenuEntrySwapper.apply(off, false) && "Talk-to".equals(top(off).op), "Bank swap off: Talk-to stays");
        RspsHudConfig.put("menuentryswapper.swapBanker", "true");

        // RUNELITE-PLUGINS-12/14 Shift-click Walk here: with Shift the NPC entries drop below Walk here (off by default; examine stays).
        List<MiniMenuEntryInner> walk = new java.util.ArrayList<MiniMenuEntryInner>();
        walk.add(new MiniMenuEntryInner("Examine", "Man", -1, com.jagex.core.constants.MiniMenuAction.OPNPC6, 1, 1L, 0, 0, true, false, 0L, false));
        walk.add(new MiniMenuEntryInner("Walk here", "", -1, com.jagex.core.constants.MiniMenuAction.WALK, 0, 0L, 0, 0, true, false, 0L, false));
        walk.add(new MiniMenuEntryInner("Pickpocket", "Man", -1, com.jagex.core.constants.MiniMenuAction.OPNPC3, 1, 1L, 0, 0, true, false, 0L, false));
        walk.add(new MiniMenuEntryInner("Talk-to", "Man", -1, com.jagex.core.constants.MiniMenuAction.OPNPC1, 1, 1L, 0, 0, true, false, 0L, false));
        require(!RspsMenuEntrySwapper.walkHere(walk, true), "off by default: nothing moves");
        RspsHudConfig.put("menuentryswapper.npcShiftClickWalkHere", "true");
        require(!RspsMenuEntrySwapper.walkHere(walk, false) && "Talk-to".equals(top(walk).op), "without Shift Talk-to stays");
        require(RspsMenuEntrySwapper.walkHere(walk, true) && "Walk here".equals(top(walk).op), "Shift: Walk here is the left-click (" + top(walk).op + ")");
        require("Examine".equals(walk.get(0).op) && "Pickpocket".equals(walk.get(1).op) && "Talk-to".equals(walk.get(2).op), "npc options below Walk here in their own order, examine stays at the bottom");
        RspsHudConfig.put("menuentryswapper.npcShiftClickWalkHere", "false");

        // RUNELITE-PLUGINS-12/14 customizable left/shift-click: Shift + right-click on a backpack item offers its ops; picking
        // 'Left-click Drop' makes Drop the left-click without Shift, 'Shift-click Wield' the Shift-click; Reset puts it back.
        System.setProperty("rsps.preferencesDir", new java.io.File(System.getProperty("java.io.tmpdir"), "rsps-mes-test-" + System.nanoTime()).getPath());
        RspsMenuEntrySwapper.resetCustom();
        int invHash = 679 << 16;
        java.util.function.Supplier<List<MiniMenuEntryInner>> invMenu = () -> {
            List<MiniMenuEntryInner> m = new java.util.ArrayList<MiniMenuEntryInner>();
            m.add(new MiniMenuEntryInner("Cancel", "", -1, 1012, -1, 0L, 0, 0, true, false, 0L, true));
            for (String op : new String[] {"Examine", "Drop", "Use", "Wield"}) {
                m.add(new MiniMenuEntryInner(op, "<col=ff9040>Abyssal whip", -1, op.equals("Examine") ? 1002 : op.equals("Drop") ? 1002 : 20, 4151, 0L, 3, invHash, true, false, 0L, false));
            }
            return m;
        };
        List<MiniMenuEntryInner> plain = invMenu.get();
        require(!RspsMenuEntrySwapper.customize(plain, false) && "Wield".equals(top(plain).op), "nothing stored: Wield stays");
        List<MiniMenuEntryInner> offer = invMenu.get();
        int before = MiniMenu.innerEntryCount;
        require(RspsMenuEntrySwapper.customize(offer, true), "Shift: rows added");
        MiniMenu.innerEntryCount = before;
        // SPELER-20261206-3: with Shift, Drop is on top (OSRS shift-click drop) and RuneLite's two sub-menu rows sit right below
        // Examine: 'Swap left-click' / 'Swap shift-click', each opening the item's ops (its current choice left out).
        require("Drop".equals(top(offer).op), "Shift: Drop on top (" + top(offer).op + ")");
        java.util.List<String> shown = offer.stream().map(x -> x.op).collect(java.util.stream.Collectors.toList());
        int exam = shown.indexOf("Examine");
        require(exam == 3 && "Swap left-click".equals(shown.get(2)) && "Swap shift-click".equals(shown.get(1)) && "Cancel".equals(shown.get(0)), "rows below Examine " + shown);
        MiniMenuEntry leftSub = RspsMenuEntrySwapper.submenu(offer.get(2));
        MiniMenuEntry shiftSub = RspsMenuEntrySwapper.submenu(offer.get(1));
        java.util.List<String> leftOps = new java.util.ArrayList<String>();
        for (MiniMenuEntryInner c = (MiniMenuEntryInner) leftSub.innerEntries.first(); c != null; c = (MiniMenuEntryInner) leftSub.innerEntries.next()) {
            leftOps.add(c.op);
        }
        java.util.List<String> shiftOps = new java.util.ArrayList<String>();
        for (MiniMenuEntryInner c = (MiniMenuEntryInner) shiftSub.innerEntries.first(); c != null; c = (MiniMenuEntryInner) shiftSub.innerEntries.next()) {
            shiftOps.add(c.op);
        }
        require(leftOps.equals(java.util.Arrays.asList("Use", "Drop")) && leftSub.size == 2, "left-click sub-menu without Wield " + leftOps);
        require(shiftOps.equals(java.util.Arrays.asList("Wield", "Use")), "shift-click sub-menu without Drop " + shiftOps);
        MiniMenuEntryInner drop = null;
        for (MiniMenuEntryInner c = (MiniMenuEntryInner) leftSub.innerEntries.first(); c != null; c = (MiniMenuEntryInner) leftSub.innerEntries.next()) {
            if ("Drop".equals(c.op)) {
                drop = c;
            }
        }
        require(RspsMenuEntrySwapper.handle(drop.action, drop.v1), "row click handled");
        require("Drop".equals(RspsMenuEntrySwapper.customOp(4151, false)), "stored Drop");
        List<MiniMenuEntryInner> after = invMenu.get();
        require(RspsMenuEntrySwapper.customize(after, false) && "Drop".equals(top(after).op) && top(after).action == 20, "Drop is now the left-click, as a normal op (" + top(after).op + ")");
        RspsMenuEntrySwapper.handle(RspsMenuEntrySwapper.ACTION_RESET_LEFT, 0L);
        List<MiniMenuEntryInner> reset = invMenu.get();
        // objects: same rows, stored as object_<loc id> (v1 >>> 32)
        RspsHudConfig.put("menuentryswapper.objectLeftClickCustomization", "true");
        java.util.function.Supplier<List<MiniMenuEntryInner>> locMenu = () -> {
            List<MiniMenuEntryInner> m = new java.util.ArrayList<MiniMenuEntryInner>();
            long v1 = (26814L << 32) | 0x40000000L;
            m.add(new MiniMenuEntryInner("Cancel", "", -1, 1012, -1, 0L, 0, 0, true, false, 0L, true));
            m.add(new MiniMenuEntryInner("Examine", "Bank booth", -1, 1002, -1, v1, 10, 20, true, false, 0L, false));
            m.add(new MiniMenuEntryInner("Collect", "Bank booth", -1, com.jagex.core.constants.MiniMenuAction.OPLOC3, -1, v1, 10, 20, true, false, 0L, false));
            m.add(new MiniMenuEntryInner("Bank", "Bank booth", -1, com.jagex.core.constants.MiniMenuAction.OPLOC2, -1, v1, 10, 20, true, false, 0L, false));
            return m;
        };
        List<MiniMenuEntryInner> locOffer = locMenu.get();
        int locBefore = MiniMenu.innerEntryCount;
        require(RspsMenuEntrySwapper.customize(locOffer, true), "object: Shift rows");
        MiniMenu.innerEntryCount = locBefore;
        MiniMenuEntryInner collect = null;
        for (MiniMenuEntryInner e : locOffer) {
            MiniMenuEntry sub = "Swap left-click".equals(e.op) ? RspsMenuEntrySwapper.submenu(e) : null;
            for (MiniMenuEntryInner c = sub == null ? null : (MiniMenuEntryInner) sub.innerEntries.first(); c != null; c = (MiniMenuEntryInner) sub.innerEntries.next()) {
                if ("Collect".equals(c.op)) {
                    collect = c;
                }
            }
        }
        require(collect != null && RspsMenuEntrySwapper.handle(collect.action, collect.v1), "object: 'Collect' in the 'Swap left-click' sub-menu");
        require("Collect".equals(RspsMenuEntrySwapper.customOp("object_26814", false)), "stored object_26814 = Collect");
        List<MiniMenuEntryInner> locAfter = locMenu.get();
        require(RspsMenuEntrySwapper.customize(locAfter, false) && "Collect".equals(top(locAfter).op), "object: Collect is the left-click");

        require(!RspsMenuEntrySwapper.customize(reset, false) && "Wield".equals(top(reset).op), "Reset: Wield again");

        // RUNELITE-PLUGINS-12/14 bank shift-click: Withdraw-All of the same bank slot becomes the left-click with Shift (default Off).
        List<MiniMenuEntryInner> bankMenu = new java.util.ArrayList<MiniMenuEntryInner>();
        for (String op : new String[] {"Examine", "Placeholder", "Withdraw-All-but-1", "Withdraw-All", "Withdraw-X", "Withdraw-10", "Withdraw-5", "Withdraw-1"}) {
            bankMenu.add(new MiniMenuEntryInner(op, "<col=ff9040>Shark", -1, op.startsWith("Withdraw-") && op.length() <= 11 && !op.endsWith("X") ? 20 : 1002, 385, 1L, 1, (762 << 16) | 93, true, false, 0L, false));
        }
        require(!RspsMenuEntrySwapper.bankShift(bankMenu, true), "Off by default");
        RspsHudConfig.put("menuentryswapper.bankWithdrawShiftClick", "WITHDRAW_ALL");
        require(!RspsMenuEntrySwapper.bankShift(bankMenu, false) && "Withdraw-1".equals(top(bankMenu).op), "no Shift: Withdraw-1 stays");
        require(RspsMenuEntrySwapper.bankShift(bankMenu, true) && "Withdraw-All".equals(top(bankMenu).op), "Shift: Withdraw-All (" + top(bankMenu).op + ")");
        RspsMenuEntrySwapper.apply(bankMenu, true);
        require("Withdraw-All".equals(top(bankMenu).op), "Shift: Withdraw-All stays after apply (" + top(bankMenu).op + ")");
        RspsHudConfig.put("menuentryswapper.bankWithdrawShiftClick", "WITHDRAW_ALL_BUT_1");
        List<MiniMenuEntryInner> bankMenu2 = new java.util.ArrayList<MiniMenuEntryInner>(bankMenu);
        java.util.Collections.swap(bankMenu2, bankMenu2.size() - 1, 3);
        require(RspsMenuEntrySwapper.bankShift(bankMenu2, true) && "Withdraw-All-but-1".equals(top(bankMenu2).op), "Shift: Withdraw-All-but-1 (" + top(bankMenu2).op + ")");
        RspsHudConfig.put("menuentryswapper.bankWithdrawShiftClick", "OFF");
        List<MiniMenuEntryInner> inv = new java.util.ArrayList<MiniMenuEntryInner>();
        inv.add(new MiniMenuEntryInner("Deposit-All", "Shark", -1, 20, 385, 1L, 2, (763 << 16), true, false, 0L, false));
        inv.add(new MiniMenuEntryInner("Deposit-1", "Shark", -1, 20, 385, 1L, 2, (763 << 16), true, false, 0L, false));
        RspsHudConfig.put("menuentryswapper.bankDepositShiftClick", "DEPOSIT_ALL");
        require(RspsMenuEntrySwapper.bankShift(inv, true) && "Deposit-All".equals(top(inv).op), "Shift: Deposit-All on the bank inventory");
        RspsHudConfig.put("menuentryswapper.bankDepositShiftClick", "OFF");
        List<MiniMenuEntryInner> notBank = new java.util.ArrayList<MiniMenuEntryInner>();
        notBank.add(new MiniMenuEntryInner("Withdraw-All", "Shark", -1, 20, 385, 1L, 2, (149 << 16), true, false, 0L, false));
        notBank.add(new MiniMenuEntryInner("Withdraw-1", "Shark", -1, 20, 385, 1L, 2, (149 << 16), true, false, 0L, false));
        RspsHudConfig.put("menuentryswapper.bankWithdrawShiftClick", "WITHDRAW_ALL");
        require(!RspsMenuEntrySwapper.bankShift(notBank, true), "only bank interfaces");
        RspsHudConfig.put("menuentryswapper.bankWithdrawShiftClick", "OFF");

        List<MiniMenuEntryInner> other = menu("Bank", "Banker", "Talk-to", "Man");
        require(!RspsMenuEntrySwapper.apply(other, false), "only an option on the SAME target is swapped");

        List<MiniMenuEntryInner> bones = menu("Use", "Bones", "Bury", "Bones");
        require(!RspsMenuEntrySwapper.apply(bones, false), "Bury stays (swapBones off by default)");
        RspsHudConfig.put("menuentryswapper.swapBones", "true");
        bones = menu("Use", "Bones", "Bury", "Bones");
        require(RspsMenuEntrySwapper.apply(bones, false) && "Use".equals(top(bones).op), "swapBones: Use on bones");

        List<MiniMenuEntryInner> shop = menu("Buy 10", "Rune", "Buy 1", "Rune", "Value", "Rune");
        RspsHudConfig.put("menuentryswapper.shopBuy", "BUY_10");
        require(!RspsMenuEntrySwapper.apply(shop, false), "shop buy swap only with Shift");
        require(RspsMenuEntrySwapper.apply(shop, true) && "Buy 10".equals(top(shop).op), "Shift: Buy 10 instead of Value");

        List<MiniMenuEntryInner> stairs = menu("Climb-down", "Staircase", "Climb-up", "Staircase", "Climb", "Staircase");
        require(!RspsMenuEntrySwapper.apply(stairs, false), "stairs: Climb by default");
        RspsHudConfig.put("menuentryswapper.swapStairsLeftClick", "CLIMB_DOWN");
        require(RspsMenuEntrySwapper.apply(stairs, false) && "Climb-down".equals(top(stairs).op), "stairs left-click Climb-down");

        RspsHudConfig.put("menuentryswapper.enabled", "false");
        require(RspsMenuEntrySwapper.clean("<col=ffff00>Banker</col>").equals("banker"), "tags removed, lower case");

        // Status Bars: BarRenderer.getBarHeight.
        require(RspsStatusBars.barHeight(99, 99, 252) == 252, "full bar");
        require(RspsStatusBars.barHeight(99, 120, 252) == 252, "boosted: still the full bar");
        require(RspsStatusBars.barHeight(99, 0, 252) == 0, "empty bar");
        require(RspsStatusBars.barHeight(100, 50, 252) == 126, "half bar");
        require(RspsStatusBars.values("DISABLED") == null && RspsStatusBars.values("WARMTH") == null, "Disabled/Warmth draw nothing");

        // Anti Drag: only on the inventory and bank, only while on (and with Shift when "on Shift only").
        Component slot = new Component();
        slot.slot = 679 << 16;
        slot.id = 4;
        slot.dragDeadTime = 5;
        require(RspsAntiDrag.deadTime(slot) == 5, "Anti Drag off: the component's own dead time");
        RspsHudConfig.put("antidrag.enabled", "true");
        require(RspsAntiDrag.deadTime(slot) == 5, "on Shift only: no Shift, own dead time");
        RspsHudConfig.put("antidrag.onShiftOnly", "false");
        require(RspsAntiDrag.deadTime(slot) == 30, "always on: 30 ticks on the inventory");
        Component prayer = new Component();
        prayer.slot = 271 << 16;
        prayer.dragDeadTime = 5;
        require(RspsAntiDrag.deadTime(prayer) == 5, "not on other interfaces");
        RspsHudConfig.resetToDefaults();

        // Ground Markers: packed world tiles keep level, x and z.
        long p = RspsGroundMarkers.pack(2, 3222, 3218);
        require((int) (p >>> 32) == 2 && ((int) (p >>> 16) & 0xFFFF) == 3222 && ((int) p & 0xFFFF) == 3218, "packed tile round-trips");
        RspsGroundMarkers.clearForTest();
        require(RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_MARK, p) && RspsGroundMarkers.isMarked(2, 3222, 3218), "Mark Tile");
        require(!RspsGroundMarkers.isMarked(0, 3222, 3218), "other level not marked");
        require(RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_UNMARK, p) && !RspsGroundMarkers.isMarked(2, 3222, 3218), "Unmark Tile");
        require(!RspsGroundMarkers.handle(58, p), "Walk here is not ours");

        // RUNELITE-PLUGINS-12/16: a mark keeps the Tile color of that moment; Label and Color per tile (answers via the test hook).
        RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_MARK, p);
        require(RspsGroundMarkers.marker(2, 3222, 3218).colour == 0xFFFFFF00 && RspsGroundMarkers.marker(2, 3222, 3218).label == null, "new mark: yellow, no label");
        com.jagex.TestHook.dialogAnswer = "Safe spot";
        require(RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_LABEL, p) && "Safe spot".equals(RspsGroundMarkers.marker(2, 3222, 3218).label), "Label Tile");
        com.jagex.TestHook.dialogAnswer = "#FF00FF00";
        require(RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_COLOR, p) && RspsGroundMarkers.marker(2, 3222, 3218).colour == 0xFF00FF00, "Color Tile");
        require("Safe spot".equals(RspsGroundMarkers.marker(2, 3222, 3218).label), "colour keeps the label");
        com.jagex.TestHook.dialogAnswer = "-";
        RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_LABEL, p);
        require("Safe spot".equals(RspsGroundMarkers.marker(2, 3222, 3218).label) && com.jagex.TestHook.dialogAnswer == null, "cancelled label keeps the old one");
        // Donor JSON (GroundMarkerPoint): region 3222>>6=50, 3218>>6=50 -> 50<<8|50 = 12850, regionX 3222&63=22, regionY 3218&63=18.
        String json = RspsGroundMarkers.toJson(java.util.Collections.singletonList(p));
        require(json.equals("[{\"regionId\":12850,\"regionX\":22,\"regionY\":18,\"z\":2,\"color\":\"#FF00FF00\",\"label\":\"Safe spot\"}]"), "export JSON " + json);
        java.util.Map<Long, RspsGroundMarkers.Marker> back = RspsGroundMarkers.fromJson(json);
        require(back != null && back.size() == 1 && back.get(p).colour == 0xFF00FF00 && "Safe spot".equals(back.get(p).label), "JSON round-trips");
        java.util.Map<Long, RspsGroundMarkers.Marker> runelite = RspsGroundMarkers.fromJson(
            "[{\"regionId\":12850,\"regionX\":22,\"regionY\":18,\"z\":0}, {\"regionId\":12850,\"regionX\":23,\"regionY\":18,\"z\":0,\"color\":\"#FFFF0000\",\"label\":\"say \\\"hi\\\"\"}]");
        require(runelite != null && runelite.size() == 2 && runelite.get(RspsGroundMarkers.pack(0, 3222, 3218)).colour == 0xFFFFFF00
            && "say \"hi\"".equals(runelite.get(RspsGroundMarkers.pack(0, 3223, 3218)).label), "RuneLite export without colour / with escaped label");
        require(RspsGroundMarkers.fromJson("hello") == null && RspsGroundMarkers.fromJson("[{\"regionId\":1,\"regionX\":99,\"regionY\":0,\"z\":0}]") == null, "not a marker export");
        RspsGroundMarkers.handle(RspsGroundMarkers.ACTION_UNMARK, p);

        // XP Tracker (enabled by default, as RuneLite): first stat only initialises, gains count, rates as XpStateSingle.
        require(RspsHudConfig.enabled("xptracker"), "XP Tracker on by default");
        RspsXpTracker.clearForTest();
        RspsXpTracker.stat(8, 13_034_431, 0); // woodcutting 99 at login
        require(RspsXpTracker.skill(8).totalGained() == 0, "the login value is not a gain");
        RspsXpTracker.stat(8, 13_034_431 + 100, 1_000);
        RspsXpTracker.stat(8, 13_034_431 + 200, 2_000);
        RspsXpTracker.Skill wc = RspsXpTracker.skill(8);
        require(wc.totalGained() == 200 && wc.actions == 2, "two logs: 200 xp, 2 actions");
        require(wc.xpHr() == 12_000, "under a minute counts as a minute: 200 xp -> 12,000 xp/hr (" + wc.xpHr() + ")");
        wc.skillTime = 120_000;
        require(wc.xpHr() == 6_000, "2 minutes trained: 6,000 xp/hr");
        require(wc.actionsRemaining() == (wc.xpRemaining() + 99) / 100, "actions left = xp left / average drop, rounded up");
        require(RspsXpTracker.overall().totalGained() == 200, "overall gained follows");
        RspsXpTracker.stat(8, 13_034_431 + 150, 3_000);
        require(wc.totalGained() == 200, "less xp than known (another account / rollback) is no gain");
        RspsXpTracker.reset(8);
        require(RspsXpTracker.skill(8).totalGained() == 0 && RspsXpTracker.overall().totalGained() == 0, "Reset clears the skill and the overall");
        require("9999".equals(RspsXpTracker.format(9_999)) && "12.3K".equals(RspsXpTracker.format(12_345))
            && "1.235M".equals(RspsXpTracker.format(1_234_567)) && "N/A".equals(RspsXpTracker.format(Integer.MAX_VALUE)),
            "QuantityFormatter.quantityToRSDecimalStack(precise)");
        require(RspsXpTracker.levelForXp(0) == 1 && RspsXpTracker.levelForXp(83) == 2 && RspsXpTracker.levelForXp(13_034_431) == 99,
            "level for xp");
        RspsXpTracker.Skill fresh = new RspsXpTracker.Skill();
        fresh.startXp = 0;
        require("∞".equals(RspsXpTracker.timeTillLevel(fresh, "SHORT")), "no xp gained: infinite time to level");
        RspsXpTracker.session("someone");
        RspsXpTracker.stat(0, 500, 0);
        RspsXpTracker.session("someone");
        RspsXpTracker.stat(0, 600, 1_000);
        require(RspsXpTracker.skill(0).totalGained() == 100, "relog of the same account keeps the session");
        RspsXpTracker.session("other");
        RspsXpTracker.stat(0, 50_000, 2_000);
        require(RspsXpTracker.skill(0).totalGained() == 0, "another account starts a new session (its xp is no gain)");
        // 12/15 Save between sessions (XpSave): switching away saved 'someone'; back on it the tracker returns.
        require(RspsXpTracker.saveFile("someone").isFile(), "the previous account's trackers are saved on the switch");
        RspsXpTracker.session("someone");
        require(RspsXpTracker.skill(0).totalGained() == 100 && RspsXpTracker.overall().totalGained() == 100, "saved trackers come back");
        RspsXpTracker.saveNow(); // the first tick after login saves before the login stats arrive (rb 05-12 06:19)
        require(RspsXpTracker.saveFile("someone").isFile() && contains(RspsXpTracker.saveFile("someone"), "skill.0="),
            "a save before the login stats keeps the restored skill");
        RspsXpTracker.stat(0, 700, 3_000); // 100 xp gained while logged out (another client): moves the start, no gain
        require(RspsXpTracker.skill(0).totalGained() == 100, "xp gained while logged out is not counted");
        RspsXpTracker.stat(0, 750, 4_000);
        require(RspsXpTracker.skill(0).totalGained() == 150, "gains after the restore count again");
        RspsXpTracker.session("other");
        RspsXpTracker.session("someone");
        RspsXpTracker.stat(0, 10, 5_000); // xp went backwards: not this character any more
        require(RspsXpTracker.skill(0).totalGained() == 0 && !RspsXpTracker.saveFile("someone").isFile(), "xp backwards resets and clears the save");
        RspsXpTracker.stat(0, 60, 6_000);
        require(RspsXpTracker.skill(0).totalGained() == 50, "after the reset the skill tracks from the login value");
        RspsXpTracker.reset(0);
        RspsXpTracker.saveNow();
        require(!RspsXpTracker.saveFile("someone").isFile(), "Reset everything leaves no save that could come back");
        // 12/21 Add to canvas (XpInfoBoxOverlay): toggled per skill, in the order added; Reset removes it, an account switch clears all.
        RspsXpTracker.toggleCanvas(8);
        RspsXpTracker.toggleCanvas(0);
        require(RspsXpTracker.onCanvas(8) && java.util.Arrays.equals(RspsXpTracker.canvasSkills(), new int[] {8, 0}), "Add to canvas, in order");
        RspsXpTracker.toggleCanvas(8);
        require(!RspsXpTracker.onCanvas(8), "Remove from canvas");
        RspsXpTracker.reset(0);
        require(RspsXpTracker.canvasSkills().length == 0, "Reset removes the skill's on-screen tracker");
        RspsXpTracker.toggleCanvas(3);
        RspsXpTracker.session("third");
        require(RspsXpTracker.canvasSkills().length == 0, "another account: no on-screen trackers");
        require("XP_GAINED".equals(RspsHudConfig.get("xptracker.onScreenDisplayMode")) && "XP_HOUR".equals(RspsHudConfig.get("xptracker.onScreenDisplayModeBottom")),
            "on-screen display modes default XP Gained / XP/hr");
        require(RspsHudConfig.bool("xptracker.saveState"), "Save between sessions on by default");

        System.out.println("RuneLitePluginsRegressionTest OK");
    }

    private static boolean contains(java.io.File f, String text) throws java.io.IOException {
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.ISO_8859_1).contains(text);
    }

    private static List<MiniMenuEntryInner> menu(String... opTarget) {
        List<MiniMenuEntryInner> list = new ArrayList<MiniMenuEntryInner>();
        for (int i = 0; i < opTarget.length; i += 2) {
            list.add(new MiniMenuEntryInner(opTarget[i], opTarget[i + 1], -1, 9, -1, i, 0, 0, true, false, i, true));
        }
        return list;
    }

    private static MiniMenuEntryInner top(List<MiniMenuEntryInner> menu) {
        return menu.get(menu.size() - 1);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
