import rs2.client.event.keyboard.KeyLog;
import rs2.client.event.keyboard.KeyboardMonitor;
import rs2.client.event.mouse.MouseLog;
import rs2.client.event.mouse.MouseMonitor;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JSpinner;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Headless checks of the RSPS information overlays (RspsHud*, RspsSidebar, RspsOverlayLayout): payload decoding, every
 * RuneLite setting's effect on what is shown, the Ground Items label lifecycle over the client's own ground-item state
 * (no ghost labels), the right-click menu helpers, movable panels, and the 78 Plugins sidebar (switches and settings send
 * the right commands). Drawing itself needs a toolkit and is checked in the client (hudtour screenshots).
 */
public final class RspsHudRegressionTest {
    private static int assertions;

    private static final String CFG_DEFAULTS = "cfg|grounditems.priceDisplayMode=GE;grounditems.groundItemTimers=SECONDS;grounditems.hideUnderValue=0;"
        + "grounditems.showHighlightedOnly=false;grounditems.ownershipFilterMode=ALL;grounditems.itemHighlightMode=BOTH;grounditems.menuHighlightMode=NAME;"
        + "grounditems.highlightValueCalculation=HIGHEST;grounditems.dontHideUntradeables=true";

    public static void main(String[] args) {
        // Every section runs even when an earlier one fails (night run 2026-10-12: the known red ground-items label check
        // stopped the run before the overlay layout and Deadman HUD checks, so those had not run since). Still red overall.
        // Arguments = section names to run only those (A30 2026-10-15: :runescape:deadmanHudRegression runs the two Deadman HUD
        // sections on their own, so their result is not hidden behind the known red T16 / N18 checks). No arguments = all.
        java.util.Map<String, Runnable> sections = new java.util.LinkedHashMap<String, Runnable>();
        sections.put("values", RspsHudRegressionTest::values);
        sections.put("config", RspsHudRegressionTest::config);
        sections.put("countdowns", RspsHudRegressionTest::countdowns);
        sections.put("groundItems", RspsHudRegressionTest::groundItems);
        sections.put("groundSettings", RspsHudRegressionTest::groundSettings);
        sections.put("menu", RspsHudRegressionTest::menu);
        sections.put("boosts", RspsHudRegressionTest::boosts);
        sections.put("lootBeams", RspsHudRegressionTest::lootBeams);
        sections.put("timers", RspsHudRegressionTest::timers);
        sections.put("opponent", RspsHudRegressionTest::opponent);
        sections.put("layout", RspsHudRegressionTest::layout);
        sections.put("specialAttackTooltip", RspsHudRegressionTest::specialAttackTooltip);
        sections.put("deadmanHudPerMode", RspsHudRegressionTest::deadmanHudPerMode);
        sections.put("deadmanHudClearOfChat", RspsHudRegressionTest::deadmanHudClearOfChat);
        sections.put("deadmanHudOsrsSpot", RspsHudRegressionTest::deadmanHudOsrsSpot);
        sections.put("sidebar", RspsHudRegressionTest::sidebar);
        sections.put("crowdedGround", RspsHudRegressionTest::crowdedGround);
        sections.put("lootTracker", RspsHudRegressionTest::lootTracker);
        sections.put("minimapPlugin", RspsHudRegressionTest::minimapPlugin);
        sections.put("runeliteOrder", RspsHudRegressionTest::runeliteOrder);
        sections.put("xpLogoutPause", RspsHudRegressionTest::xpLogoutPause);
        sections.put("chatbox", RspsHudRegressionTest::chatbox);
        sections.put("slayerWeakness", RspsHudRegressionTest::slayerWeakness);
        sections.put("itemChargeInfoboxes", RspsHudRegressionTest::itemChargeInfoboxes);
        sections.put("slayerTaskIcon", RspsHudRegressionTest::slayerTaskIcon);
        sections.put("npcTagColourStyle", RspsHudRegressionTest::npcTagColourStyle);
        sections.put("npcRespawnTimer", RspsHudRegressionTest::npcRespawnTimer);
        java.util.List<String> only = java.util.Arrays.asList(args);
        for (String name : only) {
            if (!sections.containsKey(name)) {
                throw new AssertionError("unknown section " + name + ", known: " + sections.keySet());
            }
        }
        java.util.List<String> failures = new java.util.ArrayList<String>();
        for (java.util.Map.Entry<String, Runnable> section : sections.entrySet()) {
            if (!only.isEmpty() && !only.contains(section.getKey())) {
                continue;
            }
            System.out.println("section " + section.getKey());
            try {
                section.getValue().run();
            } catch (AssertionError failure) {
                failures.add(failure.getMessage());
                System.out.println("FAILED: " + failure.getMessage());
            }
        }
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + " section(s) failed: " + failures);
        }
        System.out.println("RSPS HUD regression checks passed: " + assertions);
    }

    private static void values() {
        check(RspsHud.formatValue(2_400_000L).equals("2.4M"), "2,400,000 -> 2.4M (owner example)");
        check(RspsHud.formatValue(18_400L).equals("18.4K"), "18,400 -> 18.4K (owner example)");
        check(RspsHud.formatValue(4_800L).equals("4.8K"), "4,800 -> 4.8K (owner example)");
        check(RspsHud.formatValue(999L).equals("999"), "below 1,000 the exact number");
        check(RspsHud.formatValue(150_000L).equals("150K"), "100K and up without a decimal");
        check(RspsHud.formatValue(2_000_000_000L).equals("2B"), "billions");
    }

    private static void config() {
        RspsHudConfig.resetToDefaults();
        int ground = 0;
        for (RspsHudConfig.Setting s : RspsHudConfig.SETTINGS) {
            if (s.plugin.equals("grounditems")) {
                ground++;
            }
        }
        check(ground == 35, "Ground Items offers all 35 RuneLite config items (the other 2 of its 37 annotations are list setters): " + ground);
        check(RspsHudConfig.is("grounditems.priceDisplayMode", "GE") && RspsHudConfig.integer("grounditems.lowValuePrice") == 20000, "defaults before the push");
        RspsHud.handle("cfg|grounditems.lowValuePrice=30;grounditems.mediumValuePrice=40;grounditems.highValuePrice=50;grounditems.insaneValuePrice=60;grounditems.highValueColor=000003");
        check(RspsHudConfig.tier(55L) == RspsHudConfig.TIER_HIGH && RspsHudConfig.tierColour(RspsHudConfig.TIER_HIGH) == 0xFF000003, "tiers and colours from the push");
        check(RspsHudConfig.tier(5L) == RspsHudConfig.TIER_NONE && RspsHudConfig.tierColour(0) == 0xFFFFFFFF, "below the first tier: default colour");
        check(RspsHudConfig.tierSetting("grounditems.notifyTier") == Integer.MAX_VALUE, "notify tier OFF reaches nothing");
        RspsHud.handle("hl|clear");
        RspsHud.handle("hl|add|dragon*,shark");
        check(RspsHudConfig.isHighlighted("Dragon dagger(p++)") && RspsHudConfig.isHighlighted("Shark") && !RspsHudConfig.isHighlighted("Sharks"), "wildcards, whole-name match");
        check(RspsHudConfig.names(false).size() == 2, "list names kept for the sidebar");
        RspsHud.handle("hl|clear");
        check(RspsHudConfig.hotkeyCode() == 86, "hotkey Alt = client key 86");
        RspsHud.handle("cfg|grounditems.hotkey=SHIFT");
        check(RspsHudConfig.hotkeyCode() == 81, "hotkey Shift = 81");
        RspsHud.handle("garbage|x|y");
        RspsHud.handle("tmr|not-a-number");
        RspsHudConfig.resetToDefaults();
        check(true, "malformed payloads are ignored");
    }

    private static void countdowns() {
        check(RspsHud.endTime(0) == -1L && RspsHud.endTime(-1) == -1L, "no countdown for 0 / -1 ticks");
        long end = RspsHud.endTime(100);
        check(Math.abs(end - (RspsHud.now() + 100 * RspsHud.TICK_MS)) < 50L, "100 ticks = 60 seconds");
        check(RspsHud.countdown(RspsHud.now() + 60_000L).equals("1:00"), "60 s shows 1:00 (RuneLite Timer %d:%02d)");
        check(RspsHud.countdown(RspsHud.now() - 5_000L).equals("0:00"), "never below 0:00");
    }

    private static final IntFunction<String> NAMES = new IntFunction<String>() {
        @Override
        public String apply(int id) {
            switch (id) {
                case 4151: return "Abyssal whip";
                case 995: return "Coins";
                case 536: return "Dragon bones";
                case 385: return "Shark";
                case 6570: return "Fire cape";
                default: return "Item " + id;
            }
        }
    };

    private static ObjStack stack(int level, int x, int z, int[][] entries) {
        ObjStack stack = new ObjStack();
        for (int[] e : entries) {
            stack.objs.addLast(new ObjStackEntry(e[0], e[1]));
        }
        Static497.objStacks.put(((long) level << 28) | ((long) z << 14) | x, stack);
        return stack;
    }

    private static List<String> labels() {
        RspsHudGroundItems.rebuild(NAMES);
        return RspsHudGroundItems.describe();
    }

    private static void freshGround() {
        Static497.objStacks.clear();
        RspsHud.reset();
        RspsHudConfig.resetToDefaults();
    }

    private static RspsLootBeams.Resolution beam(int x, int z) {
        labels();
        return RspsHudGroundItems.beams().get((long) z << 14 | x);
    }

    /** SPELER-20261212-5: which beam a tile gets (Loot Beams Deluxe TierResolver / RuneLite Ground Items) and its colours. */
    private static void lootBeams() {
        freshGround();
        stack(0, 3200, 3200, new int[][]{{4151, 1}});
        stack(0, 3201, 3200, new int[][]{{385, 1}});
        RspsHud.handle("gi|0,3200,3200,4151,180,2400000,72000,4;0,3201,3200,385,180,800,120,2");
        check(beam(3200, 3200).recipe == RspsBeamRecipe.GROUND_MODERN && beam(3201, 3200) == null, "Ground Items: Modern beam from the High tier, none for a shark");
        RspsHud.handle("cfg|grounditems.lootbeamStyle=LIGHT");
        check(beam(3200, 3200).recipe == RspsBeamRecipe.GROUND_LIGHT, "Ground Items: Light");

        RspsHud.handle("cfg|lootbeamsdeluxe.enabled=true");
        check(RspsLootBeams.active(), "Loot Beams Deluxe on");
        RspsLootBeams.Resolution r = beam(3200, 3200);
        check(r.recipe == RspsBeamRecipe.STYLES[1] && (r.primary & 0xFFFFFF) == 0xFFB000 && (r.secondary & 0xFFFFFF) == 0xFFD066 && r.fanfare == null,
            "2.4M = tier 4 (1M), default style Modern, no fanfare by default");
        RspsHud.handle("cfg|lootbeamsdeluxe.tier4Style=KREE_TORNADO;lootbeamsdeluxe.tier4Fanfare=YAMA_METEOR");
        r = beam(3200, 3200);
        check(r.recipe == RspsBeamRecipe.STYLES[11] && r.fanfare == RspsBeamRecipe.FANFARES[5], "own style and fanfare per tier");
        RspsHud.handle("cfg|lootbeamsdeluxe.priceMode=HIGH_ALCHEMY");
        check((beam(3200, 3200).primary & 0xFFFFFF) == 0x66B2FF, "High Alchemy: 72K = tier 1");
        RspsHud.handle("cfg|lootbeamsdeluxe.priceMode=HIGHEST;lootbeamsdeluxe.ownershipFilter=DROPS");
        check(beam(3200, 3200) == null, "ownership Drops: not somebody else's whip");
        RspsHud.handle("cfg|lootbeamsdeluxe.ownershipFilter=ALL;grounditems.ownershipFilterMode=DROPS");
        check(beam(3200, 3200) != null, "ownership All does not follow Ground Items");
        RspsHud.handle("cfg|lootbeamsdeluxe.ownershipFilter=SYNC");
        check(beam(3200, 3200) == null, "ownership Ground Items follows it");
        RspsHud.handle("cfg|grounditems.ownershipFilterMode=ALL");
        RspsHud.handle("hide|add|abyssal*");
        check(beam(3200, 3200) == null, "hidden in Ground Items = no beam");
        RspsHud.handle("hl|add|abyssal whip");
        r = beam(3200, 3200);
        check(r != null && r.primary == RspsLootBeams.highlight().primary, "an exact highlight beats a hidden wildcard");
        RspsHud.handle("cfg|lootbeamsdeluxe.syncGroundItems=false");
        check((beam(3200, 3200).primary & 0xFFFFFF) == 0xFFB000, "lists not synced: tier 4 again");
        RspsHud.handle("hl|clear");
        RspsHud.handle("hide|clear");

        // RuneLite JagexColor.rgbToHSL: pure red = hue 0, full saturation, half luminance.
        check(RspsBeamRecipe.rgbToHSL(0xFF0000) == RspsBeamRecipe.packHSL(1, 7, 64) || RspsBeamRecipe.rgbToHSL(0xFF0000) == RspsBeamRecipe.packHSL(0, 7, 64),
            "red: " + RspsBeamRecipe.rgbToHSL(0xFF0000));
        check(RspsBeamRecipe.rgbToHSL(0xFFFFFF) == RspsBeamRecipe.packHSL(0, 0, 127), "white: " + RspsBeamRecipe.rgbToHSL(0xFFFFFF));
        check(RspsBeamRecipe.STYLES.length == RspsLootBeams.STYLES.length && RspsBeamRecipe.FANFARES.length == RspsLootBeams.FANFARES.length
            && RspsLootBeams.STYLES.length == RspsLootBeams.STYLE_NAMES.length && RspsLootBeams.FANFARES.length == RspsLootBeams.FANFARE_NAMES.length,
            "every style and fanfare has its recipe and name");
        for (RspsBeamRecipe[] list : new RspsBeamRecipe[][]{RspsBeamRecipe.STYLES, RspsBeamRecipe.FANFARES}) {
            for (RspsBeamRecipe recipe : list) {
                check(RspsBeamRecipe.spot(recipe.modelId) >= RspsBeamRecipe.FIRST_SPOT, "model " + recipe.modelId + " is in the import batch");
                for (int extra : recipe.extraModelIds) {
                    check(RspsBeamRecipe.spot(extra) >= RspsBeamRecipe.FIRST_SPOT, "extra model " + extra + " is in the import batch");
                }
            }
        }
        freshGround();
    }

    private static void groundItems() {
        freshGround();
        RspsHud.handle("hide|add|*bones");
        ObjStack a = stack(0, 3200, 3200, new int[][]{{4151, 1}, {385, 1}, {385, 1}, {385, 1}, {536, 1}});
        ObjStack b = stack(0, 3201, 3200, new int[][]{{995, 150}});
        RspsHud.handle("gi|0,3200,3200,4151,180,2400000,72000,0;0,3200,3200,385,50,800,120,0;0,3201,3200,995,90,1,0,0;0,3200,3200,536,-1,2000,1,0");
        check(RspsHudGroundItems.isDirty(), "a server entry marks its tile");
        List<String> l = labels();
        check(l.contains("0,3200,3200 0 Abyssal whip (2.4M gp) #ffff9600 beam"), "whip: name, GE price, high tier colour, lowest row, a lootbeam (RuneLite default: High tier): " + l);
        // RuneLite parity (d2c87280, owner 2026-10-09): one label "Name (qty)" for the merged stack, as RuneLite GroundItemsOverlay.
        check(l.contains("0,3200,3200 1 Shark (3) (2.4K gp) #ffffffff"), "three separate sharks are one (3) label with the stack value: " + l);
        check(l.contains("0,3201,3200 0 Coins (150) #ffffffff"), "coins: quantity, no price (RuneLite shows none for coins): " + l);
        check(joined(l).contains("Dragon bones") && joined(l).contains("#ff808080 hidden"), "hidden (*bones) is kept as a hidden label in the hidden colour (drawn only with the hotkey): " + l);

        RspsHud.handle("hl|add|shark");
        // CLIENT-HUD-TEST-ROOD (30-11): the merged-stack label is "Name (qty)" since the RuneLite parity (d2c87280), as asserted above.
        check(labels().contains("0,3200,3200 1 Shark (3) (2.4K gp) #ffaa00ff"), "highlighted colour: " + labels());
        RspsHud.handle("hl|clear");

        // Partial pickup of the group: one shark leaves (OBJ_DEL), the label becomes x2.
        for (ObjStackEntry e = (ObjStackEntry) a.objs.first(); e != null; e = (ObjStackEntry) a.objs.next()) {
            if (e.id == 385) {
                e.unlink();
                break;
            }
        }
        RspsHudGroundItems.markTile(0, 3200, 3200);
        check(labels().contains("0,3200,3200 2 Shark (2) (1.6K gp) #ffffffff"), "partial pickup: (2), now below the 2K bones: " + labels());
        ((ObjStackEntry) b.objs.first()).count = 40;
        RspsHudGroundItems.markTile(0, 3201, 3200);
        check(labels().contains("0,3201,3200 0 Coins (40) #ffffffff"), "quantity change: " + labels());
        b.unlink();
        RspsHud.handle("gi|0,3201,3200,995,-2,0,0,0");
        check(!joined(labels()).contains("Coins") && !RspsHudGroundItems.hasServerEntry(0, 3201, 3200, 995), "no ghost label or entry after a full pickup");
        a.unlink();
        RspsHudGroundItems.markTile(0, 3200, 3200);
        check(labels().isEmpty() && !RspsHudGroundItems.hasServerEntry(0, 3200, 3200, 4151), "no ghost label after a zone reset");
        stack(0, 3202, 3200, new int[][]{{4151, 1}});
        RspsHud.handle("gi|0,3202,3200,4151,100,2400000,72000,0");
        Static497.objStacks.clear();
        RspsHud.reset();
        check(labels().isEmpty() && !RspsHudGroundItems.hasServerEntry(0, 3202, 3200, 4151), "relog clears everything");
    }

    private static void groundSettings() {
        freshGround();
        stack(0, 3300, 3300, new int[][]{{4151, 1}});
        stack(0, 3301, 3300, new int[][]{{6570, 1}});
        stack(0, 3302, 3300, new int[][]{{385, 1}});
        // whip: GE 2.4M, HA 72K; fire cape: untradeable, GE 0, HA 0 (flag 1); shark (mine, private, fresh): GE 800 HA 120
        RspsHud.handle("gi|0,3300,3300,4151,180,2400000,72000,4;0,3301,3300,6570,180,0,0,1;0,3302,3300,385,180,800,120,26");
        RspsHud.handle("cfg|grounditems.priceDisplayMode=BOTH");
        check(labels().contains("0,3300,3300 0 Abyssal whip (GE: 2.4M gp) (HA: 72K gp) #ffff9600 beam"), "price display Both: " + labels());
        RspsHud.handle("cfg|grounditems.priceDisplayMode=HA");
        // RuneLite: a single price mode shows " (N gp)" without a label; only BOTH names GE / HA (d2c87280).
        check(labels().contains("0,3300,3300 0 Abyssal whip (72K gp) #ffff9600 beam"), "price display HA (the tier still uses the highest value): " + labels());
        RspsHud.handle("cfg|grounditems.highlightValueCalculation=HA");
        check(labels().contains("0,3300,3300 0 Abyssal whip (72K gp) #ff66b2ff"), "value calculation HA: 72K is the low tier: " + labels());
        RspsHud.handle("cfg|grounditems.priceDisplayMode=OFF;grounditems.highlightValueCalculation=HIGHEST");
        check(labels().contains("0,3300,3300 0 Abyssal whip #ffff9600 beam"), "price display Off");
        RspsHud.handle("cfg|grounditems.hideUnderValue=1000");
        String l = joined(labels());
        check(l.contains("Shark #ff808080 hidden") && l.contains("Fire cape #ffffffff") && !l.contains("Abyssal whip #ff808080"),
            "hide under 1000: the shark (800) goes, the untradeable fire cape stays (Do not hide untradeables): " + l);
        RspsHud.handle("cfg|grounditems.dontHideUntradeables=false");
        check(joined(labels()).contains("Fire cape #ff808080 hidden"), "untradeables hidden too when that is off");
        RspsHud.handle("cfg|grounditems.hideUnderValue=0;grounditems.dontHideUntradeables=true;grounditems.showHighlightedOnly=true");
        RspsHud.handle("hl|add|abyssal whip");
        l = joined(labels());
        check(l.contains("Abyssal whip #ffaa00ff") && l.contains("Shark #ff808080 hidden") && l.contains("Fire cape #ff808080 hidden"), "show highlighted items only: " + l);
        RspsHud.handle("hl|clear");
        RspsHud.handle("cfg|grounditems.showHighlightedOnly=false;grounditems.ownershipFilterMode=DROPS");
        l = joined(labels());
        check(l.contains("Shark") && !l.contains("Abyssal whip") && !l.contains("Fire cape"), "ownership Drops: only your own drops: " + l);
        RspsHud.handle("cfg|grounditems.ownershipFilterMode=ALL;grounditems.showLootbeamTier=HIGH");
        check(joined(labels()).contains("Abyssal whip #ffff9600 beam"), "lootbeam from the High tier");
        RspsHud.handle("cfg|grounditems.showLootbeamTier=OFF;grounditems.showLootbeamForHighlighted=true");
        RspsHud.handle("hl|add|shark");
        l = joined(labels());
        check(l.contains("Shark #ffaa00ff beam") && !l.contains("whip #ffff9600 beam"), "lootbeam for highlighted items only: " + l);

        // Notifications for your own fresh drops.
        freshGround();
        RspsHud.handle("cfg|grounditems.notifyHighlightedDrops=true");
        RspsHud.handle("hl|add|shark");
        RspsHud.lastNotification = null;
        stack(0, 3303, 3300, new int[][]{{385, 1}});
        RspsHud.handle("gi|0,3303,3300,385,200,800,120,18");
        labels();
        // CLIENT-HUD-TEST-ROOD (30-11): RuneLite GroundItemsPlugin.notifyHighlightedItem names the item (and quantity), no price.
        check("You received a highlighted drop: Shark".equals(RspsHud.lastNotification), "highlighted own drop notified: " + RspsHud.lastNotification);
        RspsHud.lastNotification = null;
        stack(0, 3304, 3300, new int[][]{{4151, 1}});
        RspsHud.handle("cfg|grounditems.notifyTier=HIGH");
        RspsHud.handle("gi|0,3304,3300,4151,200,2400000,72000,22");
        labels();
        // CLIENT-HUD-TEST-ROOD (30-11): RuneLite says "valuable drop" for a tier drop, again without a price.
        check("You received a valuable drop: Abyssal whip".equals(RspsHud.lastNotification), "tier drop notified: " + RspsHud.lastNotification);
        RspsHud.lastNotification = null;
        stack(0, 3305, 3300, new int[][]{{4151, 1}});
        RspsHud.handle("gi|0,3305,3300,4151,200,2400000,72000,20");
        labels();
        check(RspsHud.lastNotification == null, "someone else's drop is not notified");

        // Double tap of the hotkey toggles hide-all.
        RspsHudGroundItems.keyPressed(86, 1000L);
        RspsHudGroundItems.keyPressed(86, 1100L);
        check(RspsHudGroundItems.hideAll(), "double tap within 250 ms hides everything");
        RspsHudGroundItems.keyPressed(86, 5000L);
        RspsHudGroundItems.keyPressed(86, 5600L);
        check(RspsHudGroundItems.hideAll(), "two taps 600 ms apart are no double tap");
        RspsHudGroundItems.keyPressed(86, 5700L);
        check(!RspsHudGroundItems.hideAll(), "the next double tap shows them again");
        freshGround();
    }

    private static void menu() {
        freshGround();
        stack(0, 3400, 3400, new int[][]{{4151, 1}, {995, 25000}, {536, 1}});
        RspsHud.handle("gi|0,3400,3400,4151,180,2400000,72000,0;0,3400,3400,995,180,1,0,0;0,3400,3400,536,180,2000,1,0");
        RspsHud.handle("hide|add|dragon bones");
        labels();
        check(RspsHudGroundItems.menuTarget(0, 3400, 3400, 4151, "Abyssal whip", 1, 1).equals("<col=ff9600>Abyssal whip"), "menu name in the tier colour");
        check(RspsHudGroundItems.menuTarget(0, 3400, 3400, 995, "Coins", 25000, 1).equals("<col=66b2ff>Coins (25K)"), "menu quantity + low tier colour: "
            + RspsHudGroundItems.menuTarget(0, 3400, 3400, 995, "Coins", 25000, 1));
        check(RspsHudGroundItems.menuOption(0, 3400, 3400, 4151, "Take").equals("Take"), "menu highlight mode Name: the option keeps its colour");
        RspsHud.handle("cfg|grounditems.menuHighlightMode=BOTH");
        check(RspsHudGroundItems.menuOption(0, 3400, 3400, 4151, "Take").equals("<col=ff9600>Take"), "menu highlight mode Both colours the option too");
        check(RspsHudGroundItems.menuTarget(0, 3400, 3400, 536, "Dragon bones", 1, 1).equals("<col=ff9040>Dragon bones"), "a hidden item keeps the game colour ...");
        RspsHud.handle("cfg|grounditems.recolorMenuHiddenItems=true;grounditems.deprioritizeHiddenItems=true");
        check(RspsHudGroundItems.menuTarget(0, 3400, 3400, 536, "Dragon bones", 1, 1).equals("<col=808080>Dragon bones"), "... or the hidden colour with Recolor menu hidden items");
        check(RspsHudGroundItems.deprioritize(0, 3400, 3400, 536) && !RspsHudGroundItems.deprioritize(0, 3400, 3400, 4151), "only hidden items are deprioritised");
        RspsHud.handle("cfg|grounditems.showMenuItemQuantities=false;grounditems.itemHighlightMode=OVERLAY");
        check(RspsHudGroundItems.menuTarget(0, 3400, 3400, 995, "Coins", 25000, 3).equals("<col=ff9040>Coins x 3"), "no quantity, no menu colours in Overlay mode, collapsed count: "
            + RspsHudGroundItems.menuTarget(0, 3400, 3400, 995, "Coins", 25000, 3));
        RspsHud.handle("cfg|grounditems.collapseEntries=true");
        check(RspsHudGroundItems.collapse(), "collapse entries switch");
        freshGround();
    }

    private static void boosts() {
        RspsHudConfig.resetToDefaults();
        RspsHud.reset();
        int[] cur = Static581.statLevels;
        int[] base = Static498.statBaseLevels;
        for (int i = 0; i < 25; i++) {
            cur[i] = 99;
            base[i] = 99;
        }
        cur[0] = 118;
        cur[1] = 77;
        cur[14] = 104;
        RspsHud.handle("boost|50|20|70");
        check(RspsHudBoosts.displayed().length == 5, "Display boosts: Combat = the five combat stats");
        check(RspsHudBoosts.text(0, true).equals("118/99") && RspsHudBoosts.colour(19) == RspsHudBoosts.BOOSTED && RspsHudBoosts.colour(-22) == RspsHudBoosts.DRAINED,
            "absolute text and RuneLite colours");
        RspsHud.handle("cfg|boosts.relativeBoost=true;boosts.boostThreshold=20");
        check(RspsHudBoosts.text(0, true).equals("+19") && RspsHudBoosts.text(1, false).equals("-22"), "relative boosts");
        check(RspsHudBoosts.colour(19) == RspsHudBoosts.NEAR_THRESHOLD, "a boost at or under the threshold is yellow");
        // Seconds are truncated like RuneLite (d2c87280): 50 / 20 cycles at 0.6 s = 30 / 12 s -> 29 / 11 shown once a cycle has passed.
        // NACHT 06-12: within the same millisecond no time has passed yet and 30 / 12 is just as right (was flaky on a fast run).
        int nb = RspsHudBoosts.nextBuffSeconds();
        int nd = RspsHudBoosts.nextDebuffSeconds();
        check((nb == 29 || nb == 30) && (nd == 11 || nd == 12), "next change seconds from the server cycles (BOOSTED mode): " + RspsHudBoosts.nextBuffSeconds() + "/" + RspsHudBoosts.nextDebuffSeconds());
        RspsHud.handle("cfg|boosts.displayNextBuffChange=NEVER;boosts.displayNextDebuffChange=NEVER");
        check(RspsHudBoosts.nextBuffSeconds() == -1 && RspsHudBoosts.nextDebuffSeconds() == -1, "NEVER hides both");
        RspsHud.handle("cfg|boosts.displayBoosts=NON_COMBAT;boosts.displayNextBuffChange=BOOSTED");
        // NACHT 08-12: same as above - within the same millisecond 42 is just as right as 41 (flaky on a fast run).
        int nc = RspsHudBoosts.nextBuffSeconds();
        check(nc == 41 || nc == 42, "non-combat boosts use the non-combat cycle (Mining +5), truncated: " + nc);
        cur[14] = 99;
        check(RspsHudBoosts.nextBuffSeconds() == -1, "BOOSTED: nothing boosted, nothing shown");
        RspsHud.handle("cfg|boosts.displayNextBuffChange=ALWAYS");
        // CLIENT-HUD-TEST-ROOD (30-11): truncated like the other cycle seconds (d2c87280): 42 -> 41 once a cycle has passed.
        int na = RspsHudBoosts.nextBuffSeconds();
        check(na == 41 || na == 42, "ALWAYS: shown with nothing boosted: " + na);
        RspsHud.handle("cfg|boosts.displayBoosts=COMBAT;boosts.displayInfoboxes=true;boosts.displayNextDebuffChange=BOOSTED");
        RspsInfoBoxes.clear();
        RspsHudBoosts.addInfoboxes();
        check(RspsInfoBoxes.count() == 4, "infoboxes: attack, defence, the restore arrow and the drop arrow: " + RspsInfoBoxes.count());
        RspsHud.handle("cfg|boosts.displayPanel=false");
        check(RspsHudBoosts.height() == 0, "Display panel off: no panel");
        RspsHud.handle("cfg|boosts.displayPanel=true;boosts.displayNextBuffChange=NEVER;boosts.displayNextDebuffChange=NEVER");
        check(RspsHudBoosts.height() == 4 + 2 * 16 + 4, "panel: two changed stats, RuneLite's 4 px border and 16 px lines");
        // Threshold notification: a boost draining to the threshold.
        RspsHud.handle("cfg|boosts.notifyOnBoost=true;boosts.boostThreshold=18");
        RspsHud.lastNotification = null;
        RspsHudBoosts.checkThreshold();
        cur[0] = 117;
        RspsHudBoosts.checkThreshold();
        check("Attack level is getting low!".equals(RspsHud.lastNotification), "threshold notification: " + RspsHud.lastNotification);
        for (int i = 0; i < 25; i++) {
            cur[i] = 1;
            base[i] = 1;
        }
        RspsHudConfig.resetToDefaults();
    }

    private static void timers() {
        RspsHud.reset();
        RspsHudConfig.resetToDefaults();
        RspsHud.handle("tmr|1|50|500|0");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 3, "vengeance active, cooldown and teleblock infoboxes");
        RspsHud.handle("cfg|timers.showTeleblock=false;timers.showVengeanceActive=false");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 1, "each timer switchable");
        RspsHud.handle("tmr|0|0|0|20");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 1 && RspsHudTimers.showing(2), "a freeze");
        // Damage over time (2026-09-30): venom with its next damage and countdown, antivenom immunity, three burn stacks.
        RspsHud.handle("tmr|0|0|0|0|2|20|15|0|100|3|2|0");
        check(RspsHudTimers.dot() == 2 && RspsHudTimers.dotDamage() == 20 && RspsHudTimers.burns() == 3, "venom 20 + 3 burn stacks");
        check(RspsHudTimers.showing(3) && RspsHudTimers.showing(5) && RspsHudTimers.showing(6), "venom, antivenom and burn countdowns");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 3, "venom, burn and antivenom infoboxes: " + RspsInfoBoxes.count());
        RspsHud.handle("cfg|timers.showPoison=false;timers.showBurnDamageNextHit=false;timers.showAntipoison=false");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 0, "poison / burn / antipoison switchable");
        RspsHud.handle("tmr|0|0|0|0|0|0|0|0|0|0|0|0");
        check(RspsHudTimers.dot() == 0 && RspsHudTimers.burns() == 0, "cleared by the server");
        // SPELLBOOK-FILTER-OSRS/09: fields 12-14 (home teleport, minigame teleport, Magic Imbue) and the Vengeance cooldown fade spells.
        check(RspsHudTimers.recasting() == 0, "a message without the fields: nothing fades");
        RspsHud.handle("tmr|0|0|0|0|0|0|0|0|0|0|0|0|3000|0|0");
        check(RspsHudTimers.recasting() == RspsHudTimers.RECAST_HOME, "home teleport cooldown");
        RspsHud.handle("tmr|0|50|0|0|0|0|0|0|0|0|0|0|0|2000|1");
        check(RspsHudTimers.recasting() == (RspsHudTimers.RECAST_VENGEANCE | RspsHudTimers.RECAST_MINIGAME | RspsHudTimers.RECAST_IMBUE), "vengeance, minigame teleport, imbue");
        // RUNELITE-GELIJK-1212/13: the freeze box shows the spell, an unnamed freeze Ice Barrage.
        RspsHud.handle("tmr|0|0|0|8|0|0|0|0|0|0|0|0|0|0|0|319");
        check(RspsHudTimers.freezeKind() == 0, "bind");
        RspsHud.handle("tmr|0|0|0|8|0|0|0|0|0|0|0|0|0|0|0|0");
        check(RspsHudTimers.freezeKind() == 6, "another freeze: ice barrage");
        // Teleport cooldown timers and the buf payload: one box per active buff, each with its own setting, gone when not named.
        RspsHud.handle("tmr|0|0|0|0|0|0|0|0|0|0|0|0|3000|2000|0|0");
        RspsHud.handle("buf|sta:200;af:600;ovl:500;salt:800;tzh:101;burn:27;unknown:5");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 8, "two teleports, four countdowns, the Fight Caves clock and the burn damage: " + RspsInfoBoxes.count());
        check(RspsBuffTimers.showing("sta") && !RspsBuffTimers.showing("saf"), "stamina runs, super antifire does not");
        check("61:05".equals(RspsBuffTimers.elapsed(3_665_000L, false)) && "01:01:05".equals(RspsBuffTimers.elapsed(3_665_000L, true)), "ElapsedTimer formats");
        RspsHud.handle("cfg|timers.showOverload=false;timers.showHomeMinigameTeleports=false;timers.showBurnDamageAccumulated=false");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 3, "overload (with smelling salts), teleports and burn off: " + RspsInfoBoxes.count());
        RspsHud.handle("buf|");
        RspsInfoBoxes.clear();
        RspsHudTimers.addInfoboxes();
        check(RspsInfoBoxes.count() == 0, "nothing named: nothing left");
        RspsHudConfig.resetToDefaults();
        RspsHud.reset();
    }

    private static void opponent() {
        RspsHudConfig.resetToDefaults();
        RspsHud.handle("opp|n|5|170|20|30");
        check(RspsHudOpponent.healthText().equals("20/30"), "Hitpoints style: " + RspsHudOpponent.healthText());
        RspsHud.handle("cfg|opponent.hitpointsDisplayStyle=PERCENTAGE");
        // RuneLite OpponentInfoOverlay: one decimal in Percentage style (d2c87280).
        check(RspsHudOpponent.healthText().equals("66.7%"), "Percentage style: " + RspsHudOpponent.healthText());
        RspsHud.handle("cfg|opponent.hitpointsDisplayStyle=BOTH");
        check(RspsHudOpponent.healthText().equals("20/30 (66.7%)"), "Both style: " + RspsHudOpponent.healthText());
        RspsHud.handle("opp|p|3|128");
        check(RspsHudOpponent.healthText().equals("50.2%"), "a player: one-decimal percentage from the 128/255 hit-mask ratio");
        RspsHud.handle("opp|none");
        opponentIdentity();
        RspsHudConfig.resetToDefaults();
    }

    /** N601: a boss's slot is immediately reused by Osmumten; the held panel must retain the boss Actor. */
    private static void opponentIdentity() {
        try {
            NPCEntity boss = hudActor(NPCEntity.class);
            boss.slot = 5; boss.name = "Kephri"; boss.combatLevel = 341; boss.target = -1;
            boss.type = new com.jagex.game.runetek6.config.npctype.NPCType();
            NPCEntityNode bossNode = new NPCEntityNode(boss);
            NPCList.local.put(5L, bossNode);
            RspsHud.handle("opp|n|5|170|20|30");
            check(RspsHudOpponent.height() > 0 && opponentName().equals("Kephri"), "bind the actual boss Actor");
            // A removal and addition can share one NPC_INFO packet. Run the decoder's actual removal step first.
            NPCList.newSize = 1; NPCList.entities[0] = bossNode;
            NPCList.clock = 200; boss.cutsceneClock = 199;
            NPCList.removed = 1; NPCList.removalSlots[0] = 5;
            NPCList.removeNpcs();
            check(NPCList.local.get(5L) == null && NPCList.newSize == 0, "remove dead actor before a same-update slot addition");
            check(RspsHudOpponent.height() > 0 && opponentName().equals("Kephri"), "decoder removal preserves the held boss name");
            NPCEntity replacement = hudActor(NPCEntity.class);
            replacement.slot = 5; replacement.name = "Osmumten"; replacement.target = -1;
            NPCEntityNode replacementNode = new NPCEntityNode(replacement);
            NPCList.local.put(5L, replacementNode);
            check(RspsHudOpponent.height() > 0 && opponentName().equals("Kephri"), "slot reuse must not rename held boss health");
            check(RspsHudOpponent.menuTarget(replacement, "Attack", "Osmumten").equals("Osmumten"), "do not mark a different occupant as the opponent");
            RspsHud.handle("opp|n|5|170|20|30");
            check(RspsHudOpponent.height() > 0 && opponentName().equals("Osmumten"), "explicit new binding works even with identical index and health");
            replacement.name = "Elidinis' Warden";
            check(RspsHudOpponent.height() > 0 && opponentName().equals("Elidinis' Warden"), "transformations on the same Actor still update the name");
            replacement.name = "null";
            check(RspsHudOpponent.height() == 0, "unnamed Warden core form still hides the panel");
            replacementNode.unlink();
            RspsHud.handle("opp|none");

            PlayerEntity first = hudActor(PlayerEntity.class);
            first.displayName = "First"; first.combatLevel = 126;
            PlayerList.highResolutionPlayers[3] = first;
            RspsHud.handle("opp|p|3|128");
            check(RspsHudOpponent.playerIndex() == 3, "live player binding remains available to the PK HUD");
            PlayerEntity next = hudActor(PlayerEntity.class);
            next.displayName = "Next"; next.combatLevel = 126;
            PlayerList.highResolutionPlayers[3] = next;
            check(RspsHudOpponent.playerIndex() == -1 && RspsHudOpponent.playerRatio(next) == -1, "slot reuse must not attach held player health to a newcomer");
            check(RspsHudOpponent.height() > 0 && opponentName().equals("First"), "player hold also retains its Actor");
            RspsHud.handle("opp|p|3|128");
            check(RspsHudOpponent.playerIndex() == 3 && RspsHudOpponent.height() > 0 && opponentName().equals("Next"), "new player can explicitly rebind the recycled slot");
            PlayerList.highResolutionPlayers[3] = null;
            RspsHudOpponent.reset();
            check(RspsHudOpponent.height() == 0, "relog/reset clears the retained Actor");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static String opponentName() throws ReflectiveOperationException {
        java.lang.reflect.Field field = RspsHudOpponent.class.getDeclaredField("name");
        field.setAccessible(true);
        return (String) field.get(null);
    }

    private static <T> T hudActor(Class<T> type) throws ReflectiveOperationException {
        // These checks need only actor identity/name. Avoid unrelated scene/animator bootstrap, as in RspsRoofFloodRegressionTest.
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
    }

    // ---- movable panels (Alt + drag) ----------------------------------------------------------------------------------

    private static final class Keys extends KeyboardMonitor {
        boolean alt;
        @Override public KeyLog removeFirstRecorded() { return null; }
        @Override public boolean isPressed(int keyCode) { return alt && keyCode == RspsOverlayLayout.KEY_ALT; }
        @Override public void record() { }
        @Override public void remove() { }
    }

    private static final class Mouse extends MouseMonitor {
        int x;
        int y;
        boolean left;
        @Override public void record() { }
        @Override public boolean isLeftDown() { return left; }
        @Override public boolean isRightDown() { return false; }
        @Override public boolean isMiddleDown() { return false; }
        @Override public void remove() { }
        @Override public MouseLog removeFirstLog() { return null; }
        @Override public int getRecordedX() { return x; }
        @Override public int getRecordedY() { return y; }
    }

    private static MouseLog press(final int type, final int x, final int y) {
        return new MouseLog() {
            @Override public int getType() { return type; }
            @Override public int getX() { return x; }
            @Override public int getExtra() { return 1; }
            @Override public int getY() { return y; }
            @Override public long getTime() { return 0L; }
        };
    }

    private static void layout() {
        try {
            File dir = Files.createTempDirectory("rsps-overlays").toFile();
            System.setProperty("rsps.preferencesDir", dir.getAbsolutePath());
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        RspsOverlayLayout.reloadForTest();
        Keys keys = new Keys();
        Mouse mouse = new Mouse();
        KeyboardMonitor.instance = keys;
        MouseMonitor.instance = mouse;
        int[] at = RspsOverlayLayout.place("boosts", 4, 30, 129, 100, 0, 0, 800, 600);
        check(at[0] == 4 && at[1] == 30, "unmoved panel: default spot");
        at = RspsOverlayLayout.place("far", 790, 590, 129, 100, 0, 0, 800, 600);
        check(at[0] == 671 && at[1] == 500, "a panel never leaves its area");
        check(!RspsOverlayLayout.mousePress(press(MouseLog.TYPE_PRESS_LEFT, 10, 40)), "no Alt: the click reaches the game");
        keys.alt = true;
        mouse.x = 10;
        mouse.y = 40;
        mouse.left = true;
        check(RspsOverlayLayout.mousePress(press(MouseLog.TYPE_PRESS_LEFT, 10, 40)), "Alt + press on a panel is taken");
        check(!RspsOverlayLayout.mousePress(press(MouseLog.TYPE_PRESS_LEFT, 500, 300)), "Alt + press on empty scene still reaches the game");
        mouse.x = 300;
        mouse.y = 200;
        RspsOverlayLayout.tick();
        at = RspsOverlayLayout.place("boosts", 4, 30, 129, 100, 0, 0, 800, 600);
        check(at[0] == 294 && at[1] == 190, "while dragging the panel follows the mouse: " + at[0] + "," + at[1]);
        mouse.left = false;
        RspsOverlayLayout.tick();
        check(RspsOverlayLayout.isMoved("boosts") && RspsOverlayLayout.file().isFile(), "released: kept and saved");
        RspsOverlayLayout.reloadForTest();
        at = RspsOverlayLayout.place("boosts", 4, 30, 129, 100, 0, 0, 800, 600);
        check(at[0] == 294 && at[1] == 190, "position survives a restart");
        at = RspsOverlayLayout.place("boosts", 4, 30, 129, 100, 0, 0, 300, 200);
        check(at[0] == 171 && at[1] == 100, "a smaller game view clamps the moved panel inside");
        at = RspsOverlayLayout.place("boosts", 4, 30, 129, 100, 0, 0, 800, 600);
        check(RspsOverlayLayout.mousePress(press(MouseLog.TYPE_PRESS_RIGHT, at[0] + 5, at[1] + 5)), "Alt + right-click on a panel is taken");
        at = RspsOverlayLayout.place("boosts", 4, 30, 129, 100, 0, 0, 800, 600);
        check(at[0] == 4 && at[1] == 30 && !RspsOverlayLayout.isMoved("boosts"), "Alt + right-click: back on the default spot");
        RspsOverlayLayout.dropForTest("boosts", 100, 100);
        RspsOverlayLayout.resetAll();
        check(!RspsOverlayLayout.isMoved("boosts"), "reset all positions");
        keys.alt = false;
    }

    /**
     * Owner A30 2026-10-11: the Deadman HUD's fixed-mode default is the owner's spot 427,249 (block top-left) for everyone,
     * each display mode keeps its own Alt-dragged spot, the owner's saved deadman=427,249 stays his fixed spot, and
     * Alt + right-click puts it back on the mode's default.
     */
    private static void deadmanHudPerMode() {
        try {
            File dir = Files.createTempDirectory("rsps-overlays-a30").toFile();
            System.setProperty("rsps.preferencesDir", dir.getAbsolutePath());
            java.nio.file.Files.write(new File(dir, "overlays.properties").toPath(), java.util.Arrays.asList(DeadmanSkullHud.layoutId(true) + "=427,249"));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        RspsOverlayLayout.reloadForTest();
        Keys keys = new Keys();
        Mouse mouse = new Mouse();
        KeyboardMonitor.instance = keys;
        MouseMonitor.instance = mouse;
        String fixed = DeadmanSkullHud.layoutId(true);
        String resizable = DeadmanSkullHud.layoutId(false);
        // N195 (10-22): new layout ids, so an old saved mid-screen spot is not used any more.
        check(fixed.equals("deadman.osrs") && !resizable.equals(fixed), "A30: fixed and resizable have their own keys: " + fixed + " / " + resizable);
        int[] at = RspsOverlayLayout.place(fixed, DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y, 90, 80, 0, 0, 765, 503);
        check(at[0] == 427 && at[1] == 249, "A30: the owner's saved fixed spot: " + at[0] + "," + at[1]);
        at = RspsOverlayLayout.place(resizable, 30, 600, 90, 80, 0, 0, 1200, 800);
        check(at[0] == 30 && at[1] == 600 && !RspsOverlayLayout.isMoved(resizable), "A30: resizable unmoved = its own (chatbox) default");
        // Drag the resizable HUD: the fixed spot does not move.
        RspsOverlayLayout.dropForTest(resizable, 500, 100);
        at = RspsOverlayLayout.place(fixed, DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y, 90, 80, 0, 0, 765, 503);
        check(at[0] == 427 && at[1] == 249, "A30: moving the resizable HUD leaves the fixed one alone");
        // Move the fixed HUD, then Alt + right-click: back on 427,249 (not above the chatbox).
        RspsOverlayLayout.dropForTest(fixed, 100, 100);
        at = RspsOverlayLayout.place(fixed, DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y, 90, 80, 0, 0, 765, 503);
        check(at[0] == 100 && at[1] == 100, "A30: Alt-drag in fixed is kept");
        keys.alt = true;
        check(RspsOverlayLayout.mousePress(press(MouseLog.TYPE_PRESS_RIGHT, 105, 105)), "A30: Alt + right-click on the HUD is taken");
        at = RspsOverlayLayout.place(fixed, DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y, 90, 80, 0, 0, 765, 503);
        check(at[0] == 427 && at[1] == 249, "A30: reset in fixed = 427,249: " + at[0] + "," + at[1]);
        // A fresh player (no file): fixed default 427,249.
        RspsOverlayLayout.resetAll();
        RspsOverlayLayout.reloadForTest();
        at = RspsOverlayLayout.place(fixed, DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y, 90, 80, 0, 0, 765, 503);
        check(at[0] == 427 && at[1] == 249, "A30: a new player starts on 427,249 in fixed");
        keys.alt = false;
    }

    /** The fixed gameframe's chatbox pane (548:192) on the 765x503 fixed canvas, as the client lays it out. */
    private static final java.awt.Rectangle FIXED_CHAT = new java.awt.Rectangle(0, 338, 519, 165);

    /**
     * A30 round 2 (Keurmeester FAIL 2026-10-15): in fixed mode the Deadman HUD block grows down from its top-left, so a
     * skull timer, "Protected m:ss", the emblem rows or the gravestone timer ran over the chatbox (72x133 at 427,249 ends at
     * y 382, the chatbox starts at 338). Whole class: EVERY combination of rows, every plausible sprite height, the default
     * spot, the owner's saved 427,249, any other spot dragged in the game view - the block never reaches the chatbox, it
     * moves up only as far as needed (RuneLite OverlayRenderer.clampOverlayLocation: keep the overlay inside its parent
     * bounds), and a block that fits stays exactly on its spot. A spot the player dragged onto the chatbox is kept, and
     * resizable / fullscreen keep their chatbox anchor.
     */
    /** DMM-HUD-OSRS/04: OSRS pvp_icons_layout + toplevel 548:37 / 161:20 spots (cache 2686), per window mode and screen size. */
    private static void deadmanHudOsrsSpot() {
        int oldW = com.jagex.game.runetek6.client.GameShell.canvasWid;
        int oldH = com.jagex.game.runetek6.client.GameShell.canvasHei;
        try {
            // Fixed 765x503: 3D view 548:10 = 4,4 512x334; block right 0, bottom 40; combat icon 25x25 right 15, bottom 13.
            com.jagex.game.runetek6.client.GameShell.canvasWid = 765;
            com.jagex.game.runetek6.client.GameShell.canvasHei = 503;
            DeadmanSkullHud.viewX = 4; DeadmanSkullHud.viewY = 4; DeadmanSkullHud.viewWidth = 512; DeadmanSkullHud.viewHeight = 334;
            int[] s = DeadmanSkullHud.defaultSpot(true, null, 78, 73);
            check(s[0] == 438 && s[1] == 225, "OSRS fixed block 78x73 = 438,225: " + s[0] + "," + s[1]);
            int[] m = DeadmanSkullHud.multiSpot(true, 25, 25);
            check(m[0] == 476 && m[1] == 300, "OSRS fixed combat icon = 476,300: " + m[0] + "," + m[1]);
            int[] g = DeadmanSkullHud.graveSpot(true);
            check(g[0] == 473 && g[1] == 315, "OSRS fixed gravestone 548:40 = 473,315: " + g[0] + "," + g[1]);
            int[][] sizes = {{765, 503}, {1280, 720}, {1920, 1080}};
            for (int[] size : sizes) {
                com.jagex.game.runetek6.client.GameShell.canvasWid = size[0];
                com.jagex.game.runetek6.client.GameShell.canvasHei = size[1];
                DeadmanSkullHud.viewX = 0; DeadmanSkullHud.viewY = 0; DeadmanSkullHud.viewWidth = size[0]; DeadmanSkullHud.viewHeight = size[1];
                s = DeadmanSkullHud.defaultSpot(false, null, 78, 84);
                check(s[0] == size[0] - 29 - 78 && s[1] == 170, "OSRS resizable " + size[0] + "x" + size[1] + " block = right 29, top 170: " + s[0] + "," + s[1]);
                m = DeadmanSkullHud.multiSpot(false, 25, 25);
                check(m[0] == size[0] - 15 - 25 && m[1] == 170, "OSRS resizable combat icon = right 15, top 170: " + m[0] + "," + m[1]);
                g = DeadmanSkullHud.graveSpot(false);
                check(g[0] == size[0] - 76 - 30 && g[1] == 178, "OSRS resizable gravestone 161:21 = right 76, top 178: " + g[0] + "," + g[1]);
            }
        } finally {
            com.jagex.game.runetek6.client.GameShell.canvasWid = oldW;
            com.jagex.game.runetek6.client.GameShell.canvasHei = oldH;
            DeadmanSkullHud.viewWidth = 0;
            DeadmanSkullHud.viewHeight = 0;
        }
        // DMM-HUD-OSRS/05: the gravestone timer pulses red -> white -> red (tob_hud_nameflasher) and is OPAQUE (ARGB 0xFF......);
        // live 20261205-2213 drew it with alpha 0, so only the black shadow showed.
        for (long c = 0; c < 90; c++) {
            int col = DeadmanSkullHud.graveColourAt(c);
            check((col >>> 24) == 0xFF, "gravestone colour opaque at cycle " + c + ": " + Integer.toHexString(col));
            check(((col >> 16) & 0xFF) == 0xFF, "gravestone colour keeps full red at cycle " + c + ": " + Integer.toHexString(col));
        }
        check(DeadmanSkullHud.graveColourAt(0) == 0xFFFF0000, "cycle 0 = red: " + Integer.toHexString(DeadmanSkullHud.graveColourAt(0)));
        check(DeadmanSkullHud.graveColourAt(45) == 0xFFFFFFFF, "cycle 45 = white: " + Integer.toHexString(DeadmanSkullHud.graveColourAt(45)));
    }

    private static void deadmanHudClearOfChat() {
        File dir;
        try {
            dir = Files.createTempDirectory("rsps-overlays-a30-chat").toFile();
            System.setProperty("rsps.preferencesDir", dir.getAbsolutePath());
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        RspsOverlayLayout.reloadForTest();
        KeyboardMonitor.instance = new Keys();
        MouseMonitor.instance = new Mouse();
        int chatTop = FIXED_CHAT.y;
        int[][] spots = {
            {DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y, 0},  // fresh player / after Alt + right-click
            {427, 249, 1},                                                          // the owner's own saved spot
            {100, 300, 1},                                                          // dragged low in the game view
            {300, 10, 1},                                                           // dragged to the top
        };
        int[] spriteHeights = {0, 12, 19, 20, 25, 32};
        int combinations = 0;
        for (int[] spot : spots) {
            if (spot[2] == 1) {
                write(dir, DeadmanSkullHud.layoutId(true) + "=" + spot[0] + "," + spot[1]);
            } else {
                write(dir, "# none");
            }
            RspsOverlayLayout.reloadForTest();
            for (int rows = 0; rows < 32; rows++) {
                for (int skull : spriteHeights) {
                    for (int grave : spriteHeights) {
                        for (int swords : new int[] {0, 28}) {
                            int height = swords + DeadmanSkullHud.zoneHeight((rows & 1) != 0)
                                + ((rows & 2) != 0 ? DeadmanSkullHud.timerRowHeight(skull) : 0)
                                + ((rows & 4) != 0 ? DeadmanSkullHud.graceRowHeight() : 0)
                                + ((rows & 8) != 0 ? DeadmanSkullHud.emblemRowHeight() : 0)
                                + ((rows & 16) != 0 ? DeadmanSkullHud.graveRowHeight(grave) : 0);
                            int[] at = DeadmanSkullHud.placeBlock(true, DeadmanSkullHud.FIXED_DEFAULT_X, DeadmanSkullHud.FIXED_DEFAULT_Y,
                                72, height, FIXED_CHAT, 765, 503);
                            int expectedY = Math.max(0, Math.min(spot[1], chatTop - DeadmanSkullHud.CHAT_MARGIN - height));
                            String what = "A30: spot " + spot[0] + "," + spot[1] + " rows=" + Integer.toBinaryString(rows)
                                + " skull=" + skull + " grave=" + grave + " swords=" + swords + " -> " + at[0] + "," + at[1] + " " + 72 + "x" + height;
                            check(at[1] + height <= chatTop, what + ": the block ends at " + (at[1] + height) + ", over the chatbox at " + chatTop);
                            check(at[0] == spot[0] && at[1] == expectedY, what + ": expected " + spot[0] + "," + expectedY + " (stays on its spot, moves up only as far as needed)");
                            combinations++;
                        }
                    }
                }
            }
        }
        // The plain zone block (label + bracket under the combat-icon reserve, 72x80) keeps the owner's exact spot.
        write(dir, "# none");
        RspsOverlayLayout.reloadForTest();
        int plain = 28 + DeadmanSkullHud.zoneHeight(true);
        int[] at = DeadmanSkullHud.placeBlock(true, 427, 249, 72, plain, FIXED_CHAT, 765, 503);
        check(plain == 80 && at[0] == 427 && at[1] == 249, "A30: the plain Guarded / Level block stays on 427,249: " + at[0] + "," + at[1] + " " + plain);
        // Moving the block up never rewrites the saved spot: once the rows are gone it is back on 427,249.
        write(dir, DeadmanSkullHud.layoutId(true) + "=427,249");
        RspsOverlayLayout.reloadForTest();
        DeadmanSkullHud.placeBlock(true, 427, 249, 72, 170, FIXED_CHAT, 765, 503);
        at = DeadmanSkullHud.placeBlock(true, 427, 249, 72, plain, FIXED_CHAT, 765, 503);
        check(at[0] == 427 && at[1] == 249 && read(dir).contains(DeadmanSkullHud.layoutId(true) + "=427,249"), "A30: the saved spot is unchanged after a tall block: " + at[0] + "," + at[1]);
        // A spot the player dragged onto the chatbox itself is his choice: kept (only clamped inside the canvas).
        write(dir, DeadmanSkullHud.layoutId(true) + "=100,400");
        RspsOverlayLayout.reloadForTest();
        at = DeadmanSkullHud.placeBlock(true, 427, 249, 72, 80, FIXED_CHAT, 765, 503);
        check(at[0] == 100 && at[1] == 400, "A30: a spot dragged onto the chatbox is kept: " + at[0] + "," + at[1]);
        at = DeadmanSkullHud.placeBlock(true, 427, 249, 72, 170, FIXED_CHAT, 765, 503);
        check(at[0] == 100 && at[1] == 503 - 170, "A30: ... and only clamped inside the canvas: " + at[0] + "," + at[1]);
        // Resizable / fullscreen: unchanged, the chatbox-anchored default (it already grows upward from the chatbox).
        write(dir, "# none");
        RspsOverlayLayout.reloadForTest();
        at = DeadmanSkullHud.placeBlock(false, 30, 500, 72, 170, new java.awt.Rectangle(0, 700, 519, 165), 1200, 900);
        check(at[0] == 30 && at[1] == 500, "A30: resizable keeps its chatbox default: " + at[0] + "," + at[1]);
        // No chatbox laid out yet (fullscreen top level straight after login): the whole canvas, as before.
        at = DeadmanSkullHud.placeBlock(true, 427, 249, 72, 80, null, 765, 503);
        check(at[0] == 427 && at[1] == 249, "A30: no chatbox known: 427,249 on the canvas: " + at[0] + "," + at[1]);
        System.out.println("A30 Deadman HUD clear of the chatbox: " + combinations + " fixed-mode combinations");
    }

    private static void write(File dir, String line) {
        try {
            Files.write(new File(dir, "overlays.properties").toPath(), java.util.Arrays.asList(line));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private static String read(File dir) {
        try {
            return new String(Files.readAllBytes(new File(dir, "overlays.properties").toPath()), "UTF-8");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    // ---- the 78 Plugins sidebar (headless Swing) ----------------------------------------------------------------------

    private static void sidebar() {
        RspsHudConfig.resetToDefaults();
        RspsHud.reset();
        RspsSidebar sidebar = new RspsSidebar(null);
        RspsSidebar.Toggle toggle = (RspsSidebar.Toggle) sidebar.find("toggle.boosts");
        check(toggle != null && toggle.isOn(), "plugin list: Boosts with its switch on");
        toggle.click();
        check(!RspsHudConfig.enabled("boosts") && "hud set boosts.enabled false".equals(RspsHud.drainForTest()), "the switch turns the plugin off here and saves it");
        ((javax.swing.JButton) sidebar.find("config.grounditems")).doClick();
        check("grounditems".equals(sidebar.openPlugin()), "the gear opens Ground Items' configuration");
        @SuppressWarnings("unchecked")
        JComboBox<String> price = (JComboBox<String>) sidebar.find("grounditems.priceDisplayMode");
        price.setSelectedIndex(2);
        check(RspsHudConfig.is("grounditems.priceDisplayMode", "BOTH") && "hud set grounditems.priceDisplayMode BOTH".equals(RspsHud.drainForTest()), "a choice");
        JSpinner low = (JSpinner) sidebar.find("grounditems.lowValuePrice");
        low.setValue(5000);
        check("hud set grounditems.lowValuePrice 5000".equals(RspsHud.drainForTest()), "a number");
        JCheckBox tiles = (JCheckBox) sidebar.find("grounditems.highlightTiles");
        tiles.doClick();
        check(RspsHudConfig.bool("grounditems.highlightTiles") && "hud set grounditems.highlightTiles true".equals(RspsHud.drainForTest()), "a check box");
        check(sidebar.find("grounditems.highValueColor") != null && sidebar.find("grounditems.highlightedItems") != null, "colour buttons and item lists are there");
        RspsHud.handle("hl|clear");
        RspsHud.handle("hl|add|dragon*,shark");
        RspsSidebar.saveList(false, "shark, abyssal whip");
        String first = RspsHud.drainForTest();
        check("hud list highlight add abyssal whip".equals(first), "a list: the differences are sent (last: add): " + first);
        ((javax.swing.JButton) sidebar.find("reset")).doClick();
        check("hud reset grounditems".equals(RspsHud.drainForTest()), "Reset resets this plugin");
        // A server push refreshes the open view.
        RspsHud.handle("cfg|grounditems.highlightTiles=false");
        sidebar.refresh();
        check(!((JCheckBox) sidebar.find("grounditems.highlightTiles")).isSelected(), "a push refreshes the controls (Reset rebuilt the page)");
        ((javax.swing.JButton) sidebar.find("back")).doClick();
        check(sidebar.openPlugin() == null && sidebar.find("toggle.timers") != null, "back to the plugin list");
        RspsHudConfig.resetToDefaults();
    }

    /** 100 players with drops everywhere: 600 stacks of 5 items; the label rebuild (only on a change) must stay cheap. */
    private static void crowdedGround() {
        freshGround();
        StringBuilder gi = new StringBuilder();
        for (int i = 0; i < 600; i++) {
            int x = 3000 + i % 30;
            int z = 3000 + i / 30;
            stack(0, x, z, new int[][]{{4151, 1}, {995, 1000 + i}, {385, 1}, {536, 1}, {385, 1}});
            for (int id : new int[]{4151, 995, 385, 536}) {
                if (gi.length() > 0) {
                    gi.append(';');
                }
                gi.append("0,").append(x).append(',').append(z).append(',').append(id).append(",150,").append(id == 995 ? 1 : 1000).append(",0,0");
            }
        }
        RspsHud.handle("gi|" + gi);
        RspsHudGroundItems.rebuild(NAMES);
        long best = Long.MAX_VALUE;
        // RUNELITE-PLUGINS-12/58: best of 15 (JIT warm) and a 75 ms limit - a busy laptop measured 66 ms for best of 5; a
        // quadratic regression costs seconds, so this still catches it without flaking.
        for (int run = 0; run < 15; run++) {
            RspsHudGroundItems.markDirty();
            long start = System.nanoTime();
            RspsHudGroundItems.rebuild(NAMES);
            best = Math.min(best, System.nanoTime() - start);
        }
        int count = RspsHudGroundItems.describe().size();
        check(count == 2400, "600 stacks x 4 item kinds (sharks grouped) = 2400 labels: " + count);
        check(best < 75_000_000L, "label rebuild for 3000 ground items under 75 ms: " + best / 1_000_000.0 + " ms");
        long pickedKey = (3000L << 14) | 3000L;
        ((ObjStack) Static497.objStacks.get(pickedKey)).unlink();
        RspsHudGroundItems.markTile(pickedKey);
        stack(0, 3100, 3100, new int[][]{{4151, 1}});
        RspsHudGroundItems.markTile(0, 3100, 3100);
        long start = System.nanoTime();
        RspsHudGroundItems.rebuild(NAMES);
        long tileNanos = System.nanoTime() - start;
        System.out.println("crowded ground: full rebuild " + best / 1000 + " us, one pickup + one drop " + tileNanos / 1000 + " us");
        check(RspsHudGroundItems.describe().size() == 2400 - 4 + 1, "pickup removed its 4 labels, the drop added 1");
        check(tileNanos < 2_000_000L, "a single tile change costs well under 2 ms: " + tileNanos / 1000 + " us");
        freshGround();
    }

    private static String joined(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            sb.append(s).append('\n');
        }
        return sb.toString();
    }

    /** RuneLite Loot Tracker: the server's loot events build the grouped and single views without double counts. */
    private static void lootTracker() {
        RspsHudConfig.resetToDefaults();
        RspsLootTracker.handle("lootclear", "");
        RspsLootTracker.groupLoot = true;
        RspsLootTracker.handle("loot", "King Black Dragon|276|1|536,1,1000,0;1149,1,60000,36000");
        RspsLootTracker.handle("loot", "King Black Dragon|276|1|536,1,1000,0");
        java.util.List<RspsLootTracker.Record> grouped = RspsLootTracker.records();
        check(grouped.size() == 1 && grouped.get(0).kills == 2, "loot: repeated kills of one source group into one record");
        check(grouped.get(0).items.get(536).quantity == 2 && grouped.get(0).items.get(1149).quantity == 1, "loot: quantities add up per item");
        // A long kill split over two payloads: the second (kills 0) belongs to the same kill.
        RspsLootTracker.handle("loot", "Hill Giant|28|1|526,1,100,0");
        RspsLootTracker.handle("loot", "Hill Giant|28|0|995,50,1,1");
        RspsLootTracker.groupLoot = false;
        java.util.List<RspsLootTracker.Record> single = RspsLootTracker.records();
        check(single.size() == 3 && single.get(0).name.equals("Hill Giant") && single.get(0).items.size() == 2, "loot: split payload stays one kill");
        RspsLootTracker.groupLoot = true;
        check(RspsLootTracker.records().get(0).name.equals("Hill Giant"), "loot: newest source on top");
        RspsLootTracker.handle("lootclear", "Hill Giant|28");
        check(RspsLootTracker.records().size() == 1, "loot: a box's Reset removes only that source");
        // Relog with Remember loot on: the server re-sends the aggregate, which must not double.
        RspsLootTracker.reset("tester");
        RspsLootTracker.handle("lootr", "King Black Dragon|276|2|536,2,1000,0;1149,1,60000,36000");
        check(RspsLootTracker.records().get(0).kills == 2 && RspsLootTracker.records().get(0).items.get(536).quantity == 2, "loot: relog restores without doubling");
        check(RspsLootTracker.stackSize(9999).equals("9,999") && RspsLootTracker.stackSize(1_234_567).equals("1.23M") && RspsLootTracker.stackSize(100_000).equals("100K"),
            "loot: RuneLite quantityToStackSize");
        RspsLootTracker.handle("lootclear", "");
        check(RspsLootTracker.records().isEmpty(), "loot: Reset All");
        // RuneLite ignoredEvents: "Hide loot" and the text box are one list, and it survives a relog.
        RspsHudConfig.clearTextsForTest();
        RspsLootTracker.toggle(RspsLootTracker.IGNORED_EVENTS, "Hill Giant");
        RspsLootTracker.toggle(RspsLootTracker.IGNORED_EVENTS, "Barrows");
        check("Hill Giant, Barrows".equals(RspsHudConfig.text("loottracker.ignoredEvents")), "loot: hidden sources are the config item");
        RspsLootTracker.reset("another");
        check(RspsLootTracker.eventIgnored("Barrows") && !RspsLootTracker.eventIgnored("Goblin"), "loot: hidden sources stay after a relog");
        RspsLootTracker.toggle(RspsLootTracker.IGNORED_EVENTS, "Barrows");
        check(!RspsLootTracker.eventIgnored("Barrows"), "loot: Include loot takes it off the list");
        RspsHudConfig.resetTexts("loottracker");
        check(RspsHudConfig.text("loottracker.ignoredEvents").isEmpty(), "loot: Reset empties the list");
    }

    /** RUNELITE-GELIJK-1212/03: RuneLite MinimapPlugin - dot colours (unset = the game's own dot) and "Hide minimap" (resizable only). */
    private static void minimapPlugin() {
        RspsHudConfig.resetToDefaults();
        for (int dot = 0; dot < 8; dot++) {
            check(RspsMinimapPlugin.dotColour(dot) == -1, "minimap: no colour picked = the game's dot " + dot);
        }
        RspsHud.handle("cfg|minimap.npc=ff00ff00;minimap.clanchat=80123456");
        check(RspsMinimapPlugin.dotColour(1) == 0x00FF00 && RspsMinimapPlugin.dotColour(7) == 0x123456, "minimap: picked colours");
        check(RspsMinimapPlugin.dotColour(2) == -1 && RspsMinimapPlugin.dotColour(6) == -1, "minimap: only the picked dots change");
        int[] p = RspsMinimapPlugin.pixels(0x00FF00);
        check(p.length == 20 && p[0] == 0 && p[1] == 0xFF00FF00 && p[12] == 0xFF000001 && p[16] == 0, "minimap: MinimapDot's 4x5 shape");
        check(!RspsMinimapPlugin.hide(746), "minimap: shown by default");
        RspsHud.handle("cfg|minimap.hideMinimap=true");
        check(RspsMinimapPlugin.hide(746) && !RspsMinimapPlugin.hide(548), "minimap: hidden in resizable only");
        RspsHud.handle("cfg|minimap.enabled=false");
        check(!RspsMinimapPlugin.hide(746) && RspsMinimapPlugin.dotColour(1) == -1, "minimap: plugin off = the game's own minimap");
        // The colour button: an unset colour becomes visible, an @Alpha colour keeps its alpha, the alpha slider counts.
        check("ff00ff00".equals(RspsSidebar.pickedColour("00000000", 0xFF00FF00)), "colour: first pick is opaque");
        check("3200ff00".equals(RspsSidebar.pickedColour("32000000", 0xFF00FF00)), "colour: a plain swatch keeps the alpha");
        check("8000ff00".equals(RspsSidebar.pickedColour("32000000", 0x8000FF00)), "colour: the alpha slider counts");
        check("00ff00".equals(RspsSidebar.pickedColour("ffffff", 0xFF00FF00)), "colour: no alpha item");
        RspsHudConfig.resetToDefaults();
    }

    /** RUNELITE-GELIJK-1212/01: a page stands in RuneLite's order and no item got lost by sorting. */
    private static void runeliteOrder() {
        StringBuilder loot = new StringBuilder();
        java.util.Set<String> keys = new java.util.HashSet<String>();
        for (RspsHudConfig.Setting s : RspsHudConfig.SETTINGS) {
            check(keys.add(s.key), "one item per key: " + s.key);
            if (s.plugin.equals("loottracker")) {
                loot.append(s.key.substring(12)).append(' ');
            }
        }
        check("ignoredItems ignoredEvents priceType syncPanel npcKillChatMessage pvpKillChatMessage showRaidsLootValue showPriceType ".contentEquals(loot),
            "Loot Tracker in RuneLite's order: " + loot);
    }

    /** RuneLite XP Tracker "Pause on logout": the time between logout and login counts only when it is off. */
    private static void xpLogoutPause() {
        for (boolean pause : new boolean[]{true, false}) {
            RspsHudConfig.resetToDefaults();
            RspsHud.handle("cfg|xptracker.logoutPausing=" + pause);
            long time = RspsXpTracker.trainedAfterGapForTest(600_000L);
            check(pause ? time <= 2_000L : time >= 600_000L, "xp tracker: 10 minutes logged out, pause on logout " + pause + ": " + time);
        }
        RspsHudConfig.resetToDefaults();
    }

    /**
     * Transparent / opaque chatbox (RspsChatbox): only the chat-look scripts are told "fixed" and only when opaque is chosen
     * in resizable/fullscreen; the transparent background (1247) becomes the fixed parchment (1017) with its frame and
     * divider, a dialogue background or a hidden chat is left alone, and the default (667) stays transparent.
     */
    private static void chatbox() {
        RspsHudConfig.resetToDefaults();
        check(!RspsChatbox.opaque(), "default chatbox is the 667 transparent one");
        check(RspsHudConfig.setting("chatbox.transparent") != null, "sidebar item Chatbox > Transparent chatbox exists");
        boolean listed = false;
        for (String[] p : RspsHudConfig.PLUGINS) {
            listed |= p[0].equals("chatbox");
        }
        check(listed, "Chatbox is a 78 Plugins entry");
        check(RspsChatbox.windowModeFor(84, 2) == 2, "transparent: chat lines see resizable");
        RspsHudConfig.handle("cfg", "chatbox.transparent=false");
        check(RspsChatbox.opaque(), "server push chatbox.transparent=false -> opaque");
        for (int id : new int[] {84, 1301, 1362, 1558}) {
            check(RspsChatbox.windowModeFor(id, 2) == 1, "opaque: look script " + id + " sees fixed in resizable");
            check(RspsChatbox.windowModeFor(id, 3) == 1, "opaque: look script " + id + " sees fixed in fullscreen");
            check(RspsChatbox.windowModeFor(id, 1) == 1, "fixed stays fixed for " + id);
        }
        check(RspsChatbox.windowModeFor(1364, 2) == 2, "1364 (hidden-chat layout) still sees resizable");
        check(RspsChatbox.windowModeFor(89, 2) == 2, "89 (split private chat layout) still sees resizable");
        check(RspsChatbox.windowModeFor(-1, 3) == 3, "trigger scripts keep the real mode");

        Component[][] saved = InterfaceList.interfaces;
        int[] savedVarcs = Static511.varcs;
        boolean savedResizable = InterfaceManager.resizableScreen;
        try {
            InterfaceList.interfaces = new Component[1200][];
            InterfaceList.interfaces[752] = new Component[14];
            InterfaceList.interfaces[137] = new Component[180];
            for (int i = 0; i < 14; i++) InterfaceList.interfaces[752][i] = new Component();
            for (int i = 0; i < 180; i++) InterfaceList.interfaces[137][i] = new Component();
            Static511.varcs = new int[2000];
            InterfaceManager.resizableScreen = true;
            Component bg = InterfaceList.interfaces[752][1];
            Component frame = InterfaceList.interfaces[752][2];
            bg.graphic = RspsChatbox.SPRITE_TRANSPARENT;
            bg.alpha = true;
            frame.hidden = true;
            InterfaceList.interfaces[137][51].hidden = true;
            InterfaceList.interfaces[137][56].textShadow = true;
            RspsChatbox.enforce();
            check(bg.graphic == RspsChatbox.SPRITE_OPAQUE && !bg.alpha, "opaque: 752:1 becomes the parchment without alpha");
            check(!frame.hidden, "opaque: frame 752:2 shown");
            check(!InterfaceList.interfaces[137][51].hidden && InterfaceList.interfaces[137][52].hidden && InterfaceList.interfaces[137][53].hidden,
                "opaque: fixed divider 137:51 shown, transparent dividers 137:52/53 hidden");
            check(!InterfaceList.interfaces[137][56].textShadow, "opaque: input line without shadow");
            bg.graphic = 1204;
            RspsChatbox.enforce();
            check(bg.graphic == 1204, "dialogue background (varbit 542) untouched");
            bg.graphic = RspsChatbox.SPRITE_TRANSPARENT;
            Static511.varcs[41] = -1;
            RspsChatbox.enforce();
            check(bg.graphic == RspsChatbox.SPRITE_TRANSPARENT, "hidden chat (varc 41 = -1) untouched");
            Static511.varcs[41] = 0;
            RspsHudConfig.handle("cfg", "chatbox.transparent=true");
            RspsChatbox.enforce();
            check(bg.graphic == RspsChatbox.SPRITE_TRANSPARENT, "transparent chosen: nothing replaced");
            RspsHudConfig.handle("cfg", "chatbox.transparent=false;chatbox.enabled=false");
            check(!RspsChatbox.opaque(), "plugin off = 667 transparent");
        } finally {
            InterfaceList.interfaces = saved;
            Static511.varcs = savedVarcs;
            InterfaceManager.resizableScreen = savedResizable;
            RspsHudConfig.resetToDefaults();
        }
    }

    /** RUNELITE-PLUGINS-12/49: ItemChargeConfig 'Infoboxes' exists, is off by default (RuneLite), and adds nothing while off. */
    /** RUNELITE-PLUGINS-12/35: 'Tag color' / 'Tag style' per npc id (RuneLite highlightcolor_<id> / tagstyle_<id>). */
    private static void npcTagColourStyle() {
        RspsNpcIndicators.clearForTest();
        check(RspsNpcIndicators.storedColour(1610) == 0 && RspsNpcIndicators.storedStyle(1610) == -1, "nothing stored = global settings");
        RspsHudConfig.setText(RspsNpcIndicators.colourKey(1610), "ff00ff00");
        RspsHudConfig.setText(RspsNpcIndicators.styleKey(1610), "truetile");
        check(RspsNpcIndicators.storedColour(1610) == 0xFF00FF00, "stored colour read back");
        check(RspsNpcIndicators.storedStyle(1610) == 2, "stored style = True tile");
        RspsHudConfig.setText(RspsNpcIndicators.colourKey(1610), "");
        check(RspsNpcIndicators.storedColour(1610) == 0, "Reset = back to the global colour");
        check(RspsNpcIndicators.STYLES.length == RspsNpcIndicators.STYLE_NAMES.length, "a name per style");
        // RUNELITE-PLUGINS-12/56: 'Pick color' stores the chosen colour for this npc id (applied on the game thread).
        RspsNpcIndicators.applyPicked(1610, 0xFF123456);
        check(RspsNpcIndicators.storedColour(1610) == 0xFF123456, "Pick color stores the picked colour");
        check(RspsNpcIndicators.ACTION_PICK_COLOR > RspsNpcIndicators.ACTION_RESET_STYLE, "Pick color has its own action");
        RspsHudConfig.setText(RspsNpcIndicators.colourKey(1610), "");
        RspsNpcIndicators.clearForTest();
    }

    /** RUNELITE-PLUGINS-12/56: NpcIndicatorsConfig 'Show respawn timer' (off by default) and the "#0.0" countdown text. */
    private static void npcRespawnTimer() {
        check(!RspsHudConfig.bool(RspsNpcIndicators.PLUGIN + ".showRespawnTimer"), "Show respawn timer is off by default (RuneLite)");
        check(RspsNpcIndicators.respawnText(12.34).equals("12.3") && RspsNpcIndicators.respawnText(0).equals("0.0")
            && RspsNpcIndicators.respawnText(9.96).equals("10.0"), "countdown as #0.0");
        check(RspsNpcIndicators.MAX_RESPAWN_TICKS == 500 && RspsNpcIndicators.VIEW_RANGE == 15, "RuneLite limits");
        RspsNpcIndicators.npcSpawned(null);
        RspsNpcIndicators.npcDespawned(null);
        check(RspsNpcIndicators.dead.isEmpty(), "no npc = nothing remembered");
        // RUNELITE-PLUGINS-12/48: Menu Entry Swapper 'Remove dead NPC menus' off by default, on only with the plugin on.
        check(!RspsMenuEntrySwapper.removeDeadNpcMenus(), "Remove dead NPC menus is off by default");
        RspsHud.handle("cfg|menuentryswapper.enabled=true;menuentryswapper.removeDeadNpcMenus=true");
        check(RspsMenuEntrySwapper.removeDeadNpcMenus(), "on with the plugin and the setting on");
        check(RspsMenuEntrySwapper.isDying(true, "Cow"), "health bar at 0 = dying (its menu is removed)");
        check(!RspsMenuEntrySwapper.isDying(false, "Cow"), "health left = not dying");
        check(!RspsMenuEntrySwapper.isDying(true, "Gargoyle") && !RspsMenuEntrySwapper.isDying(true, "Desert Lizard")
            && !RspsMenuEntrySwapper.isDying(true, "Rockslug"), "0 hp but waiting for a finishing item keeps its menu (NpcUtil.isDying)");
        RspsHudConfig.resetToDefaults();
    }

    /** RUNELITE-PLUGINS-12/36: the Task enum image per task (case-insensitive), the gem for a task without one. */
    private static void slayerTaskIcon() {
        check(RspsSlayer.taskIcon("Gargoyles") == 4147, "gargoyles = slayer guide gargoyle 4147");
        check(RspsSlayer.taskIcon("birds") == 314, "birds = feather");
        check(RspsSlayer.taskIcon("Wilderness bosses / demi-bosses") == RspsSlayer.GEM, "no Task icon -> gem");
        check(RspsSlayer.taskIcon(null) == RspsSlayer.GEM, "no task -> gem");
    }

    private static void itemChargeInfoboxes() {
        check(!RspsHudConfig.bool(RspsItemCharges.PLUGIN + ".showInfoboxes"), "Infoboxes is off by default");
        int before = RspsInfoBoxes.count();
        RspsItemCharges.addInfoboxes();
        check(RspsInfoBoxes.count() == before, "no infobox while the setting is off");
    }

    /** RUNELITE-PLUGINS-12/36: RuneLite Task enum weakness thresholds/items + the "Show monster weakness" setting (default on). */
    private static void slayerWeakness() {
        check(RspsSlayer.weaknessItem("Gargoyle") == 4162 && RspsSlayer.weaknessThreshold("Gargoyle") == 9, "gargoyle: rock hammer at 9 hp");
        check(RspsSlayer.weaknessItem("Mutated zygomite") == 7431 && RspsSlayer.weaknessThreshold("Mutated zygomite") == 7, "zygomite: fungicide spray at 7 hp");
        check(RspsSlayer.weaknessItem("Rockslug") == 4161 && RspsSlayer.weaknessThreshold("Rockslug") == 4, "rockslug: bag of salt at 4 hp");
        check(RspsSlayer.weaknessItem("Lizard") == -1 && RspsSlayer.weaknessItem("Abyssal demon") == -1 && RspsSlayer.weaknessItem(null) == -1, "no weakness for other npcs (RuneLite: lizards have none)");
        check(RspsHudConfig.bool(RspsSlayer.PLUGIN + ".weaknessPrompt"), "Show monster weakness is on by default");
        check(RspsHudOpponent.npcHealth() == -1, "no opponent = no health");
    }

    private static void specialAttackTooltip() {
        String text = "Break Shackles: Attack with increased accuracy and damage based on the duration of any binding "
            + "spells affecting them and ending said effect. This special attack requires the full Blue Moon set to be worn.";
        String[] lines = RspsHud.wrapSpecialAttackTooltip(text, null, 250);
        check(lines.length > 1, "long special attack text wraps");
        check(text.equals(String.join(" ", lines)), "all words of the special attack remain visible");
        for (String line : lines) {
            check(RspsHud.width(null, line) <= 250, "the special attack fits within the tooltip width");
        }
        int boxHeight = lines.length * 14 + 8;
        check(RspsHud.specialAttackTooltipY(425, boxHeight, 333) + boxHeight == 333,
            "fixed tooltip finishes above the chatbox");
        check(RspsHud.specialAttackTooltipY(495, boxHeight, 503) + boxHeight <= 503,
            "resizable tooltip finishes within the canvas");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
