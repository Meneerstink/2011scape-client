import com.jagex.graphics.Font;
import com.jagex.graphics.FontMetrics;
import com.jagex.graphics.Fonts;
import com.jagex.graphics.Toolkit;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * RuneLite-style information overlays (owner 2026-09-29): Boosts Information, Opponent Information, Ground Items and
 * Timers & Buffs, with RuneLite's own settings in the 78 Plugins sidebar (RspsSidebar). This class is the feature
 * manager: it receives the server's state on the RSPS side channel ({@link #PREFIX} console messages, handled in
 * ServerConnectionReader next to {@code __RSPS_DEV__:}), resets everything on login/logout, sends the sidebar's changes
 * to the server on the game thread, and is called once per frame from the scene pass (Static294, right after the native
 * entity overlays) with the viewport rectangle. Each feature keeps its own state and draws itself; nothing here acts for
 * the player.
 *
 * Payloads are documented on the server in {@code gg.rsmod.game.model.hud.ClientHud}.
 */
final class RspsHud {

    static final String PREFIX = "__RSPS_HUD__:";

    /** One server tick. */
    static final long TICK_MS = 600L;

    /** RuneLite ComponentConstants.STANDARD_BACKGROUND_COLOR (70, 61, 50, 156). */
    static final int PANEL_BACKGROUND = 0x9C463D32;
    /** RuneLite BackgroundComponent strokes: RGB x 0.8 (outside) and x 1.2 (inside), alpha x 1.4 = 218. */
    static final int OUTSIDE_STROKE = 0xDA383028;
    static final int INSIDE_STROKE = 0xDA54493C;
    /** RuneLite ComponentConstants.STANDARD_WIDTH / STANDARD_BORDER. */
    static final int PANEL_WIDTH = 129;
    static final int PANEL_BORDER = 4;
    /**
     * Line height of RuneLite's regular RuneScape font at 16 pt (measured: height 16, ascent 14); RuneLite's LineComponent and
     * TitleComponent put each line's baseline at its top + this height.
     */
    static final int LINE = 16;
    static final int PANEL_GAP = 4;
    static final int SHADOW = 0xFF000000;
    /** Game-message colour of a notification (RuneLite posts its notifications to the chat as well). */
    private static final String NOTIFY_COLOUR = "<col=ef1020>";

    /** Commands from the sidebar (Swing thread), sent on the game thread by {@link #tickInput}. */
    private static final ConcurrentLinkedQueue<String> commands = new ConcurrentLinkedQueue<String>();
    private static volatile boolean photoStudioAvailable;
    private static volatile int[] photoActors = new int[0];

    private RspsHud() {
    }

    static boolean photoStudioAvailable() {
        return photoStudioAvailable;
    }

    static boolean isPhotoActor(int playerSlot) {
        if (!photoStudioAvailable) return false;
        for (int slot : photoActors) {
            if (slot == playerSlot) return true;
        }
        return false;
    }

    static void resetPhotoStudio() {
        photoStudioAvailable = false;
        photoActors = new int[0];
        RspsPhotoPanel.closeWindow(); // FOTOBOTS 14: the Photo Studio window closes on logout
        RspsSidebar.refreshLater();
    }

    static void handle(String payload) {
        int bar = payload.indexOf('|');
        String kind = bar < 0 ? payload : payload.substring(0, bar);
        String rest = bar < 0 ? "" : payload.substring(bar + 1);
        try {
            if (kind.equals("cfg") || kind.equals("hl") || kind.equals("hide")) {
                RspsHudConfig.handle(kind, rest);
                RspsHudGroundItems.markDirty();
                RspsSidebar.refreshLater();
            } else if (kind.equals("cfgadopt")) {
                // A2 round 3 / N93: the account never set these Stretched Mode settings - it takes this client's (RuneLite: the
                // client's config wins; a login never switches Stretched Mode off).
                RspsHudConfig.adopt(rest);
            } else if (kind.equals("boost")) {
                RspsHudBoosts.update(rest);
            } else if (kind.equals("opp")) {
                RspsHudOpponent.update(rest);
            } else if (kind.equals("hpbar")) {
                RspsHudBossBar.update(rest); // N606: OSRS boss HP HUD (interface 303)
            } else if (kind.equals("hpmarks")) {
                RspsHudBossBar.marks(rest); // HERCONTROLE-COX/25: the Vanguards' marks in that bar (303:16-19)
            } else if (kind.equals("pkh") || kind.equals("pkfight")) {
                RspsPkHud.handle(kind, rest); // v5 Bruine Bonen PK HUD (server PkHudSync)
            } else if (kind.equals("botsstaff") || kind.equals("bots")) {
                RspsBotPanel.handle(kind, rest); // Staff permission and bot-panel state.
            } else if (kind.equals("photo")) {
                photoStudioAvailable = rest.equals("1");
                RspsSidebar.refreshLater();
            } else if (kind.equals("photoactors") && photoStudioAvailable) {
                if (rest.isEmpty()) {
                    photoActors = new int[0];
                } else {
                    String[] slots = rest.split(",");
                    if (slots.length > 7) return;
                    int[] parsed = new int[slots.length];
                    for (int i = 0; i < slots.length; i++) {
                        parsed[i] = Integer.parseInt(slots[i]);
                        if (parsed[i] <= 0 || parsed[i] >= 2048) return;
                    }
                    photoActors = parsed;
                }
            } else if (kind.equals("photoroster") && photoStudioAvailable) {
                RspsPhotoPanel.handleRoster(rest); // FOTOBOTS 13: Photo Studio panel: new list
            } else if (kind.equals("photobot") && photoStudioAvailable) {
                RspsPhotoPanel.handleBot(rest);
            } else if (kind.equals("photogear") && photoStudioAvailable) {
                RspsPhotoPanel.handleGear(rest);
            } else if (kind.equals("photopreset") && photoStudioAvailable) {
                RspsPhotoPanel.handlePreset(rest);
            } else if (kind.equals("tmr")) {
                RspsHudTimers.update(rest);
            } else if (kind.equals("buf")) {
                RspsBuffTimers.update(rest); // RUNELITE-GELIJK-1212/13: the other Timers & Buffs (server BuffTimers)
            } else if (kind.equals("multi")) {
                RspsWildyLines.handle(rest); // RUNELITE-PLUGINS-12/09: Wilderness Lines (server multi chunks)
            } else if (kind.equals("heal")) {
                RspsStatusBars.handleHeals(rest); // RUNELITE-PLUGINS-12/17: Status Bars restore preview (server Food heals)
            } else if (kind.equals("agilo")) {
                RspsAgility.handleObstacles(rest); // RUNELITE-PLUGINS-12/31: Agility obstacles (server AgilityHud)
            } else if (kind.equals("agilo+")) {
                RspsAgility.addObstacles(rest); // 06-12: the obstacle list comes in pieces (hud payloads are max 200 chars)
            } else if (kind.equals("agilap")) {
                RspsAgility.handleLap(rest); // RUNELITE-PLUGINS-12/31: a lap
            } else if (kind.equals("chg")) {
                RspsItemCharges.handleServer(rest); // RUNELITE-PLUGINS-12/24: forging / binding / clay / explorer's ring charges
            } else if (kind.equals("pitem")) {
                RspsProtectItem.handle(rest); // DOOD-HOUDEN-WENS/06: Guardian Angel attuned = Protect Item usable (normal icon)
            } else if (kind.equals("slay")) {
                RspsSlayer.handle(rest); // RUNELITE-PLUGINS-12/30: Slayer task (server SlayerHud)
            } else if (kind.equals("slayt")) {
                RspsSlayer.handleTargets(rest); // RUNELITE-PLUGINS-12/30: the npcs in view that count for the task
            } else if (kind.equals("bosst")) {
                RspsBossTimers.handle(rest); // RUNELITE-PLUGINS-12/07: Boss Timers (server BossTimers)
            } else if (kind.equals("gi")) {
                RspsHudGroundItems.update(rest);
            } else if (kind.equals("gdelay")) {
                RspsHudGroundItems.setDespawnTicks(Integer.parseInt(rest));
            } else if (kind.equals("pvpf") || kind.equals("pvpclear") || kind.equals("pvpdel") || kind.equals("pvplog")) {
                RspsPvpPerformance.handle(kind, rest); // RUNELITE-PLUGINS-12/10: PvP Performance Tracker (server PvpPerformance)
            } else if (kind.equals("loot") || kind.equals("lootr") || kind.equals("lootclear")) {
                RspsLootTracker.handle(kind, rest);
            } else if (kind.equals("cine")) {
                // Cinematic mode for scripted scenes (IntroGuardScene).
                RspsCinematic.handle(rest);
            } else if (kind.startsWith("qh")) {
                // Quest Helper side panel (QuestHelperPanel.kt on the server).
                RspsQuestHelper.handle(kind, rest);
            } else if (kind.equals("open")) {
                RspsSidebar.openLater(rest.length() > 0 ? rest : null);
            } else if (kind.equals("close")) {
                RspsSidebar.closeLater();
            } else if (kind.equals("render")) {
                RspsRenderTest.handle(rest);
            } else if (kind.equals("grave")) {
                // The player's own gravestone on the world map (owner 2026-10-04 031637).
                GraveWorldMapMarker.update(rest);
            } else if (kind.equals("chest")) {
                // N273: the blue arrow over the Deadman's Chest on the world map.
                ChestWorldMapMarker.update(rest);
            } else if (kind.equals("npcicons")) {
                // World-map icons of npcs with a map element, at their live posts (owner 2026-10-09 214334).
                NpcWorldMapIcons.update(rest);
            } else if (kind.equals("locicons")) {
                // World-map icons of spawned locs with a map element (N231, the GE summoning obelisk).
                NpcWorldMapIcons.updateLocs(rest);
            } else if (kind.equals("dmmz") || kind.equals("dmmt")) {
                // Deadman HUD state (E16, owner 2026-10-03: "DE DMM HUD MAG NOOOIT VERDWIJNEN"): the HUD is no interface any more.
                DeadmanSkullHud.update(kind, rest);
            }
        } catch (RuntimeException malformed) {
            // A malformed payload must never break the packet loop; the next update replaces the state anyway.
        }
    }

    /** Login, logout, reconnect: the server resends everything, so no state may survive. */
    static void reset() { reset(true); }

    /** Bot permission was cleared before the login handshake; retain this connection's first staff push. */
    static void resetForLogin() { reset(false); }

    private static void reset(boolean resetBots) {
        RspsHudBoosts.reset();
        RspsHudOpponent.reset();
        RspsHudBossBar.reset();
        RspsPkHud.reset();
        if (resetBots) RspsBotPanel.reset(); // General resets still revoke permission and pending staff commands.
        if (resetBots) resetPhotoStudio();
        RspsHudTimers.reset();
        RspsBuffTimers.reset();
        RspsBossTimers.reset();
        RspsSlayer.reset();
        RspsProtectItem.reset();
        RspsItemCharges.resetServer();
        RspsAgility.reset();
        RspsWildyLines.reset();
        RspsNpcAggroTimer.resetForTest(); // AGRESSIE-TOLERANTIE-OSRS/02: a new login = a new server Player = fresh tolerance areas
        RspsHudGroundItems.reset();
        DeadmanSkullHud.reset();
        GraveWorldMapMarker.reset();
        ChestWorldMapMarker.reset();
        NpcWorldMapIcons.reset();
        RspsLootTracker.reset(LoginManager.username);
        RspsPvpPerformance.reset(); // the server pushes the saved fights at login
        RspsQuestHelper.reset();
        RspsQuestHelperHints.reset();
        RspsCinematic.reset();
        RspsXpDrops.reset();
        RspsXpTracker.session(LoginManager.username); // RUNELITE-PLUGINS-12/04
        commands.clear();
        RspsRenderTest.cull = true;
        RspsRenderTest.alphaDepth = false;
    }

    /** Queues a `hud ...` command for the server (any thread); it goes out on the next client cycle. */
    static void command(String command) {
        commands.add(command);
    }

    /** Last command sent (tests). */
    static String lastSent;

    /** Client input loop (game thread): sends the queued commands while in game. */
    static void tickInput() {
        if (!com.jagex.core.constants.MainLogicStep.isAtGameScreen(MainLogicManager.step)) {
            return;
        }
        RspsBotPanel.tickInput(); // Same typed-command helper, on the game thread only.
        for (String command = commands.poll(); command != null; command = commands.poll()) {
            lastSent = command;
            try {
                RspsDev.send(command);
            } catch (RuntimeException notConnected) {
                // Reconnecting: the server's login push restores the saved values anyway.
            }
        }
    }

    /** Tests: sends what is queued without a game connection. */
    static String drainForTest() {
        String last = null;
        for (String command = commands.poll(); command != null; command = commands.poll()) {
            last = command;
        }
        return last;
    }

    /** A RuneLite notification: here a game message in the chatbox. */
    /** Last notification (tests). */
    static String lastNotification;

    static void notify(String message) {
        lastNotification = message;
        try {
            ChatHistory.add(0, 0, "", "", "", NOTIFY_COLOUR + message);
        } catch (RuntimeException noChat) {
            // Not in game: nothing to show it in.
        }
    }

    /** Height of the mouse-over text line ("Walk here / 5 more options", b12 at optionsY + 16) plus a gap. */
    private static final int HOVER_TEXT_CLEARANCE = 22;

    /**
     * Called from the scene pass while the scene camera is still set, clipped to the viewport. The panels stack at the
     * top-left of the game view, below the mouse-over text - Opponent, Boosts, then the infobox row (Timers & Buffs and
     * the boost infoboxes); a panel the player moved (Alt + drag) keeps its own spot and leaves the stack.
     */
    static void render(int x, int y, int width, int height) {
        if (Toolkit.active != null && RspsCinematic.curtain) {
            Toolkit.active.fillRect(x, y, width, height, 0xFF000000);
        }
        if (Toolkit.active == null || PlayerEntity.self == null || RspsCinematic.active) {
            return;
        }
        if (RspsHudConfig.enabled("grounditems")) {
            RspsHudGroundItems.render(x, y);
        }
        RspsGroundMarkers.render(x, y); // RUNELITE-PLUGINS-12/02: RuneLite Ground Markers
        RspsAgility.render(x, y); // RUNELITE-GELIJK-1212/17: RuneLite Agility "Highlight stick"
        RspsTileIndicators.render(x, y); // RUNELITE-PLUGINS-12/01: RuneLite Tile Indicators
        RspsWildyLines.render(x, y); // RUNELITE-PLUGINS-12/09: Wilderness Lines (server multi chunks)
        RspsNpcIndicators.render(x, y); // RUNELITE-PLUGINS-12/28: NPC Indicators tiles + names
        RspsNpcAggroTimer.render(x, y); // RUNELITE-PLUGINS-12/29: NPC Aggression Timer area lines
        RspsSlayer.render(x, y); // RUNELITE-PLUGINS-12/30: Slayer target tiles
        RspsSlayer.renderWeakness(x, y); // RUNELITE-PLUGINS-12/36: Slayer monster weakness
        RspsQuestHelperHints.drawNpcHighlight(x, y);
        RspsToaExtended.render(x, y, width, height); // N610: RuneLite ToA Extended scene overlays
        RspsScriptOverlay.drawTarget(x, y); // v4 Bruine Bonen Technologia: box + name on your target
        RspsHudBossBar.render(x, y, width, height); // N606: OSRS boss HP HUD, top centre
        int top = y + PANEL_GAP;
        if (InterfaceManager.optionsComponent != null) {
            top = Math.max(top, InterfaceManager.optionsY + HOVER_TEXT_CLEARANCE);
        }
        int stackY = top;
        // N609 14-11: RuneLite WidgetOverlay ToaHud.CONTENT / ToaLobby.CONTENT are managed TOP_LEFT overlays, so the infobox
        // stack starts below the ToA HUD instead of drawing over 'Level: N' and the timer.
        if (now() - toaContentSeen <= TOA_CONTENT_RECENT_MS && toaContentBottom > 0) {
            stackY = Math.max(stackY, toaContentBottom + PANEL_GAP);
        }
        // v5: against a player the PK HUD already shows name + health, so Opponent Information keeps to npcs then.
        // N606: RuneLite OpponentInfoOverlay.hasHpHud - no Opponent Information for the npc the OSRS HP HUD shows.
        if (RspsHudConfig.enabled("opponent") && !RspsHudBossBar.shows(RspsHudOpponent.npcIndex())) {
            int opponentHeight = RspsHudOpponent.height();
            stackY = panel(RspsHudOpponent.ID, RspsHudOpponent.width(), opponentHeight, x, y, width, height, stackY);
        }
        // DMM-HUD-OSRS/06 (owner 2026-12-05 'status paneel bruine bonen kan volledig verwijderd worden'): no Bruine Bonen status panel.
        int fightHeight = RspsPkHud.fightHeight();
        stackY = panel(RspsPkHud.FIGHT_ID, RspsPkHud.fightWidth(), fightHeight, x, y, width, height, stackY);
        RspsInfoBoxes.clear();
        // RUNELITE-PLUGINS-12/31: Agility lap counter (LapCounterOverlay, TOP_LEFT; Alt-drag moves it).
        stackY = panel(RspsAgility.ID, RspsAgility.WIDTH, RspsAgility.height(), x, y, width, height, stackY);
        if (RspsHudConfig.enabled("boosts")) {
            RspsHudBoosts.checkThreshold();
            stackY = panel(RspsHudBoosts.ID, RspsHudBoosts.width(), RspsHudBoosts.height(), x, y, width, height, stackY);
            RspsHudBoosts.addInfoboxes();
        }
        // RUNELITE-PLUGINS-12/21: XP Tracker 'Add to canvas' (XpInfoBoxOverlay, TOP_LEFT panels; Alt-drag moves each).
        if (RspsHudConfig.enabled("xptracker")) {
            for (int skill : RspsXpTracker.canvasSkills()) {
                stackY = panel(XP_CANVAS + skill, RspsXpTracker.CANVAS_WIDTH, RspsXpTracker.canvasHeight(), x, y, width, height, stackY);
            }
        }
        if (RspsHudConfig.enabled("timers")) {
            RspsHudTimers.addInfoboxes();
        }
        RspsBossTimers.addInfoboxes(); // RUNELITE-PLUGINS-12/07: its own plugin switch inside
        RspsNpcAggroTimer.addInfoboxes(); // RUNELITE-PLUGINS-12/29: NPC Aggression Timer
        RspsSlayer.addInfoboxes(); // RUNELITE-PLUGINS-12/30: Slayer task infobox
        RspsItemCharges.addInfoboxes(); // RUNELITE-PLUGINS-12/49: Item Charges infoboxes
        RspsItemCharges.flushNotify(); // RUNELITE-PLUGINS-12/53: break notification after its chat line
        if (RspsInfoBoxes.count() > 0) {
            // DMM-HUD-OSRS/04 (owner 2026-12-05 'exact osrs'): RuneLite InfoBoxOverlay = TOP_LEFT in the stack, also with the Deadman
            // HUD on screen (replaces N105 'beside the DMM-HUD').
            panel(RspsInfoBoxes.ID, RspsInfoBoxes.width(), RspsInfoBoxes.height(), x, y, width, height, stackY);
            RspsInfoBoxes.drawTooltip(x, y, width, height);
        }
        // RUNELITE-PLUGINS-12/10: PvP Performance Tracker fight overlay, OverlayPosition.BOTTOM_RIGHT (Alt-drag moves it).
        if (RspsPvpPerformance.showing()) {
            int pw = RspsPvpPerformance.width();
            int ph = RspsPvpPerformance.height();
            if (ph > 0) {
                int px = x + width - pw - PANEL_GAP;
                int py = y + height - ph - PANEL_GAP;
                // RUNELITE-PLUGINS-12/47: RuneLite stacks BOTTOM_RIGHT overlays clear of the game's own bottom-right HUD; here the
                // Deadman skull / 'Level: n' block sits in that corner, so the default spot goes above it instead of over it.
                int[] block = DeadmanSkullHud.recentBlock();
                if (block != null && px < block[0] + block[2] && px + pw > block[0] && py < block[1] + block[3] && py + ph > block[1]) {
                    py = Math.max(y + PANEL_GAP, block[1] - ph - PANEL_GAP);
                }
                int[] at = RspsOverlayLayout.place(RspsPvpPerformance.ID, px, py, pw, ph, x, y, width, height);
                RspsPvpPerformance.draw(at[0], at[1]);
                RspsOverlayLayout.decorate(RspsPvpPerformance.ID);
            }
        }
        // N207: OSRS XP drops at the right of the game view, under the XP counter.
        RspsXpDrops.draw(x, y, width, height);
        RspsXpTracker.tick(System.currentTimeMillis(), true); // RUNELITE-PLUGINS-12/04: trained time (only counts while in game)
        // Developer place mode (owner 2026-10-06): the selected decoration's values and keys.
        if (RspsDev.placing) {
            RspsDev.drawOverlay(x, y, width, height);
        }
    }

    /** RuneLite InterfaceID ToaHud.CONTENT 0x01e1_0003 (481:3) and ToaLobby.CONTENT 0x0305_0002 (773:2) as our imported groups. */
    static final int TOA_HUD_CONTENT = (1186 << 16) | 3;
    static final int TOA_LOBBY_CONTENT = (1190 << 16) | 2;
    private static final long TOA_CONTENT_RECENT_MS = 300L;
    private static int toaContentBottom = -1;
    private static long toaContentSeen;

    /**
     * InterfaceManager.draw: a visible component of the ToA HUD / lobby (groups 1186 / 1190) was drawn at (x, y); the scene pass
     * reads it next frame. 14-11 testclient: the content LAYER (481:3) is taller than what it shows (the Boosts panel was pushed
     * out of the view), so - as RspsUiTrace measures 'where an interface really draws' (1186 = 3,27 113x131) - only components
     * that show something (sprite, model, text) count, which matches the visible bounds RuneLite's widget overlay stacks under.
     */
    static void interfaceDrawn(Component child, int x, int y) {
        int hash = child.slot != -1 ? child.slot : child.id; // as RspsUiTrace
        if (hash < 0) {
            return;
        }
        int group = hash >>> 16;
        if (group != TOA_HUD_CONTENT >>> 16 && group != TOA_LOBBY_CONTENT >>> 16) {
            return;
        }
        boolean content = child.type == 3 || child.type == 5 || child.type == 6 || (child.type == 4 && child.text != null && !child.text.isEmpty());
        if (!content || child.width <= 0 || child.height <= 0) {
            return;
        }
        long t = now();
        int bottom = y + child.height;
        // both layers can be open in one frame: keep the lower edge of this frame
        toaContentBottom = t - toaContentSeen <= 20L ? Math.max(toaContentBottom, bottom) : bottom;
        toaContentSeen = t;
    }

    /** Places and draws one panel; returns the next free y of the default stack. */
    /** Overlay-layout id prefix of the XP Tracker on-screen trackers (+ skill index). */
    static final String XP_CANVAS = "xptracker.canvas.";

    private static int panel(String id, int panelWidth, int panelHeight, int viewX, int viewY, int viewWidth, int viewHeight, int stackY) {
        if (panelHeight <= 0 || panelWidth <= 0) {
            return stackY;
        }
        boolean moved = RspsOverlayLayout.isMoved(id);
        int[] at = RspsOverlayLayout.place(id, viewX + PANEL_GAP, stackY, panelWidth, panelHeight, viewX, viewY, viewWidth, viewHeight);
        if (id.equals(RspsHudOpponent.ID)) {
            RspsHudOpponent.draw(at[0], at[1]);
        } else if (id.equals(RspsScriptOverlay.ID)) {
            RspsScriptOverlay.draw(at[0], at[1]);
        } else if (id.equals(RspsPkHud.FIGHT_ID)) {
            RspsPkHud.drawFight(at[0], at[1]);
        } else if (id.equals(RspsHudBoosts.ID)) {
            RspsHudBoosts.draw(at[0], at[1], panelHeight);
        } else if (id.equals(RspsAgility.ID)) {
            RspsAgility.draw(at[0], at[1]);
        } else if (id.startsWith(XP_CANVAS)) {
            RspsXpTracker.drawCanvas(Integer.parseInt(id.substring(XP_CANVAS.length())), at[0], at[1]);
        } else {
            RspsInfoBoxes.draw(at[0], at[1]);
        }
        RspsOverlayLayout.decorate(id);
        return moved ? stackY : stackY + panelHeight + PANEL_GAP;
    }

    static long now() {
        return System.currentTimeMillis();
    }

    /** End time for a server countdown of {@code ticks} ticks received now; -1 when there is none. */
    static long endTime(int ticks) {
        return ticks <= 0 ? -1L : now() + ticks * TICK_MS;
    }

    /** m:ss until {@code endMs} (never below 0:00) - RuneLite Timer "%d:%02d", seconds truncated like Timer.getText. */
    static String countdown(long endMs) {
        long left = Math.max(0L, endMs - now());
        long seconds = left / 1000L;
        long s = seconds % 60L;
        return (seconds / 60L) + ":" + (s < 10L ? "0" : "") + s;
    }

    static Font font() {
        return Fonts.p12 != null ? Fonts.p12 : Fonts.b12;
    }

    static FontMetrics metrics() {
        return Fonts.p12Metrics != null ? Fonts.p12Metrics : Fonts.b12Metrics;
    }

    static int width(FontMetrics metrics, String text) {
        return metrics == null ? text.length() * 6 : metrics.stringWidth(text);
    }

    /** Text with RuneLite's shadow, or with a one-pixel black outline instead ("Text outline"). */
    static void text(Font font, String text, int x, int y, int colour, boolean outline) {
        if (outline) {
            font.render(text, x - 1, y, 0, SHADOW);
            font.render(text, x + 1, y, 0, SHADOW);
            font.render(text, x, y - 1, 0, SHADOW);
            font.render(text, x, y + 1, 0, SHADOW);
            font.render(text, x, y, 0, colour);
        } else {
            font.render(text, x, y, SHADOW, colour);
        }
    }

    /** RuneLite TooltipOverlay.UNDER_OFFSET and TooltipComponent.OFFSET. */
    private static final int TOOLTIP_UNDER = 24;
    private static final int TOOLTIP_PADDING = 4;

    /**
     * RuneLite TooltipComponent under the cursor (TooltipOverlay, "under cursor"): the overlay background, 4 px padding, one
     * line per {@code </br>}, white text with {@code <col=rrggbb>} colour changes, kept inside the game view.
     */
    static void tooltip(String text, int mouseX, int mouseY, int viewX, int viewY, int viewWidth, int viewHeight) {
        Font font = font();
        FontMetrics metrics = metrics();
        String[] lines = text.split("</?br>");
        int lineHeight = metrics == null ? 14 : metrics.verticalSpacing;
        int textWidth = 0;
        for (String line : lines) {
            textWidth = Math.max(textWidth, width(metrics, stripTags(line)));
        }
        int boxWidth = textWidth + TOOLTIP_PADDING * 2;
        int boxHeight = lines.length * lineHeight + TOOLTIP_PADDING * 2;
        int bx = Math.max(viewX, Math.min(viewX + viewWidth - boxWidth, mouseX));
        int by = Math.max(viewY, Math.min(viewY + viewHeight - boxHeight, mouseY + TOOLTIP_UNDER));
        drawTooltipLines(lines, font, metrics, bx, by, boxWidth, boxHeight, lineHeight);
    }

    static void specialAttackTooltip(String description, int right, int mouseY, int viewBottom) {
        FontMetrics metrics = metrics();
        int availableWidth = Math.min(250, right - TOOLTIP_PADDING * 2);
        if (availableWidth <= 0) {
            return;
        }
        String[] lines = wrapSpecialAttackTooltip(description, metrics, availableWidth);
        int lineHeight = metrics == null ? 14 : metrics.verticalSpacing;
        int boxWidth = TOOLTIP_PADDING * 2;
        for (String line : lines) {
            boxWidth = Math.max(boxWidth, width(metrics, line) + TOOLTIP_PADDING * 2);
        }
        int boxHeight = lines.length * lineHeight + TOOLTIP_PADDING * 2;
        int y = specialAttackTooltipY(mouseY, boxHeight, viewBottom);
        drawTooltipLines(lines, font(), metrics, right - boxWidth, y, boxWidth, boxHeight, lineHeight);
    }

    static int specialAttackTooltipY(int mouseY, int boxHeight, int viewBottom) {
        return Math.max(0, Math.min(mouseY - boxHeight / 2, viewBottom - boxHeight));
    }

    static String[] wrapSpecialAttackTooltip(String description, FontMetrics metrics, int maxWidth) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        String line = "";
        for (String word : description.split("\\s+")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && width(metrics, next) > maxWidth) {
                lines.add(line);
                line = word;
            } else {
                line = next;
            }
        }
        lines.add(line);
        return lines.toArray(new String[0]);
    }

    private static void drawTooltipLines(String[] lines, Font font, FontMetrics metrics, int bx, int by, int boxWidth, int boxHeight, int lineHeight) {
        box(bx, by, boxWidth, boxHeight);
        int descent = metrics == null ? 3 : Math.max(0, lineHeight - metrics.paddingTop);
        for (int i = 0; i < lines.length; i++) {
            int lx = bx + TOOLTIP_PADDING;
            int ly = by + TOOLTIP_PADDING + (i + 1) * lineHeight - descent;
            int colour = 0xFFFFFFFF;
            String line = lines[i];
            int at = 0;
            while (at < line.length()) {
                int tag = line.indexOf('<', at);
                String part = tag < 0 ? line.substring(at) : line.substring(at, tag);
                if (part.length() > 0) {
                    text(font, part, lx, ly, colour, false);
                    lx += width(metrics, part);
                }
                if (tag < 0) {
                    break;
                }
                int end = line.indexOf('>', tag);
                if (end < 0) {
                    break;
                }
                String name = line.substring(tag + 1, end);
                if (name.startsWith("col=")) {
                    try {
                        colour = 0xFF000000 | Integer.parseInt(name.substring(4), 16);
                    } catch (NumberFormatException ignored) {
                        // a broken tag keeps the colour
                    }
                } else if (name.equals("/col")) {
                    colour = 0xFFFFFFFF;
                }
                at = end + 1;
            }
        }
    }

    private static String stripTags(String line) {
        return line.replaceAll("<[^>]*>", "");
    }

    /** RuneLite BackgroundComponent: the fill, an outside stroke on the edge and an inside stroke one pixel in. */
    static void box(int x, int y, int width, int height) {
        Toolkit.active.fillRect(x, y, width, height, PANEL_BACKGROUND);
        Toolkit.active.outlineRect(x, y, width, height, OUTSIDE_STROKE);
        Toolkit.active.outlineRect(x + 1, y + 1, width - 2, height - 2, INSIDE_STROKE);
    }

    /**
     * Compact value in the owner's format (2026-09-29 example: "2.4M", "18.4K", "4.8K"): below 1 000 the exact number,
     * then K / M / B with one decimal while it is below 100 of the unit.
     */
    static String formatValue(long value) {
        if (value < 0L) {
            value = 0L;
        }
        if (value < 1_000L) {
            return Long.toString(value);
        }
        if (value < 1_000_000L) {
            return oneDecimal(value, 1_000L) + "K";
        }
        if (value < 1_000_000_000L) {
            return oneDecimal(value, 1_000_000L) + "M";
        }
        return oneDecimal(value, 1_000_000_000L) + "B";
    }

    private static String oneDecimal(long value, long unit) {
        long tenths = value * 10L / unit;
        long whole = tenths / 10L;
        long decimal = tenths % 10L;
        return decimal == 0L || whole >= 100L ? Long.toString(whole) : whole + "." + decimal;
    }
}
