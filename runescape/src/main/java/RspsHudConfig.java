import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The information overlays' settings: RuneLite's own config items of Boosts Information, Opponent Information, Ground
 * Items and Timers & Buffs (owner 2026-09-29: "zelfde instellingen als runelite"). The server owns the values (saved
 * with the account, server ClientHudConfig) and pushes them as {@code cfg|key=value;...}; the 78 Plugins sidebar
 * (RspsSidebar) shows and edits them and sends every change back as {@code hud set <key> <value>}.
 *
 * {@link #SETTINGS} is the sidebar's description of each item (name, description and choices as RuneLite shows them); the
 * defaults here only apply until the login push arrives and match the server's.
 */
final class RspsHudConfig {

    static final int BOOL = 0;
    static final int INT = 1;
    static final int ENUM = 2;
    static final int COLOR = 3;
    /** RuneLite's double config items (CameraConfig.cameraSpeed). */
    static final int DECIMAL = 14; // 2026-10-16 merge: Bruine Bonen took 4 for LIST (types are client-only)
    static final int LIST = 4;
    /** v3: a key binding (RspsKeyBind text, e.g. "CTRL+SHIFT+F6" or "NONE"), recorded with a key press in the sidebar. */
    static final int KEY = 5;
    /** v3: a read-only line the sidebar fills live (e.g. the PK last target); never stored, never sent to the server. */
    static final int INFO = 6;
    /** v3: the Gear Switcher's set editor (RspsGearSetEditor); the sets live in the client, never sent to the server. */
    static final int GEARSETS = 7;
    /** v3.1: a PK preset's own item ids (RspsPresetItemsRow); client only, like the gear sets. */
    static final int PRESETITEMS = 8;
    /** v3.2: one compact PK preset card (RspsPresetCard): on/off, key, gear or items, prayers, last-target step. Not stored. */
    static final int PRESETCARD = 9;
    /** v3.2: one compact spell row (RspsSpellRow): spell, key, cast/select. Not stored. */
    static final int SPELLROW = 10;
    /** v4: the Presets block (RspsProfilesPanel): whole-setup profiles, client only. */
    static final int PROFILES = 11;
    /** v4: Template + Wipe for the "Add to" script (RspsScriptTools). */
    static final int SCRIPTTOOLS = 12;
    /** v4: one script box (RspsScriptBox), default value = the script number. */
    static final int SCRIPTBOX = 13;
    /**
     * RUNELITE-PLUGINS-12/28+29 (nachtrun 06-12): RuneLite's free-text config items ("NPCs to highlight", "NPC names"). Kept by the
     * client in plugintext.properties next to the Ground Markers file (RuneLite keeps its config locally too), never sent to the
     * server: the server's settings are single words.
     */
    static final int TEXT = 15;

    private static final java.util.Properties texts = new java.util.Properties();
    private static boolean textsLoaded;

    static java.io.File textFile() {
        String preferences = System.getProperty("rsps.preferencesDir");
        java.io.File dir = preferences != null ? new java.io.File(preferences) : new java.io.File(System.getProperty("user.home"), ".rsps78");
        return new java.io.File(dir, "plugintext.properties");
    }

    private static synchronized void loadTexts() {
        if (textsLoaded) {
            return;
        }
        textsLoaded = true;
        java.io.File f = textFile();
        if (f.isFile()) {
            try (java.io.InputStream in = new java.io.FileInputStream(f)) {
                texts.load(in);
            } catch (java.io.IOException unreadable) {
                // a broken file = the defaults
            }
        }
    }

    /** A TEXT item's value (its default until the player typed one). */
    static synchronized String text(String key) {
        loadTexts();
        String value = texts.getProperty(key);
        if (value != null) {
            return value;
        }
        for (Setting s : SETTINGS) {
            if (s.key.equals(key)) {
                return s.defaultValue;
            }
        }
        return "";
    }

    /** Every change of a text item (the plugins that compile their lists). */
    static volatile int textRevision;

    static synchronized void setText(String key, String value) {
        loadTexts();
        textRevision++;
        texts.setProperty(key, value == null ? "" : value.trim());
        java.io.File f = textFile();
        f.getParentFile().mkdirs();
        try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
            texts.store(out, "78 Plugins text settings (RuneLite free-text config items)");
        } catch (java.io.IOException notWritable) {
            System.out.println("[78] plugin text settings: cannot save " + f + ": " + notWritable.getMessage());
        }
    }

    /** RuneLite's "Reset" also empties a plugin's text items (ConfigManager.setDefaultConfiguration). */
    static void resetTexts(String plugin) {
        for (Setting s : SETTINGS) {
            if (s.type == TEXT && s.plugin.equals(plugin) && !text(s.key).equals(s.defaultValue)) {
                setText(s.key, s.defaultValue);
            }
        }
    }

    /** Tests: forget the stored texts (no file). */
    static synchronized void clearTextsForTest() {
        texts.clear();
        textsLoaded = true;
        textRevision++;
    }

    private static void text(String plugin, String key, String name, String description, String def, String section) {
        add(plugin, key, TEXT, name, description, def, section, 0, null, null);
    }

    /** One config item as the sidebar shows it. */
    static final class Setting {
        final String plugin;
        final String key;
        final int type;
        final String name;
        final String description;
        final String defaultValue;
        final String[] options;
        final String[] optionNames;
        final String section;
        final int max;
        /** Lowest value of an INT item (RuneLite @Range min; 0 when it has none). */
        int min;
        /** v3.2: stored and synced like any item, but drawn by a card (PRESETCARD / SPELLROW) instead of its own row. */
        boolean hidden;
        /** A RuneLite Color item without a default: "Pick a color" until the player picks one ("00000000" = not picked). */
        boolean optional;

        Setting(String plugin, String key, int type, String name, String description, String defaultValue, String section, int max, String[] options, String[] optionNames) {
            this.plugin = plugin;
            this.key = key;
            this.type = type;
            this.name = name;
            this.description = description;
            this.defaultValue = defaultValue;
            this.section = section;
            this.max = max;
            this.options = options;
            this.optionNames = optionNames;
        }
    }

    /** Plugin id, name and description (RuneLite's plugin list). */
    static final String[][] PLUGINS = {
        // PK-BOTS-UIT-PANEEL (eigenaar 06-12): the PK Bots (staff) page is no longer in the 78 Plugins list; staff steer bots with
        // the server's admin bot commands (bot_play_commands.plugin.kts).
        {"boosts", "Boosts Information", "Show combat and/or skill boost information"},
        {"opponent", "Opponent Information", "Show name and hitpoints information about the NPC you are fighting"},
        {"grounditems", "Ground Items", "Highlight ground items and/or show price information"},
        {"timers", "Timers & Buffs", "Show various timers in an infobox"},
        // Owner 2026-09-30. RuneLite's Camera plugin keeps its old config group "zoom"; owner 2026-10-11: the whole plugin.
        {"zoom", "Camera", "Expands zoom limit, provides vertical camera, and remaps mouse input keys"},
        {"minimap", "Minimap", "Customize the color of minimap dots, hide the minimap, and zoom"},
        {"loottracker", "Loot Tracker", "Tracks loot from monsters and minigames"},
        // Owner 2026-10-01: the resizable/fullscreen chatbox background (RspsChatbox).
        {"chatbox", "Chatbox", "Chatbox look, friend login/logout messages and private-message notifications"},
        // RUNELITE-GELIJK-1212/14: RuneLite's three chat plugins (RspsChatFilter / RspsChatHistory / RspsChatNotifications).
        {"chatfilter", "Chat Filter", "Censor user configurable words or patterns from chat"},
        {"chathistory", "Chat History", "Retain your chat history when logging in/out or world hopping"},
        {"chatnotification", "Chat Notifications", "Highlight and notify you of chat messages"},
        // Owner 2026-10-07: the Quest Helper as a plugin (RuneLite Quest Helper: "An in-game interactive guide for quests").
        {"questhelper", "Quest Helper", "An in-game interactive guide for quests"},
        // Owner 2026-10-11 (bug 012046 "we need the runelite stretched plugin"): RuneLite's Stretched Mode (com.jagex.StretchedMode).
        {"stretchedmode", "Stretched Mode", "Stretches the game in fixed and resizable modes."},
        // 78Legacy Gear Switcher (RspsGearSwitcher, 2026-10-11).
        // v4 (user 2026-10-12): Gear Switcher + PK Hotkeys merged into one plugin, named by the user.
        {"pkhotkeys", "Bruine Bonen Technologia", "Gear switches, prayers, spells and attacks as scripts on any key; presets, target overlay"},
        // N610: RuneLite ToA Extended (@PluginDescriptor name "Toa Extended", enabledByDefault = false).
        {"toaextended", "Toa Extended", "Extended plugin for Tombs of Amascut."},
        // RUNELITE-PLUGINS-12 (owner 2026-12-04): RuneLite plugins, names and descriptions from their @PluginDescriptor.
        {"antidrag", "Anti Drag", "Prevent dragging an item for a specified delay"},
        {"tileindicators", "Tile Indicators", "Highlight the tile you are currently moving to"},
        {"xptracker", "XP Tracker", "Enable the XP Tracker panel"},
        {"menuentryswapper", "Menu Entry Swapper", "Change the default option that is displayed when hovering over objects"},
        {"groundmarkers", "Ground Markers", "Enable marking of tiles using the Shift key"},
        {"statusbars", "Status Bars", "Draws status bars next to players inventory showing current HP & Prayer and healing amounts"},
        // RUNELITE-PLUGINS-12/10: Matsyir's plugin-hub PvP Performance Tracker (no description in its @PluginDescriptor).
        {"pvpperformancetracker", "PvP Performance Tracker", "Tracks your PvP fights: off-pray hits, expected damage, damage dealt and more"},
        // RUNELITE-PLUGINS-12/06: RuneLite ItemChargePlugin @PluginDescriptor (enabled by default).
        {"itemcharges", "Item Charges", "Show number of item charges remaining"},
        // RUNELITE-PLUGINS-12/07: RuneLite BossTimersPlugin @PluginDescriptor (enabled by default, no settings).
        {"bosstimers", "Boss Timers", "Show boss spawn timer overlays"},
        // RUNELITE-PLUGINS-12/09: RuneLite Multi-Lines (MultiIndicatorsPlugin) as the owner names it.
        {"wildylines", "Wilderness Lines", "Show wilderness multicombat areas, the dragon spear range to those areas, and level 20 and 30 lines."},
        // RUNELITE-PLUGINS-12/12: plugin hub Barrows Door Highlighter (its @PluginDescriptor has no description).
        {"barrowsdoors", "Barrows Door Highlighter", "Highlights the unlocked and locked doors in the Barrows tunnels"},
        // RUNELITE-PLUGINS-12/11: plugin hub CoX Additions - CoX Timers (@PluginDescriptor name/description).
        {"coxtimers", "CoX Timers", "Time tracking for CoX rooms"},
        // RUNELITE-PLUGINS-12/28 (nachtrun 06-12): RuneLite NpcIndicatorsPlugin @PluginDescriptor (enabled by default).
        {"npcindicators", "NPC Indicators", "Highlight NPCs on-screen and/or on the minimap"},
        // RUNELITE-PLUGINS-12/29: RuneLite NpcAggroAreaPlugin @PluginDescriptor (enabled by default).
        {"npcunaggroarea", "NPC Aggression Timer", "Highlights the unaggressive area of NPCs nearby and timer until it becomes active"},
        // RUNELITE-PLUGINS-12/30: RuneLite SlayerPlugin @PluginDescriptor (enabled by default).
        {"slayer", "Slayer", "Show additional slayer task related information"},
        // RUNELITE-PLUGINS-12/27: plugin-hub Loot Beams Deluxe (runelite-plugin.properties displayName / description).
        // RUNELITE-PLUGINS-12/31: RuneLite AgilityPlugin @PluginDescriptor (enabled by default).
        {"agility", "Agility", "Show helpful information about agility courses and obstacles"},
        {"lootbeamsdeluxe", "Loot Beams Deluxe", "Loot beams with eight value tiers, two-tone colors, extra styles, and a drop fanfare effect. Replaces the Ground Items loot beams while it is on."},
    };

    static final List<Setting> SETTINGS = new ArrayList<Setting>();

    /** RuneLite ConfigSection descriptions, the section header tooltips. */
    static final Map<String, String> SECTION_DESCRIPTIONS = new java.util.HashMap<String, String>();

    static {
        SECTION_DESCRIPTIONS.put("Item lists", "The highlighted and hidden item lists.");
        SECTION_DESCRIPTIONS.put("Spells", "Timers and buffs related to spells you cast.");
        SECTION_DESCRIPTIONS.put("Miscellaneous", "Timers and buffs related to miscellaneous items or activities.");
    }

    private static final String[] TIERS = {"OFF", "LOW", "MEDIUM", "HIGH", "INSANE"};
    private static final String[] TIER_NAMES = {"Off", "Low", "Medium", "High", "Insane"};
    private static final String[] CHANGE = {"ALWAYS", "BOOSTED", "NEVER"};
    private static final String[] CHANGE_NAMES = {"Always", "Boosted", "Never"};

    private static void add(String plugin, String key, int type, String name, String description, String def, String section, int max, String[] options, String[] optionNames) {
        SETTINGS.add(new Setting(plugin, plugin + "." + key, type, name, description, def, section, max, options, optionNames));
    }

    private static void bool(String plugin, String key, String name, String description, boolean def, String section) {
        add(plugin, key, BOOL, name, description, Boolean.toString(def), section, 0, null, null);
    }

    private static void integer(String plugin, String key, String name, String description, int def, int max, String section) {
        add(plugin, key, INT, name, description, Integer.toString(def), section, max, null, null);
    }

    private static void integer(String plugin, String key, String name, String description, int def, int min, int max, String section) {
        add(plugin, key, INT, name, description, Integer.toString(def), section, max, null, null);
        SETTINGS.get(SETTINGS.size() - 1).min = min;
    }

    private static void choice(String plugin, String key, String name, String description, String def, String[] options, String[] names, String section) {
        add(plugin, key, ENUM, name, description, def, section, 0, options, names);
    }

    private static void decimal(String plugin, String key, String name, String description, double def, String section) {
        add(plugin, key, DECIMAL, name, description, Double.toString(def), section, 0, null, null);
    }

    private static void keybind(String plugin, String key, String name, String description, String def, String section) {
        add(plugin, key, KEY, name, description, def, section, 0, null, null);
    }

    /** True for the types the server stores (KEY included); INFO and GEARSETS live only in the client. */
    static boolean stored(int type) {
        return type != LIST && type != INFO && type != GEARSETS && type != PRESETITEMS && type != PRESETCARD && type != SPELLROW
            && type != PROFILES && type != SCRIPTTOOLS && type != SCRIPTBOX && type != TEXT;
    }

    /** v4: shows the item added last on [plugin]'s page while its key keeps its own prefix (gearswitcher.* on pkhotkeys). */
    private static void regroup(String plugin) {
        Setting s = SETTINGS.get(SETTINGS.size() - 1);
        Setting moved = new Setting(plugin, s.key, s.type, s.name, s.description, s.defaultValue, s.section, s.max, s.options, s.optionNames);
        moved.min = s.min;
        moved.hidden = s.hidden;
        moved.optional = s.optional;
        SETTINGS.set(SETTINGS.size() - 1, moved);
    }

    /** v3.2: marks the item added last as drawn by a card. */
    private static void hide() {
        SETTINGS.get(SETTINGS.size() - 1).hidden = true;
    }

    private static void colour(String plugin, String key, String name, String description, String def, String section) {
        add(plugin, key, COLOR, name, description, def, section, 0, null, null);
    }

    private static void optionalColour(String plugin, String key, String name, String description, String section) {
        colour(plugin, key, name, description, "00000000", section);
        SETTINGS.get(SETTINGS.size() - 1).optional = true;
    }

    /**
     * RUNELITE-GELIJK-1212: [plugin]'s page in RuneLite's order (ConfigPanel / ConfigManager: position, then name; a section is drawn
     * where its first item stands). An item that is not named keeps its place behind them.
     */
    private static void order(final String plugin, String... keys) {
        final List<String> wanted = new ArrayList<String>();
        for (String key : keys) {
            wanted.add(plugin + "." + key);
        }
        List<Setting> own = new ArrayList<Setting>();
        int first = -1;
        for (int i = 0; i < SETTINGS.size(); i++) {
            if (SETTINGS.get(i).plugin.equals(plugin)) {
                own.add(SETTINGS.get(i));
                first = first < 0 ? i : first;
            }
        }
        SETTINGS.removeAll(own);
        own.sort((s1, s2) -> Integer.compare(wanted.contains(s1.key) ? wanted.indexOf(s1.key) : wanted.size(),
            wanted.contains(s2.key) ? wanted.indexOf(s2.key) : wanted.size()));
        SETTINGS.addAll(first, own);
    }

    static {
        String b = "boosts";
        choice(b, "displayBoosts", "Display boosts", "Configures which skill boosts to display.", "COMBAT",
            new String[]{"NONE", "COMBAT", "NON_COMBAT", "BOTH"}, new String[]{"None", "Combat", "Non-combat", "Both"}, null);
        bool(b, "relativeBoost", "Show relative boosts", "Configures whether or not relative boost is used.", false, null);
        bool(b, "displayInfoboxes", "Display infoboxes", "Configures whether to display boost infoboxes.", false, null);
        bool(b, "displayPanel", "Display panel", "Configures whether to display the boost panel.", true, null);
        bool(b, "compactDisplay", "Compact display", "Displays skill boosts in a more compact panel.", false, null);
        choice(b, "displayNextBuffChange", "Next buff change", "Configures whether or not to display when the next buffed stat change will be.", "BOOSTED", CHANGE, CHANGE_NAMES, null);
        choice(b, "displayNextDebuffChange", "Next debuff change", "Configures whether or not to display when the next debuffed stat change will be.", "BOOSTED", CHANGE, CHANGE_NAMES, null);
        integer(b, "boostThreshold", "Boost threshold", "Number of levels above your base level at which boosted levels will be displayed in a different color.", 0, 99, null);
        bool(b, "notifyOnBoost", "Notify on boost threshold", "Configures whether or not a notification will be sent when boosted stats drain to the boost threshold.", false, null);

        String o = "opponent";
        choice(o, "hitpointsDisplayStyle", "Display style", "Show opponent's hitpoints as a value (if known), percentage, or both.", "HITPOINTS",
            new String[]{"HITPOINTS", "PERCENTAGE", "BOTH"}, new String[]{"Hitpoints", "Percentage", "Both"}, null);
        bool(o, "showOpponentsInMenu", "Show opponents in menu", "Marks opponents names in the menu which you are attacking or are attacking you (NPC only).", false, null);
        bool(o, "showOpponentHealthOverlay", "Show opponent health overlay", "Shows a health bar overlay when a boss health overlay is not present.", true, null);
        bool(o, "showMaxHitHitsplats", "Max hit hitsplats", "Highlight maximum damage with a trimmed hitsplat.", true, null);

        String g = "grounditems";
        String lists = "Item lists";
        add(g, "highlightedItems", LIST, "Highlighted items", "Configures specifically highlighted ground items. Format: item1, item2, item3", "", lists, 0, null, null);
        add(g, "hiddenItems", LIST, "Hidden items", "Configures hidden ground items. Format: item1, item2, item3", "", lists, 0, null, null);
        bool(g, "showHighlightedOnly", "Show highlighted items only", "Configures whether or not to draw items only on your highlighted list.", false, null);
        bool(g, "dontHideUntradeables", "Do not hide untradeables", "Configures whether or not untradeable items ignore hiding under settings.", true, null);
        bool(g, "showMenuItemQuantities", "Show menu item quantities", "Configures whether or not to show the item quantities in the menu.", true, null);
        // Both at RuneLite position 5; its config panel then sorts by name.
        bool(g, "deprioritizeHiddenItems", "Deprioritize menu hidden items", "Depriotizies the menu options for items which are hidden, requiring a right-click to pick up.", false, null);
        bool(g, "recolorMenuHiddenItems", "Recolor menu hidden items", "Configures whether or not hidden items in right-click menu will be recolored.", false, null);
        bool(g, "highlightTiles", "Highlight tiles", "Configures whether or not to highlight tiles containing ground items.", false, null);
        bool(g, "notifyHighlightedDrops", "Notify for highlighted drops", "Configures whether or not to notify for drops on your highlighted list.", false, null);
        choice(g, "notifyTier", "Notify tier", "Configures which price tiers will trigger a notification on drop.", "OFF", TIERS, TIER_NAMES, null);
        choice(g, "priceDisplayMode", "Price display mode", "Configures which price types are shown alongside ground item name.", "GE",
            new String[]{"HA", "GE", "BOTH", "OFF"}, new String[]{"High Alchemy", "Grand Exchange", "Both", "Off"}, null);
        choice(g, "itemHighlightMode", "Item highlight mode", "Configures how ground items will be highlighted.", "BOTH",
            new String[]{"NONE", "OVERLAY", "MENU", "BOTH"}, new String[]{"None", "Overlay", "Right-click menu", "Both"}, null);
        choice(g, "menuHighlightMode", "Menu highlight mode", "Configures what to highlight in right-click menu.", "NAME",
            new String[]{"OPTION", "NAME", "BOTH"}, new String[]{"Option", "Name", "Both"}, null);
        choice(g, "highlightValueCalculation", "Highlight value calculation", "Configures which coin value is used to determine highlight color.", "HIGHEST",
            new String[]{"HA", "GE", "HIGHEST"}, new String[]{"High Alchemy", "Grand Exchange", "Highest"}, null);
        integer(g, "hideUnderValue", "Hide under value", "Configures hidden ground items under both GE and HA value.", 0, Integer.MAX_VALUE, null);
        colour(g, "defaultColor", "Default items", "Configures the color for default, non-highlighted items.", "ffffff", null);
        colour(g, "highlightedColor", "Highlighted items", "Configures the color for highlighted items.", "aa00ff", null);
        colour(g, "hiddenColor", "Hidden items", "Configures the color for hidden items in right-click menu and when holding ALT.", "808080", null);
        colour(g, "lowValueColor", "Low value items", "Configures the color for low value items.", "66b2ff", null);
        integer(g, "lowValuePrice", "Low value price", "Configures the start price for low value items.", 20000, Integer.MAX_VALUE, null);
        colour(g, "mediumValueColor", "Medium value items", "Configures the color for medium value items.", "99ff99", null);
        integer(g, "mediumValuePrice", "Medium value price", "Configures the start price for medium value items.", 100000, Integer.MAX_VALUE, null);
        colour(g, "highValueColor", "High value items", "Configures the color for high value items.", "ff9600", null);
        integer(g, "highValuePrice", "High value price", "Configures the start price for high value items.", 1000000, Integer.MAX_VALUE, null);
        colour(g, "insaneValueColor", "Insane value items", "Configures the color for insane value items.", "ff66b2", null);
        integer(g, "insaneValuePrice", "Insane value price", "Configures the start price for insane value items.", 10000000, Integer.MAX_VALUE, null);
        choice(g, "ownershipFilterMode", "Ownership filter", "Show all items, takeable items, or only your drops.", "ALL",
            new String[]{"ALL", "TAKEABLE", "DROPS"}, new String[]{"All", "Takeable", "Drops"}, null);
        integer(g, "doubleTapDelay", "Double-tap delay", "Delay for the double-tap ALT to hide ground items. 0 to disable.", 250, 1000, null);
        bool(g, "collapseEntries", "Collapse ground item menu", "Collapses ground item menu entries together and appends count.", false, null);
        choice(g, "groundItemTimers", "Despawn timer", "Shows despawn timers for items you've dropped and received as loot.", "SECONDS",
            new String[]{"OFF", "PIE", "TICKS", "SECONDS"}, new String[]{"Off", "Pie", "Ticks", "Seconds"}, null);
        bool(g, "textOutline", "Text outline", "Use an outline around text instead of a text shadow.", false, null);
        bool(g, "showLootbeamForHighlighted", "Highlighted item lootbeams", "Configures lootbeams to show for all highlighted items.", false, null);
        choice(g, "showLootbeamTier", "Lootbeam tier", "Configures which price tiers will trigger a lootbeam.", "HIGH", TIERS, TIER_NAMES, null);
        choice(g, "lootbeamStyle", "Lootbeam style", "Style of lootbeam to use.", "MODERN", new String[]{"LIGHT", "MODERN"}, new String[]{"Light", "Modern"}, null);
        choice(g, "hotkey", "Hotkey", "Configures the hotkey used by the Ground Items plugin.", "ALT", new String[]{"ALT", "SHIFT", "CTRL"}, new String[]{"Alt", "Shift", "Ctrl"}, null);

        // RuneLite CameraConfig (group "zoom"), every item in RuneLite's order (owner 2026-10-11: the whole plugin).
        String z = "zoom";
        bool(z, "inner", "Expand inner zoom limit", "Configures whether or not the inner zoom limit is reduced.", false, null);
        integer(z, "outerLimit", "Expand outer zoom limit", "Configures how much the outer zoom limit is adjusted.", 0, -400, 340, null);
        bool(z, "relaxCameraPitch", "Expand pitch limit", "Relax the camera's upper and lower pitch limits. Allows vertical and horizontal camera movement.", false, null);
        choice(z, "controlFunction", "Control function", "Configures the zoom function when control is pressed.", "NONE",
            new String[]{"NONE", "CONTROL_TO_ZOOM", "CONTROL_TO_RESET"}, new String[]{"None", "Hold to zoom", "Reset zoom"}, null);
        integer(z, "ctrlZoomValue", "Reset zoom position", "Position of zoom when it is reset.", 512, -400, 1004, null);
        integer(z, "zoomIncrement", "Zoom speed", "Speed of zoom.", 25, 0, Integer.MAX_VALUE, null);
        decimal(z, "cameraSpeed", "Camera speed", "Speed which the camera moves from input.", 1.0, null);
        bool(z, "disableCameraShake", "Disable camera shake", "Disables camera shake.", false, null);
        String mouse = "Mouse settings";
        SECTION_DESCRIPTIONS.put(mouse, "Mouse settings.");
        bool(z, "rightClickMovesCamera", "Right-click moves camera", "Remaps right-click to middle mouse click.", false, mouse);
        bool(z, "rightClickObjects", "Right-click objects", "Right-clicking objects opens the menu when 'Right-click moves camera' is on.", true, mouse);
        bool(z, "rightClickExamine", "Right-click examine", "Right-clicking examinable objects opens the menu when 'Right-click moves camera' is on.", false, mouse);
        bool(z, "rightClickMenuBlocksCamera", "Right-click menu blocks camera", "Prevents camera movement when 'Right-click moves camera' is on and the right-click menu<br>"
            + "is opened due to either 'Right-click objects' or 'Right-click examine' being on.", true, mouse);
        bool(z, "middleClickMenu", "Middle-button opens menu", "Remaps middle mouse click to right-click.", false, mouse);
        bool(z, "invertYaw", "Invert yaw", "Makes moving the camera horizontally with the mouse backwards.", false, mouse);
        bool(z, "invertPitch", "Invert pitch", "Makes moving the camera vertically with the mouse backwards.", false, mouse);

        // RuneLite MinimapConfig, every item (RUNELITE-GELIJK-1212/03); drawing in RspsMinimapZoom / RspsMinimapPlugin.
        String mm = RspsMinimapPlugin.PLUGIN;
        String dots = "Minimap dot colors";
        SECTION_DESCRIPTIONS.put(dots, "The colors of dots on the minimap.");
        bool(mm, "hideMinimap", "Hide minimap", "Do not show the minimap on screen (resizable only).", false, null);
        bool(mm, "zoom", "Zoom", "Enables zooming on the minimap.", true, null);
        optionalColour(mm, "clanchat", "Clan chat color", "Set the minimap color your clan chat members are drawn in.", dots);
        optionalColour(mm, "clan", "Friends chat color", "Set the minimap color your friends chat members are drawn in.", dots);
        optionalColour(mm, "friend", "Friends color", "Set the minimap color your friends are drawn in.", dots);
        optionalColour(mm, "item", "Item color", "Set the minimap color items are drawn in.", dots);
        optionalColour(mm, "npc", "NPC color", "Set the minimap color NPCs are drawn in.", dots);
        optionalColour(mm, "player", "Player color", "Set the minimap color players are drawn in.", dots);
        optionalColour(mm, "team", "Team color", "Set the minimap color your team is drawn in.", dots);

        // RuneLite LootTrackerConfig (RUNELITE-GELIJK-1212: every item; the ignore lists are client text items).
        bool("chatbox", "transparent", "Transparent chatbox",
            "Resizable and fullscreen: see the game through the chatbox. Off = the opaque parchment chatbox of fixed mode.", true, null);
        // A33 (owner 2026-10-11): the chat options in the one place the player looks (OSRS Settings > Chat / RuneLite names).
        bool("chatbox", "friendLogin", "Friend login/logout messages", "Show 'Name has logged in.' / 'has logged out.' for your friends.", true, null);
        bool("chatbox", "timestamps", "Chat timestamps", "Show the time each message arrived in front of it, [HH:mm] (local time).", false, null);
        bool("chatbox", "notifyOnPM", "Notify on private message", "Notifies you whenever you receive a private message while the game window is not active.", false, null);

        // RuneLite ChatFilterConfig / ChatHistoryConfig / ChatNotificationsConfig (RUNELITE-GELIJK-1212/14), RuneLite's order.
        String cf = "chatfilter";
        String filterLists = "Filter lists";
        SECTION_DESCRIPTIONS.put(filterLists, "Custom word, regex, and username filter lists.");
        text(cf, "filteredWords", "Filtered words", "List of filtered words, separated by commas.", "", filterLists);
        text(cf, "filteredRegex", "Filtered regex", "List of regular expressions to filter, one per line.", "", filterLists);
        text(cf, "filteredNames", "Filtered names", "List of filtered names, one per line. Accepts regular expressions.", "", filterLists);
        choice(cf, "filterType", "Filter type", "Configures how the messages are filtered.", "CENSOR_WORDS",
            new String[] {"CENSOR_WORDS", "CENSOR_MESSAGE", "REMOVE_MESSAGE"}, new String[] {"Censor words", "Censor message", "Remove message"}, null);
        bool(cf, "filterFriends", "Filter friends", "Filter your friends' messages.", false, null);
        bool(cf, "filterClan", "Filter friends chat members", "Filter your friends chat members' messages.", false, null);
        bool(cf, "filterClanChat", "Filter clan chat members", "Filter your clan chat members' messages.", false, null);
        bool(cf, "filterGameChat", "Filter game chat", "Filter your game chat messages.", false, null);
        bool(cf, "collapseGameChat", "Collapse game chat", "Collapse duplicate game chat messages into a single line.", false, null);
        bool(cf, "collapsePlayerChat", "Collapse player chat", "Collapse duplicate player chat messages into a single line.", false, null);
        integer(cf, "maxRepeatedPublicChats", "Repeat filter", "Block player chat message if repeated this many times. 0 is off.", 0, 1000, null);
        bool(cf, "stripAccents", "Strip accents", "Remove accents before applying filters.", false, null);
        String ch = "chathistory";
        bool(ch, "retainChatHistory", "Retain chat history", "Retains chat history when logging in/out or world hopping.", true, null);
        bool(ch, "pmTargetCycling", "PM target cycling", "Pressing tab while sending a PM will cycle the target username based on PM history.", true, null);
        bool(ch, "copyToClipboard", "Copy to clipboard", "Add option on chat messages to copy them to clipboard.", true, null);
        bool(ch, "clearHistory", "Clear history option for all tabs", "Add 'Clear history' option chatbox tab buttons.", true, null);
        String cn = "chatnotification";
        String words = "Highlight lists";
        SECTION_DESCRIPTIONS.put(words, "Custom single word and regex filter lists.");
        text(cn, "highlightWordsString", "Highlight words", "Highlights the following words in chat, separated by commas.", "", words);
        text(cn, "highlightRegexString", "Highlight regex", "Highlights the following regular expressions in chat, one per line.", "", words);
        bool(cn, "highlightOwnName", "Highlight own name", "Highlights any instance of your username in chat.", true, null);
        bool(cn, "notifyOnOwnName", "Notify on own name", "Notifies you whenever someone mentions you by name.", false, null);
        bool(cn, "notifyOnHighlight", "Notify on highlight", "Notifies you whenever a highlighted word is matched.", false, null);
        bool(cn, "notifyOnTrade", "Notify on trade", "Notifies you whenever you are traded.", false, null);
        bool(cn, "notifyOnDuel", "Notify on duel", "Notifies you whenever you are challenged to a duel.", false, null);
        bool(cn, "notifyOnBroadcast", "Notify on broadcast", "Notifies you whenever you receive a broadcast message.", false, null);
        bool(cn, "notifyOnPM", "Notify on private message", "Notifies you whenever you receive a private message.", false, null);

        // RuneLite QuestHelperConfig items this helper has (the server ClientHudConfig keeps the same keys).
        String q = "questhelper";
        bool(q, "autoStartQuests", "Auto start helpers", "Automatically start the quest helper when you start a quest.", true, null);
        bool(q, "showOverlayPanel", "Display overlay on screen", "Show the panel with the current step in the top-left corner of the game.", true, null);
        bool(q, "showMiniMapArrow", "Display arrows", "Show the hint arrow over the next npc or place, and on the minimap.", true, null);
        bool(q, "showStepMessages", "Step messages in chat", "Write each new quest step in the chatbox.", true, null);

        // RuneLite StretchedModeConfig (group "stretchedmode"): the official keys, names, descriptions and defaults, word for word
        // (owner 2026-10-11 "net als de officiele versie"; the afternoon's own fixed-mode meanings were wrong).
        String st = "stretchedmode";
        bool(st, "keepAspectRatio", "Keep aspect ratio", "Keeps the aspect ratio when stretching.", false, null);
        bool(st, "increasedPerformance", "Increased performance mode", "Uses a fast algorithm when stretching, lowering quality but increasing performance.", false, null);
        bool(st, "integerScaling", "Integer scaling", "Forces use of a whole number scale factor when stretching.", false, null);
        // No @Range on RuneLite's scalingFactor: its spinner runs 0 .. Integer.MAX_VALUE (the 100 cap blocked 200%, night run 2026-10-12).
        // N187 (owner 2026-12-11 'Precies OSRS'): RuneLite's own description again - the slider does nothing in fixed.
        integer(st, "scalingFactor", "Resizable scaling",
            "In resizable mode, the game is reduced in size this much before it's stretched.",
            50, Integer.MAX_VALUE, null);

        // v4 (user 2026-10-12, layout version C): Gear Switcher + PK Hotkeys are ONE plugin page ("Bruine Bonen Technologia",
        // plugin id pkhotkeys). The stored keys keep their names (gearswitcher.* / pkhotkeys.*), so nobody loses a binding.
        String pk = "pkhotkeys";
        // Presets (UG's blue Preset / green Save buttons): whole-setup profiles, client only.
        add(pk, "profiles", PROFILES, "Presets", "Load or save your whole setup: scripts and keys.", "", "Presets", 0, null, null);
        // v5 (user 2026-10-12, layout version D): Scripts first, each with its own key in its header (Hotkey 1-15 are no
        // longer drawn under Hotkeys), then the PK HUD, Hotkeys, Target Overlay and Settings.
        String sc = "Scripts";
        bool(pk, "rightClickSetup", "[Easy Setup] Right Click Setup", "Right-click an item or prayer: 'Add Wear / Prayer ON / Prayer OFF to Script N' (N = Add to).", true, sc);
        String[] nums = new String[RspsScripts.COUNT];
        String[] numNames = new String[RspsScripts.COUNT];
        for (int n = 1; n <= RspsScripts.COUNT; n++) {
            nums[n - 1] = Integer.toString(n);
            numNames[n - 1] = "Script " + n;
        }
        choice(pk, "addTo", "Add to", "The script that right-click setup, Template and Wipe work on.", "1", nums, numNames, sc);
        add(pk, "scriptTools", SCRIPTTOOLS, "Template", "Templates and wipe for the script chosen at 'Add to'.", "", sc, 0, null, null);
        for (int n = 1; n <= RspsScripts.COUNT; n++) {
            add(pk, "script" + n, SCRIPTBOX, "Script " + n, "Script " + n + ": its steps, in order.", Integer.toString(n), sc, 0, null, null);
        }
        // v5 PK HUD (RspsPkHud): information only - it never clicks. The server switch allowCombatHints turns C/D/E off.
        String hud = "PK HUD";
        // DMM-HUD-OSRS/06 (owner 2026-12-05): the status panel and its row settings are gone; the prayer-tab outline stays.
        bool(pk, "hudPrayHighlight", "Highlight protect prayer", "Outlines the protect prayer against your target's weapon in your prayer tab. You click it yourself.", true, hud);
        bool(pk, "hudFightSummary", "Summary after a fight", "After a fight against a player: damage, hits into his protection, how well you prayed, your biggest mistake.", true, hud);
        // Hotkeys (v4 Hotkey Config).
        String hk = "Hotkeys";
        keybind(pk, "bind.toggleKey", "Start/Stop plugin", "Switches the whole plugin on or off.", "NONE", hk);
        keybind(pk, "bind.cancelKey", "Cancel running script", "Stops a script that is still waiting for its gear clicks.", "NONE", hk);
        keybind(pk, "bind.clearTargetKey", "Clear target", "Forgets your last target.", "NONE", hk);
        keybind(pk, "bind.attackKey", "Attack target", "Attacks the last target (melee or ranged: whatever you wield).", "CTRL+F1", hk);
        keybind(pk, "bind.stepUnderKey", "Step under target", "Walks onto the tile your last target stands on (one 'Walk here' click on that tile).", "CTRL+F6", hk);
        for (int n = 1; n <= RspsScripts.COUNT; n++) {
            // Drawn in the script's header (RspsScriptBox), skipped in this section by RspsSidebar.
            keybind(pk, "bind.script" + n + "Key", "Hotkey " + n, "Runs script " + n + ".", RspsScriptRunner.DEFAULT_KEYS[n - 1], hk);
        }
        // Target Overlay.
        String to = "Target Overlay";
        add(pk, "targetInfo", INFO, "Target", "The last player you attacked or cast on: target steps act on this player only.", "", to, 0, null, null);
        bool(pk, "showTargetBox", "Show target clickbox", "Draws a box around your target in the game.", true, to);
        colour(pk, "targetBoxColour", "Clickbox color", "Colour of the box and name around your target.", "00ffff", to);
        bool(pk, "fillTargetBox", "Fill clickbox", "Fills the target box with a see-through colour.", false, to);
        bool(pk, "showTargetName", "Show target name", "Writes your target's name above the box.", true, to);
        // Settings (v4 Main Config).
        String mc = "Settings";
        bool(pk, "ignoreDuplicateStarts", "Ignore duplicate starts", "Pressing a script's key again while it still runs does nothing.", true, mc);
        bool(pk, "setTargetRightClick", "Set target (right click)", "Adds 'Set target' to the right-click menu of other players.", true, mc);
        bool(pk, "chatMessages", "Chat messages", "Write in the chatbox what a key did or did not do.", true, mc);
        choice(pk, "chatLevel", "Chat detail", "Errors only: just what went wrong (no target, no food, ...). All: also what was switched. The same line is never repeated within 3 seconds.", "ERRORS",
            new String[]{"ERRORS", "ALL"}, new String[]{"Errors only", "All"}, mc);
        choice(pk, "accentColour", "Accent colour", "Colour of this page's section titles and buttons.", "ORANGE",
            new String[]{"ORANGE", "BLUE", "GREEN", "PURPLE"}, new String[]{"Orange", "Blue", "Green", "Purple"}, mc);
        // Quick keys: one action per key (prayers, special, food, potions).
        String bk = "Quick keys";
        keybind(pk, "bind.protectMagicKey", "Protect from Magic", "Turns Protect from Magic (Deflect Magic with curses) on or off.", "SHIFT+F6", bk);
        keybind(pk, "bind.protectMissilesKey", "Protect from Missiles", "Turns Protect from Missiles (Deflect Missiles) on or off.", "SHIFT+F7", bk);
        keybind(pk, "bind.protectMeleeKey", "Protect from Melee", "Turns Protect from Melee (Deflect Melee) on or off.", "SHIFT+F8", bk);
        keybind(pk, "bind.pietyKey", "Piety / Turmoil", "Turns Piety (Turmoil with curses) on or off.", "CTRL+SHIFT+F6", bk);
        keybind(pk, "bind.rigourKey", "Rigour", "Turns Rigour on or off (normal prayer book).", "CTRL+SHIFT+F7", bk);
        keybind(pk, "bind.auguryKey", "Augury", "Turns Augury on or off (normal prayer book).", "CTRL+SHIFT+F8", bk);
        keybind(pk, "bind.quickPrayersKey", "Quick prayers", "Turns your quick prayers on or off (like a click on the orb).", "CTRL+SHIFT+F9", bk);
        keybind(pk, "bind.specialKey", "Special attack", "Turns the special attack bar on or off.", "SHIFT+F9", bk);
        keybind(pk, "bind.vengeanceKey", "Vengeance", "Casts Vengeance (Lunar spellbook).", "CTRL+SHIFT+F10", bk);
        keybind(pk, "bind.eatKey", "Eat", "Eats one food from your inventory.", "SHIFT+F10", bk);
        bool(pk, "comboEat", "Combo eat", "The eat key also eats a cooked karambwan in the same tick, like a manual combo eat.", false, bk);
        keybind(pk, "bind.brewKey", "Saradomin brew", "Drinks a Saradomin brew (lowest dose first).", "SHIFT+F11", bk);
        keybind(pk, "bind.restoreKey", "Restore", "Drinks a super restore or prayer potion (lowest dose first).", "SHIFT+F12", bk);

        // v3.2 settings kept hidden (never drawn, never dispatched): the client turns them into scripts once
        // (RspsScriptRunner.migrate) and the server moves their keys to the script keys (ClientHudConfig migrateV4).
        String old = "Legacy";
        String[] sp = RspsPkData.SPELL_IDS;
        String[] spn = RspsPkData.SPELL_NAMES;
        String[][] spellDefaults = {{"A", "ICE_BARRAGE", "CTRL+F2"}, {"B", "BLOOD_BARRAGE", "CTRL+F3"}, {"C", "ICE_BLITZ", "CTRL+F4"}, {"D", "TELEPORT_BLOCK", "CTRL+F5"}};
        for (String[] d : spellDefaults) {
            choice(pk, "spell" + d[0], "Spell " + d[0], "v3 spell " + d[0] + ".", d[1], sp, spn, old);
            hide();
            keybind(pk, "bind.spell" + d[0] + "Key", "Spell " + d[0] + " key", "v3 spell key " + d[0] + ".", d[2], old);
            hide();
            choice(pk, "spell" + d[0] + "Mode", "Spell " + d[0] + " mode", "v3 spell mode " + d[0] + ".", "TARGET", RspsPkHotkeys.SPELL_MODES, RspsPkHotkeys.SPELL_MODE_NAMES, old);
            hide();
        }
        String[] pn = RspsPkData.withNone(RspsPkData.PRAYER_IDS, "NONE");
        String[] pnn = RspsPkData.withNone(RspsPkData.PRAYER_NAMES, "None");
        for (int n = 1; n <= RspsPkHotkeys.PRESETS; n++) {
            String[] d = RspsPkHotkeys.PRESET_DEFAULTS[n - 1]; // {key, gear, prayer1, prayer2, toggle, target, targetDo, spell}
            bool(pk, "preset" + n + "On", "On", "v3.2 preset " + n + ".", true, old);
            hide();
            keybind(pk, "bind.preset" + n + "Key", "Key", "v3.2 preset key " + n + ".", d[0], old);
            hide();
            choice(pk, "preset" + n + "Gear", "Gear set", "v3.2", d[1], RspsPkHotkeys.PRESET_GEAR, RspsPkHotkeys.PRESET_GEAR_NAMES, old);
            hide();
            choice(pk, "preset" + n + "PrayerOne", "Prayer 1", "v3.2", d[2], pn, pnn, old);
            hide();
            choice(pk, "preset" + n + "PrayerTwo", "Prayer 2", "v3.2", d[3], pn, pnn, old);
            hide();
            bool(pk, "preset" + n + "PrayerToggle", "Prayer on/off", "v3.2", Boolean.parseBoolean(d[4]), old);
            hide();
            bool(pk, "preset" + n + "Target", "Last target", "v3.2", Boolean.parseBoolean(d[5]), old);
            hide();
            choice(pk, "preset" + n + "TargetDo", "Target step", "v3.2", d[6], RspsPkHotkeys.TARGET_DO, RspsPkHotkeys.TARGET_DO_NAMES, old);
            hide();
            choice(pk, "preset" + n + "Spell", "Spell", "v3.2", d[7], sp, spn, old);
            hide();
        }

        String l = "loottracker";
        choice(l, "priceType", "Price type", "What type of price to use for calculating value.", "GRAND_EXCHANGE",
            new String[]{"GRAND_EXCHANGE", "HIGH_ALCHEMY"}, new String[]{"Grand Exchange", "High Alchemy"}, null);
        bool(l, "showPriceType", "Show price type", "Whether to show a GE: or HA: next to the total values in the tracker.", false, null);
        String ignored = "Ignored entries";
        SECTION_DESCRIPTIONS.put(ignored, "The ignored items and sources.");
        text(l, "ignoredItems", "Ignored items", "Configures which items should be ignored when calculating loot prices.", "", ignored);
        text(l, "ignoredEvents", "Ignored loot sources", "Hide specific NPCs or sources of loot in the loot tracker (e.g., goblin, barrows chest, H.A.M. member).", "", ignored);
        bool(l, "showRaidsLootValue", "Show chat message for raids loot", "Adds a chat message that displays the value of your loot at the end of the raid.", true, null);
        bool(l, "syncPanel", "Remember loot", "Saves loot between client sessions.", true, null);
        bool(l, "npcKillChatMessage", "Show chat message for NPC kills", "Adds a chat message with monster name and kill value when receiving loot from an NPC kill.", false, null);
        bool(l, "pvpKillChatMessage", "Show chat message for PvP kills", "Adds a chat message with player name and kill value when receiving loot from a player kill.", false, null);

        // RuneLite TimersAndBuffsConfig (1.13.10): its four sections; items without a position sort by name inside their section. Left
        // out: what this server does not have (server BuffTimers names them).
        String t = "timers";
        String bosses = "Bosses";
        String potions = "Potions & consumables";
        String spells = "Spells";
        String misc = "Miscellaneous";
        SECTION_DESCRIPTIONS.put(bosses, "Timers and buffs related to bosses.");
        SECTION_DESCRIPTIONS.put(potions, "Timers and buffs related to potions/consumables/boosts.");
        bool(t, "showTzhaarTimers", "Fight caves and inferno timers", "Display elapsed time in the fight caves and inferno.", true, bosses);
        bool(t, "showGodWarsAltar", "God wars altar timer", "Configures whether god wars altar timer is displayed.", true, bosses);
        bool(t, "showAntiFire", "Antifire timer", "Configures whether antifire timer is displayed.", true, potions);
        bool(t, "showAntipoison", "Antipoison/venom timers", "Configures whether timers for poison and venom protection are displayed.", true, potions);
        bool(t, "showBlessedCrystalScarab", "Blessed crystal scarab timer", "Configures whether blessed crystal scarab timer is displayed.", true, potions);
        bool(t, "showGoading", "Goading potion timer", "Configures whether goading potion timer is displayed.", true, potions);
        bool(t, "showImbuedHeart", "Imbued heart timer", "Configures whether imbued heart timer is displayed.", true, potions);
        bool(t, "showLiquidAdrenaline", "Liquid adrenaline timer", "Configures whether liquid adrenaline timer is displayed.", true, potions);
        bool(t, "showMenaphiteRemedy", "Menaphite remedy timer", "Configures whether menaphite remedy timer is displayed.", true, potions);
        bool(t, "showOverload", "Overload timer", "Configures whether overload timer is displayed.", true, potions);
        bool(t, "showPrayerEnhance", "Prayer enhance timer", "Configures whether prayer enhance timer is displayed.", true, potions);
        bool(t, "showPrayerRegeneration", "Prayer regeneration timer", "Configures whether prayer regeneration timer is displayed.", true, potions);
        bool(t, "showSilkDressing", "Silk dressing timer", "Configures whether silk dressing timer is displayed.", true, potions);
        bool(t, "showStamina", "Stamina timer", "Configures whether stamina timer is displayed.", true, potions);
        bool(t, "showSurgePotion", "Surge potion timer", "Configures whether surge potion timer is displayed.", true, potions);
        bool(t, "showCharge", "Charge timer", "Configures whether to show a timer for the charge spell.", true, spells);
        bool(t, "showMagicImbue", "Magic imbue timer", "Configures whether magic imbue timer is displayed.", true, spells);
        bool(t, "showSpellbookSwap", "Spellbook swap timer", "Configures whether spellbook swap timer is displayed.", true, spells);
        bool(t, "showVengeanceActive", "Vengeance active", "Configures whether an indicator for vengeance being active is displayed.", true, spells);
        bool(t, "showVengeance", "Vengeance timer", "Configures whether vengeance and vengeance other timer is displayed.", true, spells);
        bool(t, "showBurnDamageAccumulated", "Burn damage accumulated", "Configures whether the accumulated burn damage on the local player is displayed.", true, misc);
        // RuneLite's default is off; on here: the owner asked for the next burn hit with its countdown (2026-10-09).
        bool(t, "showBurnDamageNextHit", "Burn damage next hit", "Configures whether the next hit of burn damage on the local player is displayed.", true, misc);
        bool(t, "showDfsSpecial", "Dragonfire shield special timer", "Configures whether the special attack cooldown timer for the dragonfire shield is displayed.", true, misc);
        bool(t, "showFreezes", "Freeze timer", "Configures whether freeze timer is displayed.", true, misc);
        bool(t, "showPickpocketStun", "Pickpocket stun timer", "Configures whether pickpocket stun timer is displayed.", true, misc);
        // RuneLite's separate Poison plugin infobox (next damage + time to it), kept with the other timers here.
        bool(t, "showPoison", "Poison/Venom", "Shows poison and venom with the next hit's damage and the time until it lands.", true, misc);
        bool(t, "showStaffOfTheDead", "Staff of the dead timer", "Configures whether staff of the dead timer is displayed.", true, misc);
        bool(t, "showTeleblock", "Teleblock timer", "Configures whether teleblock timer is displayed.", true, misc);
        bool(t, "showHomeMinigameTeleports", "Teleport cooldown timers", "Configures whether timers for home and minigame teleport cooldowns are displayed.", true, misc);
    }

    /** Read by the sidebar (Swing thread) while the game thread writes: a concurrent map. */
    private static final Map<String, String> values = new java.util.concurrent.ConcurrentHashMap<String, String>();

    private static final List<Pattern> highlighted = new ArrayList<Pattern>();
    private static final List<Pattern> hidden = new ArrayList<Pattern>();
    /** The same lists as typed (lower case), for the sidebar. */
    static final List<String> highlightedNames = new ArrayList<String>();
    static final List<String> hiddenNames = new ArrayList<String>();

    /** Bumped on every change, so the sidebar and the label cache know when to refresh. */
    static volatile int revision;

    private RspsHudConfig() {
    }

    /** N610: RuneLite ToA Extended (ca.plugins.toaextended.ToaExtendedConfig) - the 12 sections, all closedByDefault. */
    static final String[] TOAEXT_SECTIONS = {"Zebak", "Kephri", "Baba", "Akkha", "Warden Phase 2", "Warden Phase 3", "Scabaras Challenge", "Apmeken Challenge", "Het Challenge", "Prayer", "Recolor Sarcophagus", "Miscellaneous"};

    static {
        // N610 (owner 13-11 'toa extended plugin van runelite volledig geen namaak maar exact'): the 114 ConfigItems of
        // ToaExtendedConfig, same keyName/name/description/default/section; generated by work/claude-scripts/toaext_settings_gen.py.
        SECTION_DESCRIPTIONS.put("toaextended/Zebak", "Zebak configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Kephri", "Kephri configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Baba", "Baba configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Akkha", "Akkha configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Warden Phase 2", "Warden phase 2 configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Warden Phase 3", "Warden phase 3 configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Scabaras Challenge", "Scabaras configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Apmeken Challenge", "Apmeken configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Het Challenge", "Het configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Prayer", "Prayer configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Recolor Sarcophagus", "Sarcophagus recolor configuration.");
        SECTION_DESCRIPTIONS.put("toaextended/Miscellaneous", "Miscellaneous configurations.");
        String x = "toaextended";
        bool(x, "zebakPrayerIndicator", "Prayer Overlay", "Enable prayer overlays for Zebak.<br>Requires prayer mode config to be set.", false, "Zebak");
        bool(x, "zebakHealthCounter", "Health Counter", "Overlay hp until next phase.<br>Requires boss hp bar in-game setting turned on.", false, "Zebak");
        choice(x, "zebakBloodCloudTile", "Blood Cloud Tile", "Highlight blood cloud tiles.", "OFF", new String[]{"TILE", "TRUE_TILE", "OFF"}, new String[]{"Tile", "True Tile", "Off"}, "Zebak");
        choice(x, "zebakWaveTile", "Wave Tile", "Highlight wave tiles.", "OFF", new String[]{"TILE", "TRUE_TILE", "OFF"}, new String[]{"Tile", "True Tile", "Off"}, "Zebak");
        bool(x, "zebakProjectileTiles", "Projectile Tile", "Highlight where rocks, jugs, and poison will land.", false, "Zebak");
        bool(x, "zebakBloodMagicOutline", "Blood Magic Outline", "Outline blood magic for visibility.", false, "Zebak");
        bool(x, "zebakJugOutline", "Jug Outline", "Outline jugs.", false, "Zebak");
        bool(x, "zebakBoulderOutline", "Boulder Outline", "Outline boulders.", false, "Zebak");
        bool(x, "zebakHideWaves", "Hide Wave", "Prevent rendering waves.<br>Use with wave tile highlighting.", false, "Zebak");
        choice(x, "kephriAttackCounter", "Attack Counter", "Overlay Kephri with an attack counter.", "OFF", new String[]{"MEDIC", "DEFAULT", "OFF"}, new String[]{"Medic", "Default", "Off"}, "Kephri");
        choice(x, "kephriFireballTiles", "Fireball Tile", "Highlight where fireball projectiles will land.<br>Includes bomber scarabs.", "OFF", new String[]{"AERIAL", "DEFAULT", "OFF"}, new String[]{"Aerial", "Default", "Off"}, "Kephri");
        bool(x, "kephriEggTiles", "Egg Tile", "Highlight egg explosion radius tiles.", false, "Kephri");
        bool(x, "kephriDungOutline", "Dung Outline", "Outline Kephri and player when targetted by dung attack.", false, "Kephri");
        bool(x, "kephriOverlordOutline", "Overlord Outline", "Outline overlord scarabs.", false, "Kephri");
        bool(x, "kephriScarabSwarmOutline", "Swarm Outline", "Outline scarab swarms.", false, "Kephri");
        bool(x, "kephriHideFireballProjectile", "Hide Fireball", "Prevent rendering fireballs.<br>Use with fireball tile highlighting.", false, "Kephri");
        bool(x, "kephriHideBomberScarabProjectile", "Hide Bomber Scarab", "Prevent rendering bomber scarabs.<br>Use with fireball tile highlighting.", false, "Kephri");
        bool(x, "kephriHideUnattackableScarabSwarm", "Hide Unattackable Swarm", "Prevent rendering unattackable swarms.", false, "Kephri");
        bool(x, "kephriHideAgileScarabNpc", "Hide Agile Scarab", "Prevent rendering agile scarabs.", false, "Kephri");
        bool(x, "kephriHideAgileScarabProjectile", "Hide Agile Scarab Projectile", "Prevent rendering agile scarab projectiles.", false, "Kephri");
        bool(x, "babaHealthCounter", "Health Counter", "Overlay hp until next phase.<br>Requires boss hp bar in-game setting turned on.", false, "Baba");
        choice(x, "babaTile", "Baba Tile", "Highlight Baba's tile.", "OFF", new String[]{"TILE", "TRUE_TILE", "OFF"}, new String[]{"Tile", "True Tile", "Off"}, "Baba");
        bool(x, "babaShockwaveTiles", "Shockwave Tile", "Highlight where shockwaves will hit.", false, "Baba");
        bool(x, "babaNonWeakenedRollingBoulderTiles", "Rolling Boulder Tile", "Highlight non-weakened rolling boulders.", false, "Baba");
        bool(x, "babaFallingBoulderTiles", "Falling Boulder Tile", "Highlight where falling boulders will land.", false, "Baba");
        bool(x, "babaSarcophagusTiles", "Sarcophagus Projectile Tile", "Highlight where projectiles will land.", false, "Baba");
        bool(x, "babaRubbleTiles", "Rubble Tile", "Highlight perimiter of rubble.", false, "Baba");
        bool(x, "babaBananaPeelTiles", "Banana Peel Tile", "Highlight banana peels.", false, "Baba");
        bool(x, "babaBabaSpecOutline", "Boulder Throw Outline", "Outline Baba when she throws a boulder.", false, "Baba");
        bool(x, "babaBaboonOutline", "Baboon Outline", "Outline baboons.", false, "Baba");
        bool(x, "babaHideNonWeakenedRollingBoulders", "Hide Rolling Boulder", "Prevent rendering non-weakened boulders.<br>Use with rolling boulder tile highlighting.", false, "Baba");
        bool(x, "babaHideRollingBoulderProjectiles", "Hide Rolling Boulder Projectile", "Prevent rendering rolling boulder projectiles.", false, "Baba");
        bool(x, "babaHideFallingBoulders", "Hide Falling Boulder", "Prevent rendering falling boulders.<br>Use with falling boulder tile highlighting.", false, "Baba");
        bool(x, "babaHideBaboonProjectiles", "Hide Baboon Projectile", "Prevent rendering baboon projectiles.", false, "Baba");
        bool(x, "akkhaPrayerIndicator", "Prayer Overlay", "Enable prayer overlays for Akkha.<br>Requires prayer mode config to be set.", false, "Akkha");
        bool(x, "akkhaHealthCounter", "Health Counter", "Overlay hp until next phase.<br>Requires boss hp bar in-game setting turned on.", false, "Akkha");
        choice(x, "akkhaTile", "Akkha Tile", "Highlight Akkha's tile with color indicating attack style.", "OFF", new String[]{"TILE", "TRUE_TILE", "OFF"}, new String[]{"Tile", "True Tile", "Off"}, "Akkha");
        bool(x, "akkhaSpecialAttackOutline", "Special Attack Outline", "Outline Akkha when a special attack is imminent.<br>Trailing orbs or memory blast.", false, "Akkha");
        bool(x, "akkhaAttackTickCounter", "Attack Tick Counter", "Overlay ticks until Akkha's next attack on player.<br>Step back invocation.", false, "Akkha");
        bool(x, "akkhaMemoryBlastTracker", "Memory Blast Tracker", "Highlight the memorized tiles.", false, "Akkha");
        bool(x, "akkhaUnstableOrbRadius", "Unstable Orb Radius", "Highlight radius of unstable orbs.", false, "Akkha");
        integer(x, "akkhaRadiusDistance", "Radius Distance", "How many tiles to highlight.", 3, 0, 7, "Akkha");
        choice(x, "akkhaUnstableOrbTiles", "Unstable Orb Tile", "Highlight unstable orbs.", "OFF", new String[]{"TILE", "TRUE_TILE", "OFF"}, new String[]{"Tile", "True Tile", "Off"}, "Akkha");
        bool(x, "akkhaHideUnstableOrbs", "Hide Unstable Orbs", "Prevent rendering unstable orbs.<br>Use with unstable orb highlighting.", false, "Akkha");
        bool(x, "wardenP2PrayerIndicator", "Prayer Overlay", "Enable prayer overlays for Wardens.<br>Requires prayer mode config to be set.", false, "Warden Phase 2");
        bool(x, "wardenP2HealthCounter", "Health Counter", "Overlay hp until next phase.<br>Requires boss hp bar in-game setting turned on.", false, "Warden Phase 2");
        bool(x, "wardenCoreTickTimer", "Warden Core Tick Timer", "Overlay warden core with a tick timer.", false, "Warden Phase 2");
        bool(x, "wardenTile", "Warden Tile", "Highlight warden's tile.", false, "Warden Phase 2");
        bool(x, "wardenCoreTile", "Warden Core Tile", "Highlight warden core tile.", false, "Warden Phase 2");
        bool(x, "wardenBlackSkullProjectileTile", "Black Skull Projectile Tile", "Highlight black skull projectile.", false, "Warden Phase 2");
        bool(x, "wardenLightningProjectileTile", "Lightning Projectile Tile", "Highlight obelisk's lightning projectile.", false, "Warden Phase 2");
        bool(x, "wardenHideLightningTiles", "Hide Lightning Tile", "Prevent rendering lightning gfx objects.<br>Use with lightning tile highlighting.", false, "Warden Phase 2");
        bool(x, "wardenHideLightningProjectiles", "Hide Lightning Projectile", "Prevent rendering lightning projectiles.<br>Use with lightning tile highlighting.", false, "Warden Phase 2");
        bool(x, "wardenP3PrayerIndicator", "Prayer Overlay", "Enable prayer overlays for Wardens.<br>Requires prayer mode config to be set.", false, "Warden Phase 3");
        bool(x, "wardenP3HealthCounter", "Health Counter", "Overlay hp until next phase.<br>Requires boss hp bar in-game setting turned on.", false, "Warden Phase 3");
        bool(x, "wardenSlamIndicator", "Warden Slam Indicator", "Indicate where to stand when slamming starts/resumes.<br>Insanity invocation.", false, "Warden Phase 3");
        bool(x, "wardenEnergySiphonTickTimer", "Siphon Tick Timer", "Overlay energy siphons with a tick timer.<br>Solo and Insanity invocation.", false, "Warden Phase 3");
        bool(x, "wardenEnergySiphonProjectileTile", "Siphon Projectile Tile", "Highlight energy siphon projectiles.", false, "Warden Phase 3");
        bool(x, "wardenBabaFallingBoulderTile", "Boulder Tile", "Highlight Phantom Baba's falling boulder.", false, "Warden Phase 3");
        choice(x, "wardenKephriFireballTile", "Fireball Tile", "Highlight Phantom Kephri's fireball.", "OFF", new String[]{"AERIAL", "DEFAULT", "OFF"}, new String[]{"Aerial", "Default", "Off"}, "Warden Phase 3");
        bool(x, "wardenRedLightningTiles", "Red Lightning Tile", "Highlight red lightning gfx objects.<br>Insanity phase.", false, "Warden Phase 3");
        bool(x, "wardenHideTileDebrisProjectile", "Hide Tile Debris Projectile", "Prevent rendering tile debris projectiles.<br>Insanity phase.", false, "Warden Phase 3");
        bool(x, "wardenHideEnergySiphonProjectile", "Hide Siphon Projectile", "Prevent rendering energy siphon projectiles.", false, "Warden Phase 3");
        bool(x, "wardenHideEnergySiphonChargeProjectiles", "Hide Charge Projectile", "Prevent rendering energy siphon charge projectiles.", false, "Warden Phase 3");
        bool(x, "wardenHideDeadEnergySiphon", "Hide Dead Siphon", "Prevent rendering dead energy siphons.", false, "Warden Phase 3");
        bool(x, "wardenHideBabaFallingBoulders", "Hide Baba Boulder", "Prevent rendering Phantom Baba's falling boulders.<br>Use with boulder tile highlighting.", false, "Warden Phase 3");
        bool(x, "wardenHideKephriFireballProjectile", "Hide Kephri Fireball", "Prevent rendering Phantom Kephri's fireballs.<br>Use with fireball tile highlighting.", false, "Warden Phase 3");
        bool(x, "wardenHideZebakProjectile", "Hide Zebak Projectile", "Prevent renndering Zebak's range and mage projectiles.<br>Use with prayer overlay.", false, "Warden Phase 3");
        bool(x, "wardenHideRedLightning", "Hide Red Lightning", "Prevent rendering red lightning gfx objects.<br>Insanity phase. Use with red lighting tile highlighting.", false, "Warden Phase 3");
        bool(x, "scabarasAdditionPuzzle", "Addition Puzzle Solver", "Toggle the addition puzzle solver.", false, "Scabaras Challenge");
        bool(x, "scabarasLightPuzzle", "Light Puzzle Solver", "Toggle the light puzzle solver.", false, "Scabaras Challenge");
        bool(x, "scabarasSequencePuzzle", "Sequence Puzzle Solver", "Toggle the sequence puzzle solver.", false, "Scabaras Challenge");
        bool(x, "scabarasObeliskPuzzle", "Obelisk Puzzle Solver", "Toggle the obelisk puzzle solver.", false, "Scabaras Challenge");
        bool(x, "scabarasObeliskFallingRocksHighlight", "Obelisk Falling Rocks Tile", "Outline tile of falling rocks.", false, "Scabaras Challenge");
        bool(x, "scabarasMatchingPuzzle", "Matching Puzzle Solver", "Toggle the matching puzzle solver.", false, "Scabaras Challenge");
        bool(x, "scabarasHighlightEntrance", "Highlight Entrance", "Highlight the entrance to skip obelisks.", false, "Scabaras Challenge");
        bool(x, "apmekenBaboonOutline", "Baboon Outline", "Highlight baboons.", false, "Apmeken Challenge");
        bool(x, "apmekenVolatileBaboonTiles", "Volatile Baboon Tile", "Highlight the tiles of the explode radius.", false, "Apmeken Challenge");
        bool(x, "apmekenRoofVentOutline", "Roof/Vent Outline", "Outline vents and roof support.", false, "Apmeken Challenge");
        bool(x, "apmekenRepairMenuEntry", "Repair Roof Menu Entry", "Deprioritize menu entry when inactive.", false, "Apmeken Challenge");
        bool(x, "hetDepositPickaxe", "Deposit-Pickaxe", "Automatically swap to Deposit-pickaxe when a pickaxe is in your inventory.", false, "Het Challenge");
        bool(x, "hetCasterStatueBeamTimer", "Caster Statue Beam Timer", "Overlay caster statue with a count down timer.", false, "Het Challenge");
        bool(x, "hetMirrorOutline", "Mirror Outline", "Highlight mirrors you can pick up.", false, "Het Challenge");
        bool(x, "hetOrbOfDarknessTiles", "Orb of Darkness Tile", "Highlight orb of darkness tiles.", false, "Het Challenge");
        bool(x, "hetHideOrbsOfDarkness", "Hide Orbs of Darkness", "Prevent rendering orbs of darkness.", false, "Het Challenge");
        choice(x, "prayerMode", "Prayer Mode", "Types of overlays to use to indicate prayers.", "OFF", new String[]{"WIDGET", "INFO_BOX", "ALL", "OFF"}, new String[]{"Widget", "Infobox", "All", "Off"}, "Prayer");
        bool(x, "prayerDescendingBoxes", "Descending Boxes (Guitar Hero)", "Overlay descending boxes on prayer widgets.", false, "Prayer");
        bool(x, "prayerNonPriority", "Non-Priority Boxes (Guitar Hero)", "Show boxes for all upcoming attacks.<br>Requires descending boxes to be enabled.", false, "Prayer");
        colour(x, "prayerBoxColor", "Box Color", "Color of boxes that have > 1 ticks remaining.", "ffc800", "Prayer");
        colour(x, "prayerBoxWarnColor", "Box Warning Color", "Color of boxes that have 1 tick remaining.", "ff0000", "Prayer");
        bool(x, "sarcophagusRecolorWhite", "Recolor White", "Recolor white sarcophagus.", false, "Recolor Sarcophagus");
        colour(x, "sarcophagusWhiteRecolor", "Color", "Color to replace white sarcophagus with.", "edb117", "Recolor Sarcophagus");
        bool(x, "sarcophagusRecolorMyPurple", "Recolor Purple (Mine)", "Recolor purple sarcophagus.<br>When the sarcophagus is my loot.", false, "Recolor Sarcophagus");
        colour(x, "sarcophagusMyPurpleRecolor", "Color", "Color to replace purple sarcophagus with.<br>When the sarcophagus is my loot.", "c0147c", "Recolor Sarcophagus");
        bool(x, "sarcophagusRecolorOtherPurple", "Recolor Purple (Other)", "Recolor purple sarcophagus.<br>When the sarcophagus is not my loot.", false, "Recolor Sarcophagus");
        colour(x, "sarcophagusOtherPurpleRecolor", "Color", "Color to replace purple sarcophagus with.<br>When the sarcophagus is not my loot.", "115898", "Recolor Sarcophagus");
        bool(x, "sarcophagusRecolorLoot", "Recolor Loot", "Recolor purple sarcophagus based on loot.", false, "Recolor Sarcophagus");
        colour(x, "sarcophagusLightbearerColor", "Lightbearer", "Color to use when loot is a lightbearer.", "ffff00", "Recolor Sarcophagus");
        colour(x, "sarcophagusElidinisWardColor", "Elidinis' Ward", "Color to use when loot is Elidinis' Ward.", "ffff00", "Recolor Sarcophagus");
        colour(x, "sarcophagusOsmumtensFangColor", "Osmumten's Fang", "Color to use when loot is Osmumten's Fang.", "ff8700", "Recolor Sarcophagus");
        colour(x, "sarcophagusMasoriMaskColor", "Masori Mask", "Color to use when loot is a Masori Mask.", "ff8700", "Recolor Sarcophagus");
        colour(x, "sarcophagusMasoriChapsColor", "Masori Chaps", "Color to use when loot is a Masori Chaps.", "ff0000", "Recolor Sarcophagus");
        colour(x, "sarcophagusMasoriBodyColor", "Masori Body", "Color to use when loot is a Masori Body.", "ff0000", "Recolor Sarcophagus");
        colour(x, "sarcophagusTumekensShadowColor", "Tumeken's Shadow", "Color to use when loot is Tumeken's Shadow.", "ff0000", "Recolor Sarcophagus");
        bool(x, "sarcophagusHideLoot", "Hide Loot", "Prevent rendering loot animation and chatbox text.<br>Only active when purple is mine.", false, "Recolor Sarcophagus");
        bool(x, "hideFadeTransition", "Hide Fade Transition", "Hide the room fade transitions.", false, "Miscellaneous");
        bool(x, "hideHpOrbs", "Hide HP Orbs", "Hide the HP orbs in the HUD.", false, "Miscellaneous");
        choice(x, "quickProceedSwaps", "Menu Swaps", "Menu entry swaps for entering/exiting etc.", "OFF", new String[]{"ON", "SPEEDRUN", "OFF"}, new String[]{"On", "Speedrun", "Off"}, "Miscellaneous");
        choice(x, "fontStyle", "Font Style", "Font style of most text overlays.", "BOLD", new String[]{"BOLD", "ITALIC", "PLAIN"}, new String[]{"Bold", "Italic", "Plain"}, "Miscellaneous");
        integer(x, "fontSize", "Font Size", "Font size of most text overlays.", 12, 12, Integer.MAX_VALUE, "Miscellaneous");
        colour(x, "dangerOutlineColor", "Danger Outline", "Color used to mark \"dangerous\" tiles.", "ff0000", "Miscellaneous");
        colour(x, "dangerFillColor", "Danger Fill", "Color used to mark \"dangerous\" tiles.", "14ff0000", "Miscellaneous");
        colour(x, "tileOutlineColor", "Tile Outline", "Color used to outline npc tiles.", "000000", "Miscellaneous");
        colour(x, "tileFillColor", "Tile Fill", "Color used to fill npc tiles.", "0a000000", "Miscellaneous");
    }

    static {
        // RUNELITE-PLUGINS-12/05: RuneLite AntiDragConfig (dragDelay has no @Range; one game tick = 30 client ticks).
        String a = "antidrag";
        integer(a, "dragDelay", "Drag delay", "Configures the inventory drag delay in client ticks (20ms).", 30, 600, null);
        bool(a, "onShiftOnly", "On shift only", "Configures whether to only adjust the delay while holding shift.", true, null);
        bool(a, "disableOnCtrl", "Disable on control pressed", "Configures whether to ignore the delay while holding control.", false, null);

        // RUNELITE-PLUGINS-12/01: RuneLite TileIndicatorsConfig, its three sections in position order.
        String t = "tileindicators";
        String dest = "Destination tile";
        String hover = "Hovered tile";
        String current = "Current tile";
        SECTION_DESCRIPTIONS.put(dest, "Destination tile configuration.");
        SECTION_DESCRIPTIONS.put(hover, "Hovered tile configuration.");
        SECTION_DESCRIPTIONS.put(current, "Current tile configuration.");
        bool(t, "highlightDestinationTile", "Highlight destination tile", "Highlights tile player is walking to.", true, dest);
        colour(t, "highlightDestinationColor", "Highlight color", "Configures the highlight color of current destination.", "ff808080", dest);
        colour(t, "destinationTileFillColor", "Fill color", "Configures the fill color of destination tile.", "32000000", dest);
        decimal(t, "destinationTileBorderWidth", "Border width", "Width of the destination tile marker border.", 2.0, dest);
        bool(t, "highlightHoveredTile", "Highlight hovered tile", "Highlights tile player is hovering with mouse.", false, hover);
        colour(t, "highlightHoveredColor", "Highlight color", "Configures the highlight color of hovered tile.", "00000000", hover);
        colour(t, "hoveredTileFillColor", "Fill color", "Configures the fill color of hovered tile.", "32000000", hover);
        decimal(t, "hoveredTileBorderWidth", "Border width", "Width of the hovered tile marker border.", 2.0, hover);
        bool(t, "highlightCurrentTile", "Highlight true tile", "Highlights true tile player is on as seen by server.", false, current);
        colour(t, "highlightCurrentColor", "Highlight color", "Configures the highlight color of current true tile.", "ff00ffff", current);
        colour(t, "currentTileFillColor", "Fill color", "Configures the fill color of current true tile.", "32000000", current);
        decimal(t, "currentTileBorderWidth", "Border width", "Width of the true tile marker border.", 2.0, current);

        // RUNELITE-PLUGINS-12/02 + /16: RuneLite GroundMarkerConfig (markerColor @Alpha yellow; enabled by default); minimap,
        // import/export/clear on the world map orb and Label / Color per tile in RspsGroundMarkers.
        String m = "groundmarkers";
        colour(m, "markerColor", "Tile color", "The default color for marked tiles.", "ffffff00", null);
        bool(m, "drawOnMinimap", "Draw tiles on minimap", "Configures whether marked tiles should be drawn on minimap.", false, null);
        bool(m, "showImportExport", "Show import/export/clear options", "Show the Import, Export, and Clear options on the world map orb right-click menu.", true, null);
        decimal(m, "borderWidth", "Border width", "Width of the marked tile border.", 2.0, null);
        integer(m, "fillOpacity", "Fill opacity", "Opacity of the tile fill color.", 50, 255, null);

        // RUNELITE-PLUGINS-12/04: RuneLite XpTrackerConfig (XP Tracker enabled by default). Not here:
        // Wise Old Man (another game's hiscores) and intermediate level markers (only with a goal of 2+ levels; no goals here).
        String xp = "xptracker";
        bool(xp, "logoutPausing", "Pause on logout", "Configures whether skills should pause on logout.", true, null);
        bool(xp, "saveState", "Save between sessions", "Saves xp trackers between sessions.", true, null);
        bool(xp, "hideMaxed", "Hide maxed skills", "XP tracker will no longer track level 99 skills.", false, null);
        integer(xp, "pauseSkillAfter", "Auto pause after", "Configures how many minutes passes before pausing a skill while in game and there's no XP, 0 means disabled.", 0, Integer.MAX_VALUE, null);
        integer(xp, "resetSkillRateAfter", "Auto reset after", "Configures how many minutes passes before resetting a skill's per hour rates while in game and there's no XP, 0 means disabled.", 0, Integer.MAX_VALUE, null);
        choice(xp, "xpPanelLabel1", "Top-left XP info label", "Configures the information displayed in the top-left of XP info box.", "XP_GAINED", RspsXpTracker.PANEL_LABELS, RspsXpTracker.PANEL_LABEL_NAMES, null);
        choice(xp, "xpPanelLabel2", "Top-right XP info label", "Configures the information displayed in the top-right of XP info box.", "XP_LEFT", RspsXpTracker.PANEL_LABELS, RspsXpTracker.PANEL_LABEL_NAMES, null);
        choice(xp, "xpPanelLabel3", "Bottom-left XP info label", "Configures the information displayed in the bottom-left of XP info box.", "XP_HOUR", RspsXpTracker.PANEL_LABELS, RspsXpTracker.PANEL_LABEL_NAMES, null);
        choice(xp, "xpPanelLabel4", "Bottom-right XP info label", "Configures the information displayed in the bottom-right of XP info box.", "ACTIONS_LEFT", RspsXpTracker.PANEL_LABELS, RspsXpTracker.PANEL_LABEL_NAMES, null);
        choice(xp, "progressBarLabel", "Progress bar label", "Configures the info box progress bar to show time to goal or percentage complete.", "PERCENTAGE", RspsXpTracker.BAR_LABELS, RspsXpTracker.BAR_LABEL_NAMES, null);
        choice(xp, "progressBarTooltipLabel", "Tooltip label", "Configures the info box progress bar tooltip to show time to goal or percentage complete.", "TIME_TO_LEVEL", RspsXpTracker.BAR_LABELS, RspsXpTracker.BAR_LABEL_NAMES, null);
        bool(xp, "prioritizeRecentXpSkills", "Move recently trained skills to top", "Configures whether skills should be organized by most recently gained XP.", false, null);
        // 12/21 Add to canvas: XpTrackerConfig overlaySection (onScreenDisplayMode XP_GAINED, onScreenDisplayModeBottom XP_HOUR).
        bool(xp, "skillTabOverlayMenuOptions", "Add skill tab canvas menu option", "Configures whether a menu option to show/hide canvas XP trackers will be added to skills on the skill tab.", true, "Overlay");
        choice(xp, "onScreenDisplayMode", "On-screen tracker display mode (top)", "Configures the information displayed in the first line of on-screen XP overlays.", "XP_GAINED", RspsXpTracker.PANEL_LABELS, RspsXpTracker.PANEL_LABEL_NAMES, "Overlay");
        choice(xp, "onScreenDisplayModeBottom", "On-screen tracker display mode (bottom)", "Configures the information displayed in the second line of on-screen XP overlays.", "XP_HOUR", RspsXpTracker.PANEL_LABELS, RspsXpTracker.PANEL_LABEL_NAMES, "Overlay");

        // RUNELITE-PLUGINS-12/10: PvpPerformanceTrackerConfig (Matsyir). Not here: PvP-Hub upload, Gear & Ammo and Levels (the
        // server measures every attack, nothing is guessed), colour presets, ghost barrages (robe hits = /19, KO chances = /46).
        String pv = "pvpperformancetracker";
        bool(pv, "showFightHistoryPanel", "Show Fight History Panel", "Enables the side-panel which displays your most recent fight and their tracked statistics.", true, "Visual Styling");
        integer(pv, "fightHistoryLimit", "Max Saved Fights", "Maximum number of previous fights to be saved, included in total/avg stats.", 100, 1, 200, "Visual Styling");
        bool(pv, "statisticLineEnabled_OFF_PRAY", "Enable Off-Pray", "The Off-Pray statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        bool(pv, "statisticLineEnabled_EXPECTED_DMG", "Enable Expected Dmg", "The Expected Dmg statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        bool(pv, "statisticLineEnabled_DMG_DEALT", "Enable Dmg Dealt", "The Dmg Dealt statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        bool(pv, "statisticLineEnabled_MAGIC_HITS", "Enable Magic Hits", "The Magic Hits statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        bool(pv, "statisticLineEnabled_OFFENSIVE_PRAY", "Enable Offensive Pray", "The Offensive Pray statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        bool(pv, "statisticLineEnabled_HP_HEALED", "Enable HP Healed", "The HP Healed statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        // RUNELITE-PLUGINS-12/19: Hits on robes (the server counts them per fighter, ranged defence <= 0 as the donor).
        bool(pv, "statisticLineEnabled_ROBE_HITS", "Enable Robe Hits", "The Robe Hits statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        choice(pv, "robeHitFilter", "Hits on Robes Filter", "Which part of the robe to count hits on: bottom, top, both, or either.", "EITHER",
            RspsPvpPerformance.ROBE_FILTERS, RspsPvpPerformance.ROBE_FILTER_NAMES, null);
        // RUNELITE-PLUGINS-12/46: KO chances (the server knows each attack's accuracy, max hit and the target's hitpoints).
        bool(pv, "statisticLineEnabled_KO_CHANCES", "Enable KO Chances", "The KO Chances statistic line will be shown on fight panels if this is checked.", true, "Hide Statistics");
        bool(pv, "showFightOverlay", "Show Fight Overlay", "Display an overlay of statistics while fighting.", true, "Overlay (5 lines max)");
        bool(pv, "showOverlayTitle", "Overlay: Show Title", "The overlay will have a title to display that it is PvP Performance.", false, "Overlay (5 lines max)");
        bool(pv, "showOverlayNames", "Overlay: Show Names", "The overlay will display names.", true, "Overlay (5 lines max)");
        bool(pv, "showOverlayOffPray", "Overlay: Show Off-Pray", "The overlay will display off-pray stats as a fraction & percentage.", true, "Overlay (5 lines max)");
        bool(pv, "showOverlayDeservedDmg", "Overlay: Show Expected Dmg", "The overlay will display expected damage & difference.", true, "Overlay (5 lines max)");
        bool(pv, "showOverlayDmgDealt", "Overlay: Show Dmg Dealt", "The overlay will display damage dealt.", false, "Overlay (5 lines max)");
        bool(pv, "showOverlayMagicHits", "Overlay: Show Magic Hits", "The overlay will display successful magic hits & expected magic hits.", false, "Overlay (5 lines max)");
        bool(pv, "showOverlayOffensivePray", "Overlay: Show Offensive Pray", "The overlay will display offensive pray stats.", false, "Overlay (5 lines max)");
        bool(pv, "showOverlayHpHealed", "Overlay: Show HP Healed", "The overlay will display hitpoints healed.", false, "Overlay (5 lines max)");
        bool(pv, "showOverlayRobeHits", "Overlay: Show Hits on Robes", "The overlay will display hits on robes ratio (melee & ranged attacks). Max. of 5 lines on the overlay", false, "Overlay (5 lines max)");
        bool(pv, "showOverlayKoChance", "Overlay: Show KO Chances", "The overlay will display the number of KO chances each fighter had. Max. of 5 lines on the overlay", false, "Overlay (5 lines max)");
        bool(pv, "fightLogInChat", "Fight Log In Chat", "Display a basic fight log in the chat when a fight ends.", false, "Visibility toggles");

        // RUNELITE-PLUGINS-12/03: RuneLite MenuEntrySwapperConfig (generated; only the swaps RspsMenuEntrySwapper does).
        String e = "menuentryswapper";
        // RUNELITE-PLUGINS-12/14: Customizable left-click / shift-click (MenuEntrySwapperConfig, default on, top of the list).
        bool(e, "leftClickCustomization", "Customizable left-click", "Allows customization of left-clicks on items.", true, "Item swaps");
        bool(e, "shiftClickCustomization", "Customizable shift-click", "Allows customization of shift-clicks on items.", true, "Item swaps");
        bool(e, "objectLeftClickCustomization", "Customizable left- and shift-click", "Allows customization of left-clicks on objects.", true, "Object swaps");
        bool(e, "npcLeftClickCustomization", "Customizable left- and shift-click", "Allows customization of left-clicks on NPCs.", true, "NPC swaps");
        // RUNELITE-PLUGINS-12/14: bank shift-click (MenuEntrySwapperConfig uiSection, default Off).
        choice(e, "bankWithdrawShiftClick", "Bank withdraw shift-click", "Swaps the behavior of shift-click when withdrawing from bank.", "OFF",
            RspsMenuEntrySwapper.WITHDRAW_MODES, RspsMenuEntrySwapper.WITHDRAW_NAMES, "UI swaps");
        choice(e, "bankDepositShiftClick", "Bank deposit shift-click", "Swaps the behavior of shift-click when depositing to bank.", "OFF",
            RspsMenuEntrySwapper.DEPOSIT_MODES, RspsMenuEntrySwapper.DEPOSIT_NAMES, "UI swaps");
        // RUNELITE-PLUGINS-12/14: Shift-click Walk here (object/npc/ground item entries deprioritised while Shift is held).
        bool(e, "objectShiftClickWalkHere", "Shift-click Walk here", "Swaps Walk here on shift-click on all objects.", false, "Object swaps");
        bool(e, "npcShiftClickWalkHere", "Shift-click Walk here", "Swaps Walk here on shift-click on all NPCs.", false, "NPC swaps");
        bool(e, "groundItemShiftClickWalkHere", "Shift-click Walk here", "Swaps Walk here on shift-click on all ground items.", false, "Ground item swaps");
        bool(e, "swapAdmire", "Admire", "Swap Admire with Teleport, Spellbook and Perks (max cape) for mounted skill capes.", true, "Object swaps");
        bool(e, "swapAssignment", "Assignment", "Swap Talk-to with Assignment for slayer masters. This will take priority over swapping Trade.", true, "NPC swaps");
        bool(e, "swapBanker", "Bank", "Swap Talk-to with Bank.", true, "NPC swaps");
        bool(e, "swapBirdhouseEmpty", "Birdhouse", "Swap Interact with Empty for birdhouses on Fossil Island.", true, "Object swaps");
        bool(e, "swapBones", "Bury", "Swap Bury with Use on bones.", false, "Item swaps");
        bool(e, "swapHerbs", "Clean", "Swap Clean with Use on herbs.", false, "Item swaps");
        bool(e, "swapChase", "Chase", "Allows to left-click your cat to Chase.", true, "NPC swaps");
        bool(e, "swapExchange", "Exchange", "Swap Talk-to with Exchange.", true, "NPC swaps");
        choice(e, "swapFairyRing", "Fairy ring", "Swap Zanaris with Last-destination or Configure on fairy rings.", "LAST_DESTINATION", RspsMenuEntrySwapper.FAIRY_RING, RspsMenuEntrySwapper.FAIRY_RING_NAMES, "Object swaps");
        bool(e, "swapHarpoon", "Harpoon", "Swap Cage and N with Harpoon on fishing spots.", false, "Object swaps");
        bool(e, "swapBait", "Bait", "Swap Lure and Net with Bait on fishing spots.", false, "Object swaps");
        bool(e, "swapHelp", "Help", "Swap Talk-to with Help on Arceuus library customers.", true, "NPC swaps");
        choice(e, "swapHomePortal", "Home", "Swap enter with home or build or friend's house on portal.", "HOME", RspsMenuEntrySwapper.HOUSE, RspsMenuEntrySwapper.HOUSE_NAMES, "Object swaps");
        bool(e, "swapPay", "Pay", "Swap Talk-to with Pay.", true, "NPC swaps");
        bool(e, "swapJewelleryBox", "Jewellery box", "Swap Teleport with Previous destination on jewellery box.", false, "Object swaps");
        bool(e, "swapPrivate", "Private", "Swap Shared with Private on the Chambers of Xeric storage units.", false, "Object swaps");
        bool(e, "swapPick", "Pick", "Swap Pick with Pick-lots of the Gourd tree in the Chambers of Xeric.", false, "Object swaps");
        bool(e, "swapQuick", "Quick pass/open/start/travel", "Swap Pass with Quick-pass, Open with Quick-open, Ring with Quick-start and Talk-to with Quick-travel.", true, "Object swaps");
        bool(e, "swapBoxTrap", "Reset", "Swap Check with Reset on box trap.", true, "Object swaps");
        bool(e, "swapTeleportItem", "Teleport item", "Swap Wear and Wield with Rub, Teleport, and Invoke.", false, "Item swaps");
        bool(e, "swapTeleToPoh", "Tele to POH", "Swap Wear with Tele to POH on the construction cape.", false, "Item swaps");
        choice(e, "swapKaramjaGloves", "Karamja gloves", "Swap Wear with the Gem Mine or the Slayer master teleport on the Karamja gloves 3 and 4.", "WEAR", RspsMenuEntrySwapper.KARAMJA, RspsMenuEntrySwapper.KARAMJA, "Item swaps");
        choice(e, "swapArdougneCloak", "Ardougne cloak", "Swap Wear with Monastery teleport or Farm teleport on the Ardougne cloak.", "WEAR", RspsMenuEntrySwapper.ARDOUGNE, RspsMenuEntrySwapper.ARDOUGNE, "Item swaps");
        choice(e, "swapRadasBlessing", "Rada's blessing", "Swap Equip with the Woodland or Mount Karuulm teleport on Rada's blessing.", "EQUIP", RspsMenuEntrySwapper.RADAS, RspsMenuEntrySwapper.RADAS, "Item swaps");
        choice(e, "swapMorytaniaLegs", "Morytania legs", "Swap Wear with the Ectofuntus or Burgh de Rott teleport on the Morytania legs.", "WEAR", RspsMenuEntrySwapper.MORYTANIA, RspsMenuEntrySwapper.MORYTANIA_NAMES, "Item swaps");
        choice(e, "swapDesertAmulet", "Desert amulet", "Swap Wear with the Nardah or Kalphite cave teleport on Desert amulet 4.", "WEAR", RspsMenuEntrySwapper.DESERT, RspsMenuEntrySwapper.DESERT, "Item swaps");
        bool(e, "swapAbyssTeleport", "Teleport to abyss", "Swap Talk-to with Teleport for the Mage of Zamorak.", true, "NPC swaps");
        bool(e, "swapTrade", "Trade", "Swap Talk-to with Trade.", true, "NPC swaps");
        bool(e, "swapTravel", "Travel", "Swap Talk-to with Travel, Take-boat, Pay-fare, Charter, etc.", true, "NPC swaps");
        choice(e, "swapGEItemCollect", "GE item collect", "Swap Collect-notes, Collect-items, or Bank options from GE offer.", "DEFAULT", RspsMenuEntrySwapper.GE_COLLECT, RspsMenuEntrySwapper.GE_COLLECT_NAMES, "UI swaps");
        bool(e, "swapGEAbort", "GE abort", "Swap Abort offer on Grand Exchange offers when shift-clicking.", false, "UI swaps");
        choice(e, "shopBuy", "Shop buy shift-click", "Swaps the Buy options with Value on items in shops when shift is held.", "OFF", RspsMenuEntrySwapper.BUY, RspsMenuEntrySwapper.BUY, "UI swaps");
        choice(e, "shopSell", "Shop sell shift-click", "Swaps the Sell options with Value on items in your inventory when selling to shops when shift is held.", "OFF", RspsMenuEntrySwapper.SELL, RspsMenuEntrySwapper.SELL, "UI swaps");
        bool(e, "swapEssenceMineTeleport", "Essence mine teleport", "Swaps Talk-to with Teleport for NPCs which teleport you to the essence mine.", false, "NPC swaps");
        bool(e, "swapTan", "Tan", "Swap Tan 1 with Tan All.", false, "UI swaps");
        bool(e, "swapDepositItems", "Deposit items", "Swap Talk-to with Deposit-items.", false, "NPC swaps");
        // RUNELITE-PLUGINS-12/48: MenuEntrySwapperConfig removeDeadNpcMenus (NPC swaps section, off).
        bool(e, "removeDeadNpcMenus", "Remove dead NPC menus", "Remove menu options such as Attack and Talk-to from dead NPCs.", false, "NPC swaps");
        choice(e, "swapStairsLeftClick", "Stairs left-click", "Swap this option when left-clicking stairs. Also works on ladders.", "CLIMB", RspsMenuEntrySwapper.STAIRS, RspsMenuEntrySwapper.STAIRS, "Object swaps");
        choice(e, "swapStairsShiftClick", "Stairs shift-click", "Swap this option when shift-clicking stairs. Also works on ladders.", "CLIMB", RspsMenuEntrySwapper.STAIRS, RspsMenuEntrySwapper.STAIRS, "Object swaps");

        // RUNELITE-PLUGINS-12/08: RuneLite StatusBarsConfig (barWidth @Range 3-40, only for the resizable bottom layout).
        String s = "statusbars";
        bool(s, "enableCounter", "Show counters", "Shows current value of the status on the bar.", false, null);
        bool(s, "enableSkillIcon", "Show icons", "Adds skill icons at the top of the bars.", true, null);
        bool(s, "enableRestorationBars", "Show restores", "Visually shows how much will be restored to your status bar.", true, null);
        choice(s, "leftBarMode", "Left bar", "Configures the left status bar.", "HITPOINTS", RspsStatusBars.MODES, RspsStatusBars.MODE_NAMES, null);
        choice(s, "rightBarMode", "Right bar", "Configures the right status bar.", "PRAYER", RspsStatusBars.MODES, RspsStatusBars.MODE_NAMES, null);
        integer(s, "hideAfterCombatDelay", "Hide after combat delay", "Amount of ticks before hiding status bars after no longer in combat. 0 = always show status bars.", 0, Integer.MAX_VALUE, null);
        integer(s, "barWidth", "Bar width", "The width of the status bars in the modern resizeable layout.", 20, 3, 40, null);

        // RUNELITE-PLUGINS-12/06: RuneLite ItemChargeConfig - only the charge types RspsItemCharges finds by item name; the
        // charges RuneLite reads from chat messages and the notifications are not here yet.
        String ic = RspsItemCharges.PLUGIN;
        String charges = "Charge settings";
        SECTION_DESCRIPTIONS.put(charges, "Configuration for which charges should be displayed.");
        colour(ic, "veryLowWarningColor", "Very low warning", "The color of the overlay when charges are very low.", "ffff0000", null);
        colour(ic, "lowWarningColor", "Low warning", "The color of the overlay when charges are low.", "ffffff00", null);
        integer(ic, "veryLowWarning", "Very low warning", "The charge count for the very low warning color.", 1, Integer.MAX_VALUE, null);
        integer(ic, "lowWarning", "Low warning", "The charge count for the low warning color.", 2, Integer.MAX_VALUE, null);
        bool(ic, "showTeleportCharges", "Teleport charges", "Show teleport item charge counts.", true, charges);
        bool(ic, "showImpCharges", "Imp-in-a-box charges", "Show imp-in-a-box item charges.", true, charges);
        bool(ic, "showFungicideCharges", "Fungicide charges", "Show fungicide item charges.", true, charges);
        bool(ic, "showWateringCanCharges", "Watering can charges", "Show watering can item charges.", true, charges);
        bool(ic, "showWaterskinCharges", "Waterskin charges", "Show waterskin dose counts.", true, charges);
        bool(ic, "showBellowCharges", "Bellows charges", "Show ogre bellows item charges.", true, charges);
        bool(ic, "showBasketCharges", "Basket charges", "Show fruit basket item counts.", true, charges);
        bool(ic, "showSackCharges", "Sack charges", "Show sack item counts.", true, charges);
        bool(ic, "showAbyssalBraceletCharges", "Abyssal bracelet charges", "Show abyssal bracelet item charges.", true, charges);
        bool(ic, "showPotionDoseCount", "Potion doses", "Show remaining potion doses.", false, charges);
        bool(ic, "showGuthixRestDoses", "Guthix rest doses", "Show guthix rest doses.", true, charges);
        // RUNELITE-PLUGINS-12/24: ItemWithConfig items - RuneLite reads them from chat, here the server sends them (ItemChargeHud).
        bool(ic, "showBindingNecklaceCharges", "Binding necklace charges", "Show binding necklace item charges.", true, charges);
        bool(ic, "showExplorerRingCharges", "Explorer's ring alch charges", "Show explorer's ring alchemy charges.", true, charges);
        bool(ic, "showRingOfForgingCount", "Ring of forging charges", "Show ring of forging item charges.", true, charges);
        bool(ic, "showBraceletOfClayCharges", "Bracelet of clay charges", "Show bracelet of clay item charges.", true, charges);
        bool(ic, "showBloodEssenceCharges", "Blood essence charges", "Show blood essence charges.", true, charges);
        // RUNELITE-PLUGINS-12/45: ItemChargeConfig "Notification settings" - the items whose break message this server sends.
        String notes = "Notification settings";
        bool(ic, "recoilNotification", "Ring of recoil notification", "Send a notification when a ring of recoil breaks.", false, notes);
        bool(ic, "bindingNotification", "Binding necklace notification", "Send a notification when a binding necklace breaks.", true, notes);
        bool(ic, "ringOfForgingNotification", "Ring of forging notification", "Send a notification when a ring of forging breaks.", true, notes);
        bool(ic, "braceletOfClayNotification", "Bracelet of clay notification", "Send a notification when a bracelet of clay breaks.", true, notes);
        // RUNELITE-PLUGINS-12/49: ItemChargeConfig showInfoboxes (position 24, no section, default off).
        bool(ic, "showInfoboxes", "Infoboxes", "Show an infobox with remaining charges for equipped items.", false, null);

        // RUNELITE-PLUGINS-12/09: Wilderness Lines. Hidden donor option multiAreaMismatchAlert left out (our multi map is the server's own).
        String w = RspsWildyLines.PLUGIN;
        // WildernessLinesConfig (hub, Nightfirecat): Color.RED / ORANGE / GREEN / CYAN, sections Multi Lines and Level Lines.
        bool(w, "onlyShowInWilderness", "Only show in Wilderness", "Only show the lines if you are in the Wilderness", true, null);
        colour(w, "multiLinesColor", "Multi lines color", "Color of lines bordering multi-combat zones in the wilderness", "ffff0000", "Multi Lines");
        bool(w, "showSpearLines", "Show spear lines", "Show the area in which you can potentially speared into a multi-combat zone", false, "Multi Lines");
        colour(w, "spearLinesColor", "Spear lines color", "Color of lines bordering spear areas surrounding multi-combat zones in the wilderness", "ffffc800", "Multi Lines");
        bool(w, "show20Line", "Show 20 line", "Show a line which separates 20 from 21 wilderness", false, "Level Lines");
        colour(w, "twentyLineColor", "20 line color", "Color of the line separating 20 from 21 wilderness", "ff00ff00", "Level Lines");
        bool(w, "show30Line", "Show 30 line", "Show a line which separates 30 from 31 wilderness", true, "Level Lines");
        colour(w, "thirtyLineColor", "30 line color", "Color of the line separating 30 from 31 wilderness", "ff00ffff", "Level Lines");

        // RUNELITE-PLUGINS-12/12: BarrowsDoorHighlighterConfig (Color.GREEN / Color.RED, @Alpha).
        String bd = RspsBarrowsDoors.PLUGIN;
        choice(bd, "highlightDoors", "Highlight Doors", "Select which type of doors to highlight.", "BOTH", RspsBarrowsDoors.MODES, RspsBarrowsDoors.MODE_NAMES, null);
        colour(bd, "unlockedDoorColor", "Unlocked Door Color", "Select the unlocked door color.", "ff00ff00", null);
        colour(bd, "lockedDoorColor", "Locked Door Color", "Select the locked door color.", "ffff0000", null);

        // RUNELITE-PLUGINS-12/11: CoxTimersConfig (CoX Additions, dey0). The splits themselves come from the server as chat lines.
        String ct = "coxtimers";
        choice(ct, "preciseTimers", "Precise Timers", "Respect in-game precise timer setting", "RESPECT_INGAME_SETTING",
            new String[]{"TICK_PRECISION", "SECOND_PRECISION", "RESPECT_INGAME_SETTING"},
            new String[]{"Tick precision", "Second precision", "Respect in-game setting"}, null);
        bool(ct, "showIcePopTime", "Time Ice demon pop-out", "Partial room timer for Ice Demon", true, null);
        bool(ct, "showOlmPhaseTimers", "Time Olm phases", "Phase timers for Olm", true, null);
        bool(ct, "showMuttadileTreeCutTime", "Time Muttadile tree cut", "Partial room timer for Muttadiles", true, null);

        // RUNELITE-PLUGINS-12/28: RuneLite NpcIndicatorsConfig in position order (Color.CYAN, fill (0,255,255,20) @Alpha).
        // "NPCs to highlight" is the client's list (Tag-All / Un-tag-All), shown read-only; no respawn timer yet.
        String ni = RspsNpcIndicators.PLUGIN;
        String style = "Render style";
        SECTION_DESCRIPTIONS.put(style, "The render style of NPC highlighting.");
        bool(ni, "highlightHull", "Highlight hull", "Configures whether or not NPC should be highlighted by hull.", true, style);
        bool(ni, "highlightTile", "Highlight tile", "Configures whether or not NPC should be highlighted by tile.", false, style);
        bool(ni, "highlightTrueTile", "Highlight true tile", "Configures whether or not NPC should be highlighted by true tile.", false, style);
        bool(ni, "highlightSouthWestTile", "Highlight south west tile", "Configures whether or not NPC should be highlighted by south western tile.", false, style);
        bool(ni, "highlightSouthWestTrueTile", "Highlight south west true tile", "Configures whether or not NPC should be highlighted by south western true tile.", false, style);
        bool(ni, "highlightOutline", "Highlight outline", "Configures whether or not the model of the NPC should be highlighted by outline.", false, style);
        colour(ni, "npcColor", "Highlight color", "Color of the NPC highlight border, menu, and text.", "ff00ffff", style);
        colour(ni, "fillColor", "Fill color", "Color of the NPC highlight fill.", "1400ffff", style);
        decimal(ni, "borderWidth", "Border width", "Width of the highlighted NPC border.", 2.0, style);
        integer(ni, "outlineFeather", "Outline feather", "Specify between 0-4 how much of the model outline should be faded.", 0, 0, 4, style);
        text(ni, "npcToHighlight", "NPCs to highlight", "List of NPC names to highlight. Format: npc1, npc2, npc3", "", null);
        bool(ni, "drawNames", "Draw names above NPC", "Configures whether or not NPC names should be drawn above the NPC.", false, null);
        bool(ni, "drawMinimapNames", "Draw names on minimap", "Configures whether or not NPC names should be drawn on the minimap.", false, null);
        choice(ni, "highlightMenuStyle", "Highlight menu style", "Highlight style in the right-click menu.", "NONE", RspsNpcIndicators.MENU_STYLES, RspsNpcIndicators.MENU_STYLE_NAMES, null);
        bool(ni, "ignoreDeadNpcs", "Ignore dead NPCs", "Prevents highlighting NPCs after they are dead.", true, null);
        optionalColour(ni, "deadNpcMenuColor", "Dead NPC menu color", "Color of the NPC menus for dead NPCs.", null);
        bool(ni, "ignorePets", "Ignore pets", "Excludes pets from being highlighted.", true, null);
        bool(ni, "showRespawnTimer", "Show respawn timer", "Show respawn timer of tagged NPCs.", false, null);

        // RUNELITE-PLUGINS-12/29: RuneLite NpcAggroAreaConfig (Aggressive 0x64FFFF00 @Alpha, Unaggressive 0xFFFF00; Notification OFF
        // = a plain on/off here). "Show on slayer task" comes with the Slayer plugin.
        String na = RspsNpcAggroTimer.PLUGIN;
        bool(na, "npcUnaggroAlwaysActive", "Always active", "Always show this plugin's overlays.<br>Otherwise, they will only be shown when any NPC name matches the list.", false, null);
        text(na, "npcUnaggroNames", "NPC names", "Enter names of NPCs where you wish to use this plugin.", "", null);
        bool(na, "npcUnaggroShowTimer", "Show timer", "Display a timer until NPCs become unaggressive.", true, null);
        bool(na, "npcUnaggroShowAreaLines", "Show area lines", "Display lines, when walked past, the unaggressive timer resets.", false, null);
        colour(na, "npcAggroAreaColor", "Aggressive color", "Choose color to use for marking NPC unaggressive area when NPCs are aggressive.", "64ffff00", null);
        colour(na, "npcUnaggroAreaColor", "Unaggressive color", "Choose color to use for marking NPC unaggressive area after NPCs have lost aggression.", "ffffff00", null);
        bool(na, "notifyExpire", "Notify expiration", "Send a notification when the unaggressive timer expires.", false, null);
        bool(na, "hideIfOutOfCombat", "Hide when out of combat", "Hides unaggressive area lines when out of combat.", false, null);
        bool(na, "showOnSlayerTask", "Show on slayer task", "Enable for current slayer task NPCs.", false, null);

        // RUNELITE-PLUGINS-12/30: RuneLite SlayerConfig (statTimeout minutes, 0 = never; targetColor Color.RED). Not yet: superior
        // notification (no superior monsters here), !task command.
        String sl = RspsSlayer.PLUGIN;
        bool(sl, "infobox", "Task infobox", "Display task information in an infobox.", true, null);
        bool(sl, "itemoverlay", "Count on items", "Display task count remaining on slayer items.", true, null);
        integer(sl, "statTimeout", "Infobox expiry", "Set the time until the infobox expires.", 5, 0, 60, null);
        bool(sl, "highlightHull", "Highlight hull", "Configures whether the NPC hull should be highlighted.", false, null);
        bool(sl, "highlightTile", "Highlight tile", "Configures whether the NPC tile should be highlighted.", false, null);
        bool(sl, "highlightOutline", "Highlight outline", "Configures whether or not the NPC outline should be highlighted.", false, null);
        colour(sl, "targetColor", "Target color", "Color of the highlighted targets.", "ffff0000", null);
        // RUNELITE-PLUGINS-12/54: SlayerConfig taskCommand; the server answers '!task' in public chat (SlayerHud.taskCommand).
        bool(sl, "taskCommand", "Task command", "Configures whether the slayer task command is enabled: !task", true, null);
        bool(sl, "weaknessPrompt", "Show monster weakness", "Show an overlay on a monster when it is weak enough to finish off (only lizards, gargoyles, rockslugs & zygomites).", true, null);

        // RUNELITE-PLUGINS-12/31: RuneLite AgilityConfig (only what this server's courses have).
        String ag = RspsAgility.PLUGIN;
        bool(ag, "showClickboxes", "Show clickboxes", "Show agility course and other obstacle clickboxes.", true, null);
        bool(ag, "showLapCount", "Show lap count", "Enable/disable the lap counter.", true, null);
        integer(ag, "lapTimeout", "Hide lap count", "Time until the lap counter hides/resets.", 5, 0, 60, null);
        bool(ag, "lapsToLevel", "Show laps until goal", "Show number of laps remaining until next goal is reached.", true, null);
        bool(ag, "lapsPerHour", "Show laps per hour", "Shows how many laps you can expect to complete per hour.", true, null);
        colour(ag, "overlayColor", "Overlay color", "Color of agility overlay.", "ff00ff00", null);
        bool(ag, "highlightShortcuts", "Highlight agility shortcuts", "Enable/disable the highlighting of agility shortcuts.", true, null);
        bool(ag, "highlightStick", "Highlight stick", "Highlight the retrievable stick in the Werewolf Agility Course.", true, null);
        colour(ag, "stickHighlightColor", "Stick highlight color", "Color of highlighted stick.", "ffff0000", null);

        // RUNELITE-PLUGINS-12/27 + SPELER-20261212-5: LootBeamsDeluxeConfig at e381141a (names, descriptions, order, defaults).
        String lb = RspsLootBeams.PLUGIN;
        String second = "Second color of the effect: the lattice (Modern), bands (Fire), bolts (Electric), saucer (Quest cape), streaks (Kree'arra tornado), claws (Yama shadow), sparks (Elemental fragment), half the bursts (Level up fireworks), or bright accents (Smoke, Miasma, Mokhaiotl glow). Light, Cloud, Dancing shade and Sun keris spec are single-color.";
        choice(lb, "priceMode", "Price mode", "Which value decides an item's tier: Grand Exchange price, High Alchemy value, or whichever is higher.", "HIGHEST", RspsLootBeams.PRICE_MODES, RspsLootBeams.PRICE_MODE_NAMES, null);
        choice(lb, "defaultStyle", "Default style", "Beam style used by tiers set to 'Same as default'.", "MODERN", RspsLootBeams.STYLES, RspsLootBeams.STYLE_NAMES, null);
        choice(lb, "fanfareStyle", "Default fanfare", "Entrance effect used by tiers set to 'Same as default'.", "LIGHTNING", RspsLootBeams.FANFARES, RspsLootBeams.FANFARE_NAMES, null);
        bool(lb, "syncGroundItems", "Use Ground Items lists", "Reuse the highlighted and hidden item lists from the Ground Items plugin, so you only manage one set of lists.", true, null);
        choice(lb, "ownershipFilter", "Ownership filter", "Which items on a tile count towards its beam. 'Drops' is yours and your group's only, 'Takeable' also hides what an ironman can't pick up. Follows Ground Items' own setting by default.", "SYNC", RspsLootBeams.OWNERSHIPS, RspsLootBeams.OWNERSHIP_NAMES, null);
        text(lb, "additionalHighlights", "Also highlight", "Extra items that always get the highlight beam (comma separated, supports * wildcards and name>quantity).", "", null);
        String hl = "Highlighted items";
        bool(lb, "showHighlightBeam", "Show beam", "Show a beam for items on your highlight lists, regardless of value.", true, hl);
        colour(lb, "highlightBeamColor", "Beam color", "Main beam color for highlighted items.", "ffaa00ff", hl);
        colour(lb, "highlightSecondaryColor", "Secondary color", second, "ffcc66ff", hl);
        choice(lb, "highlightStyle", "Style", "Beam style for highlighted items.", "DEFAULT", RspsLootBeams.TIER_STYLES, RspsLootBeams.TIER_STYLE_NAMES, hl);
        choice(lb, "highlightFanfare", "Fanfare", "Entrance effect played on the tile when a highlighted item drops, before the beam starts.", "OFF", RspsLootBeams.TIER_FANFARES, RspsLootBeams.TIER_FANFARE_NAMES, hl);
        for (int lbt = 1; lbt <= RspsLootBeams.TIERS; lbt++) {
            String sec = lbt == 1 ? "Tier 1 (lowest)" : lbt == RspsLootBeams.TIERS ? "Tier " + lbt + " (highest)" : "Tier " + lbt;
            integer(lb, "tier" + lbt + "Value", "Value", "Minimum total stack value for this tier. 0 disables the tier.", RspsLootBeams.TIER_VALUES[lbt - 1], 0, Integer.MAX_VALUE, sec);
            colour(lb, "tier" + lbt + "BeamColor", "Beam color", "Main beam color for this tier.", RspsLootBeams.TIER_BEAM[lbt - 1], sec);
            colour(lb, "tier" + lbt + "SecondaryColor", "Secondary color", second, RspsLootBeams.TIER_SECONDARY[lbt - 1], sec);
            choice(lb, "tier" + lbt + "Style", "Style", "Beam style for this tier.", "DEFAULT", RspsLootBeams.TIER_STYLES, RspsLootBeams.TIER_STYLE_NAMES, sec);
            choice(lb, "tier" + lbt + "Fanfare", "Fanfare", "Entrance effect played on the tile when loot of this tier drops, before the beam starts.", "OFF", RspsLootBeams.TIER_FANFARES, RspsLootBeams.TIER_FANFARE_NAMES, sec);
        }
        String previewSection = "Preview beams";
        choice(lb, "previewDirection", "Direction", "Which way from you the preview tile sits.", "NORTH", RspsLootBeams.DIRECTIONS, RspsLootBeams.DIRECTION_NAMES, previewSection);
        integer(lb, "previewDistance", "Distance", "How far from you the preview tile sits.", 2, 1, 25, previewSection);
        bool(lb, "previewHighlight", "Highlight", "Show the highlight beam on the preview tile. Untick to remove it. Wins over any ticked tier.", false, previewSection);
        for (int lbt = 1; lbt <= RspsLootBeams.TIERS; lbt++) {
            bool(lb, "previewTier" + lbt, "Tier " + lbt, "Show this tier's beam on the preview tile. Untick to remove it.", false, previewSection);
        }
    }

    static {
        // Generated from RuneLite 1.13.10 (tools/runelite/instellingen_diff.py compares every item).
        order("loottracker", "ignoredItems", "ignoredEvents", "priceType", "syncPanel", "npcKillChatMessage", "pvpKillChatMessage", "showRaidsLootValue", "showPriceType");
        order("xptracker", "saveState", "hideMaxed", "logoutPausing");
        order("stretchedmode", "increasedPerformance", "integerScaling", "keepAspectRatio", "scalingFactor");
        order("menuentryswapper", "leftClickCustomization", "shiftClickCustomization", "swapArdougneCloak", "swapBones", "swapHerbs", "swapDesertAmulet", "swapKaramjaGloves", "swapMorytaniaLegs", "swapRadasBlessing", "swapTeleToPoh", "swapTeleportItem", "npcLeftClickCustomization", "npcShiftClickWalkHere", "swapAssignment", "swapBanker", "swapChase", "swapDepositItems", "swapEssenceMineTeleport", "swapExchange", "swapHelp", "swapPay", "removeDeadNpcMenus", "swapAbyssTeleport", "swapTrade", "swapTravel", "objectLeftClickCustomization", "objectShiftClickWalkHere", "swapAdmire", "swapBait", "swapBirdhouseEmpty", "swapFairyRing", "swapHarpoon", "swapHomePortal", "swapJewelleryBox", "swapPick", "swapPrivate", "swapQuick", "swapBoxTrap", "swapStairsLeftClick", "swapStairsShiftClick", "bankDepositShiftClick", "bankWithdrawShiftClick", "swapGEAbort", "swapGEItemCollect", "shopBuy", "shopSell", "swapTan", "groundItemShiftClickWalkHere");
        order("groundmarkers", "borderWidth", "drawOnMinimap", "fillOpacity", "showImportExport", "markerColor");
        order("statusbars", "barWidth", "hideAfterCombatDelay", "leftBarMode", "rightBarMode", "enableCounter", "enableSkillIcon", "enableRestorationBars");
        order("itemcharges", "veryLowWarningColor", "lowWarningColor", "veryLowWarning", "lowWarning", "showInfoboxes", "showTeleportCharges", "showImpCharges", "showFungicideCharges", "showWateringCanCharges", "showWaterskinCharges", "showBellowCharges", "showBasketCharges", "showSackCharges", "showAbyssalBraceletCharges", "showBindingNecklaceCharges", "showExplorerRingCharges", "showRingOfForgingCount", "showPotionDoseCount", "showGuthixRestDoses", "showBraceletOfClayCharges", "showBloodEssenceCharges", "recoilNotification", "bindingNotification", "ringOfForgingNotification", "braceletOfClayNotification");
        order("npcindicators", "highlightHull", "highlightTile", "highlightTrueTile", "highlightSouthWestTile", "highlightSouthWestTrueTile", "highlightOutline", "npcColor", "fillColor", "borderWidth", "outlineFeather", "npcToHighlight", "drawNames", "drawMinimapNames", "highlightMenuStyle", "ignoreDeadNpcs", "deadNpcMenuColor", "showRespawnTimer", "ignorePets");
        order("slayer", "infobox", "itemoverlay", "statTimeout", "highlightHull", "highlightTile", "highlightOutline", "targetColor", "weaknessPrompt", "taskCommand");
        resetToDefaults();
    }

    static synchronized void resetToDefaults() {
        // Server-only switches (pkhotkeys.allow*): the owner decides them, a local reset must not drop them.
        Map<String, String> serverOnly = new java.util.HashMap<String, String>();
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (e.getKey().startsWith("pkhotkeys.allow")) {
                serverOnly.put(e.getKey(), e.getValue());
            }
        }
        values.clear();
        values.putAll(serverOnly);
        for (Setting setting : SETTINGS) {
            if (stored(setting.type)) {
                values.put(setting.key, setting.defaultValue);
            }
        }
        for (String[] plugin : PLUGINS) {
            values.put(plugin[0] + ".enabled", "true");
        }
        // RuneLite CameraPlugin: enabledByDefault = false.
        values.put("zoom.enabled", "false");
        // RuneLite StretchedModePlugin: disabled by default.
        values.put("stretchedmode.enabled", "false");
        // N610: ToaExtendedPlugin enabledByDefault = false.
        values.put("toaextended.enabled", "false");
        // RUNELITE-PLUGINS-12: AntiDragPlugin and TileIndicatorsPlugin enabledByDefault = false.
        values.put("antidrag.enabled", "false");
        values.put("tileindicators.enabled", "false");
        values.put("statusbars.enabled", "false");
        // RUNELITE-GELIJK-1212/14: ChatFilterPlugin and ChatNotificationsPlugin enabledByDefault = false.
        values.put("chatfilter.enabled", "false");
        values.put("chatnotification.enabled", "false");
        values.put("menuentryswapper.enabled", "false");
        // RUNELITE-PLUGINS-12/55: Loot Beams Deluxe is a plugin-hub plugin, off by default (server ClientHudConfig too); on here,
        // it replaced the Ground Items beams before the server's settings came in (and in the regression tests).
        values.put("lootbeamsdeluxe.enabled", "false");
        values.put("xptracker.enabled", "true");
        highlighted.clear();
        hidden.clear();
        highlightedNames.clear();
        hiddenNames.clear();
        // fresh memory (start / tests): no local change waits for a server confirmation
        if (pending != null) { // null while the static block runs (declared further down)
            pending.clear();
            pendingAt.clear();
        }
        revision++;
    }

    static Setting setting(String key) {
        for (Setting setting : SETTINGS) {
            if (setting.key.equals(key)) {
                return setting;
            }
        }
        return null;
    }

    static String get(String key) {
        String value = values.get(key);
        return value == null ? "" : value;
    }

    static boolean bool(String key) {
        return "true".equals(values.get(key));
    }

    static int integer(String key) {
        try {
            return Integer.parseInt(get(key));
        } catch (NumberFormatException notSet) {
            return 0;
        }
    }

    /** A DECIMAL setting; [fallback] when it is not set (yet) or not a finite number. */
    static double decimal(String key, double fallback) {
        try {
            double value = Double.parseDouble(get(key));
            return Double.isNaN(value) || Double.isInfinite(value) ? fallback : value;
        } catch (NumberFormatException notSet) {
            return fallback;
        }
    }

    static boolean is(String key, String option) {
        return option.equals(values.get(key));
    }

    static int colour(String key) {
        try {
            // N610: RuneLite @Alpha colours are stored as aarrggbb (ToA Extended dangerFillColor 14ff0000); rrggbb stays opaque.
            String v = get(key);
            if (v.length() == 8) {
                return (int) Long.parseLong(v, 16);
            }
            return 0xFF000000 | Integer.parseInt(v, 16);
        } catch (NumberFormatException notSet) {
            return 0xFFFFFFFF;
        }
    }

    static boolean enabled(String plugin) {
        // v4: the Gear Switcher is part of the pkhotkeys plugin; its own old switch no longer counts.
        if (plugin.equals("gearswitcher")) {
            plugin = "pkhotkeys";
        }
        // Owner 2026-10-16: Bruine Bonen Technologia (gear switcher, PK hotkeys, scripts) is for moderators only. The server
        // says who is staff at login ("botsstaff|1", BotPanel.onLogin: mod power); everyone else never runs or sees it.
        if (plugin.equals("pkhotkeys") && !RspsBotPanel.isStaff()) {
            return false;
        }
        return bool(plugin + ".enabled");
    }

    /** Local change (the sidebar sets it at once; the server's push confirms it). */
    static synchronized void put(String key, String value) {
        values.put(key, value);
        pending.put(key, value);
        pendingAt.put(key, System.currentTimeMillis());
        revision++;
        applyStretchedMode();
    }

    /**
     * Owner 2026-10-11 ("als ik em hoger zet zet de client de waardes automatisch hoger"): every step of a setting goes to the
     * server, which pushes all values back. A push answering an EARLIER step (51 while the player is already at 55) put the
     * old value back, the spinner jumped back and its arrows went on counting from there. A local change now wins over pushes
     * until the server confirms that very value (or [PENDING_MS] passed - a value the server refused is not kept forever).
     */
    private static final Map<String, String> pending = new HashMap<String, String>();
    private static final Map<String, Long> pendingAt = new HashMap<String, Long>();
    private static final long PENDING_MS = 3000;

    /** False while a newer local change of [key] waits for the server to confirm it. */
    /**
     * CLIENT-HUD-TEST-ROOD (30-11): Reset hands the whole plugin back to the server, so its own pending changes no longer count -
     * a box ticked a second before Reset otherwise refused the server's reset value and stayed ticked.
     */
    static synchronized void dropPending(String pluginId) {
        String prefix = pluginId + ".";
        pending.keySet().removeIf(k -> k.startsWith(prefix));
        pendingAt.keySet().removeIf(k -> k.startsWith(prefix));
    }

    private static boolean acceptPush(String key, String value) {
        String mine = pending.get(key);
        if (mine == null) {
            return true;
        }
        if (mine.equals(value) || System.currentTimeMillis() - pendingAt.get(key) > PENDING_MS) {
            pending.remove(key);
            pendingAt.remove(key);
            return true;
        }
        return false;
    }

    /** RuneLite StretchedModePlugin.updateConfig: hands the settings to the client's stretching (it lays the window out again). */
    static void applyStretchedMode() {
        boolean wasOn = com.jagex.StretchedMode.enabled();
        com.jagex.StretchedMode.configure(enabled("stretchedmode"), bool("stretchedmode.keepAspectRatio"), bool("stretchedmode.increasedPerformance"),
            bool("stretchedmode.integerScaling"), values.containsKey("stretchedmode.scalingFactor") ? integer("stretchedmode.scalingFactor") : 50);
        // Stretched Mode starts filling a fixed window this client had fitted to the game: the player's own window comes back
        // (RuneLite never shrank it). Settings changes never touch the window; in fixed the stretch fills it at every Resizable
        // scaling value (N187, owner 2026-12-11 'Precies OSRS').
        if (!wasOn && com.jagex.StretchedMode.fillsWindow() && InterfaceManager.getWindowMode() == com.jagex.core.constants.WindowMode.FIXED) {
            InterfaceManager.restoreRememberedWindow();
        }
        saveClientSettings();
    }

    // ---- Stretched Mode in the client's own config (A2 round 4, Keurmeester A2 round 3 reason 2) -------------------------
    //
    // RuneLite keeps StretchedModeConfig in the client's config (its settings.properties), so its login screen is stretched
    // right after a start and a choice survives a restart before any login. Here the values lived only in memory and came back
    // with an account's push after login: a restarted client showed the login screen unstretched and forgot Keep aspect ratio /
    // scaling set before the restart (owner done-list 8 "alles wordt onthouden na uitloggen, client-herstart en dagen
    // offline"). The client now keeps the five Stretched keys in stretchedmode.properties in the same folder as its overlay
    // positions (RspsOverlayLayout.file); an account's own saved values still come with its login push and are remembered here
    // from then on, and a new account adopts these (cfgadopt).

    private static final String[] CLIENT_KEYS = {"stretchedmode.enabled", "stretchedmode.keepAspectRatio", "stretchedmode.increasedPerformance",
        "stretchedmode.integerScaling", "stretchedmode.scalingFactor"};
    /** Null until the client read its file at start: unit tests and tools never write a prefs folder. */
    private static java.io.File clientFile;
    private static String savedClient = "";
    private static volatile boolean clientApplyPending;

    /** RS2Loader, once at start (before the sidebar is made): reads the client's own Stretched Mode settings. */
    static synchronized void loadClientSettings() {
        java.io.File file = new java.io.File(RspsOverlayLayout.file().getParentFile(), "stretchedmode.properties");
        if (file.isFile()) {
            java.util.Properties properties = new java.util.Properties();
            try (java.io.Reader reader = new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8")) {
                properties.load(reader);
            } catch (Exception unreadable) {
                properties.clear();
            }
            for (String key : CLIENT_KEYS) {
                String value = properties.getProperty(key);
                if (value != null && validClientValue(key, value.trim())) {
                    values.put(key, value.trim());
                }
            }
        }
        clientFile = file;
        savedClient = clientSnapshot();
        revision++;
        clientApplyPending = true;
    }

    /** The game loop: once after the start-up read, the settings go to the stretching (the login screen is laid out with them). */
    static boolean takeClientApply() {
        boolean pending = clientApplyPending;
        clientApplyPending = false;
        return pending;
    }

    private static boolean validClientValue(String key, String value) {
        if (key.endsWith(".scalingFactor")) {
            try {
                return Integer.parseInt(value) >= 0;
            } catch (NumberFormatException bad) {
                return false;
            }
        }
        return value.equals("true") || value.equals("false");
    }

    private static String clientSnapshot() {
        StringBuilder text = new StringBuilder();
        for (String key : CLIENT_KEYS) {
            String value = values.get(key);
            if (value != null) {
                text.append(key).append('=').append(value).append('\n');
            }
        }
        return text.toString();
    }

    /** After every change: the client's file follows its Stretched values (only when they changed). */
    private static synchronized void saveClientSettings() {
        java.io.File file = clientFile;
        if (file == null) {
            return;
        }
        String now = clientSnapshot();
        if (now.equals(savedClient)) {
            return;
        }
        savedClient = now;
        java.io.File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            return;
        }
        try (java.io.Writer writer = new java.io.OutputStreamWriter(new java.io.FileOutputStream(file), "UTF-8")) {
            writer.write("# 78 client: RuneLite Stretched Mode settings (kept by the client, like RuneLite's settings.properties)\n");
            writer.write(now);
        } catch (java.io.IOException unwritable) {
            // kept for this session; the account still has them on the server
        }
    }

    /** v4: the keys the server has sent this session (the one-time script migration waits for the old preset keys). */
    private static final java.util.Set<String> RECEIVED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** v4: true once every hidden v3.2 preset / Spell A-D setting has come from the server. */
    static boolean receivedLegacy() {
        for (Setting s : SETTINGS) {
            if ("Legacy".equals(s.section) && !RECEIVED.contains(s.key)) {
                return false;
            }
        }
        return true;
    }

    /**
     * A2 round 3 / N93 (server ClientHudConfig.login "cfgadopt"): the account has never set these Stretched Mode settings, so the
     * login push left them out and this client keeps its own values (RuneLite keeps Stretched Mode in the client's config - a new
     * player who switched it on at the login screen kept it on). They go to the server as ordinary changes, so the account
     * remembers them from now on. Only Stretched Mode keys are taken.
     */
    static synchronized void adopt(String keys) {
        for (String key : keys.split(",")) {
            String value = values.get(key);
            if (key.startsWith("stretchedmode.") && value != null) {
                RspsHud.command("hud set " + key + " " + value);
            }
        }
    }

    static synchronized void handle(String kind, String rest) {
        if (kind.equals("cfg")) {
            for (String pair : rest.split(";")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && acceptPush(pair.substring(0, eq), pair.substring(eq + 1))) {
                    values.put(pair.substring(0, eq), pair.substring(eq + 1));
                    RECEIVED.add(pair.substring(0, eq));
                }
            }
            revision++;
            applyStretchedMode();
            return;
        }
        List<Pattern> list = kind.equals("hl") ? highlighted : hidden;
        List<String> names = kind.equals("hl") ? highlightedNames : hiddenNames;
        if (rest.equals("clear")) {
            list.clear();
            names.clear();
        } else if (rest.startsWith("add|")) {
            for (String name : rest.substring(4).split(",")) {
                if (name.length() > 0) {
                    list.add(wildcard(name));
                    names.add(name);
                }
            }
        }
        revision++;
    }

    /** A copy (the sidebar reads it on the Swing thread). */
    static synchronized List<String> names(boolean hiddenList) {
        return new ArrayList<String>(hiddenList ? hiddenNames : highlightedNames);
    }

    /** RuneLite WildcardMatcher: '*' matches anything, the rest literally, case-insensitive, whole name. */
    static Pattern wildcard(String name) {
        StringBuilder regex = new StringBuilder();
        String[] parts = name.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                regex.append(".*");
            }
            regex.append(Pattern.quote(parts[i]));
        }
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE);
    }

    static synchronized boolean isHighlighted(String name) {
        return matches(highlighted, name);
    }

    static synchronized boolean isHidden(String name) {
        return matches(hidden, name);
    }

    private static boolean matches(List<Pattern> list, String name) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).matcher(name).matches()) {
                return true;
            }
        }
        return false;
    }

    // ---- Ground Items value tiers (RuneLite HighlightTier) ------------------------------------------------------------

    static final int TIER_NONE = 0;
    static final int TIER_LOW = 1;
    static final int TIER_MEDIUM = 2;
    static final int TIER_HIGH = 3;
    static final int TIER_INSANE = 4;

    private static final String[] TIER_KEYS = {null, "low", "medium", "high", "insane"};

    /** The highest tier [value] reaches (0 = none): strictly above the tier's price, as GroundItemsPlugin's price checks. */
    static int tier(long value) {
        for (int tier = TIER_INSANE; tier >= TIER_LOW; tier--) {
            if (value > integer("grounditems." + TIER_KEYS[tier] + "ValuePrice")) {
                return tier;
            }
        }
        return TIER_NONE;
    }

    static int tierColour(int tier) {
        return tier == TIER_NONE ? colour("grounditems.defaultColor") : colour("grounditems." + TIER_KEYS[tier] + "ValueColor");
    }

    /** A tier setting (notifyTier, showLootbeamTier) as a tier number; OFF = no tier reaches it. */
    static int tierSetting(String key) {
        String value = get(key);
        for (int i = 0; i < TIERS.length; i++) {
            if (TIERS[i].equals(value)) {
                return i == 0 ? Integer.MAX_VALUE : i;
            }
        }
        return Integer.MAX_VALUE;
    }

    // ---- hotkey ---------------------------------------------------------------------------------------------------------

    /** Client key code of the Ground Items hotkey (SimpleKeyboardMonitor: shift 81, ctrl 82, alt 86). */
    static int hotkeyCode() {
        String key = get("grounditems.hotkey");
        if (key.equals("SHIFT")) {
            return 81;
        }
        if (key.equals("CTRL")) {
            return 82;
        }
        return 86;
    }
}
