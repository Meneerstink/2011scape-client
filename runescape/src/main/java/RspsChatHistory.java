import rs2.client.event.keyboard.KeyLog;

import java.awt.datatransfer.StringSelection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * RUNELITE-GELIJK-1212/14: RuneLite's Chat History (net.runelite.client.plugins.chathistory 1.13.10, on by default): "Retain your
 * chat history when logging in/out or world hopping" - the player chat comes back after the welcome message, Tab cycles the target of
 * a private message, "Copy to clipboard" on another player's line and "Clear history" on the chat tabs. The 667 tabs have no Clear
 * option of their own (OSRS has one on Public, Private, Channel and Clan), so all of them get it, as the setting's name says.
 */
final class RspsChatHistory {

    static final String PLUGIN = "chathistory";
    static final int ACTION_COPY = 1953;
    static final int ACTION_CLEAR = 1954;

    private static final int FRIENDS_MAX_SIZE = 5;
    private static final int KEY_TAB = 80;
    private static final int CHAT_TABS = 751;
    /** Script 175: a chat tab's onOp = [175, op, tab]. */
    private static final int TAB_SCRIPT = 175;
    /** Script 84's onOp for a player's line: [86, op, name, line]. */
    private static final int LINE_SCRIPT = 86;
    /** varc 5 = 6: typing a private message; varcstr 22 the text so far, 23 its target (script 107). */
    private static final int VARC_INPUT_MODE = 5;
    private static final int INPUT_PRIVATE_MESSAGE = 6;
    private static final int VARCSTR_INPUT = 22;
    private static final int VARCSTR_TARGET = 23;
    private static final int OPEN_PRIVATE_MESSAGE = 107;
    private static final int INPUT_REBUILD = 1564;

    /** Script 175's tab number -> its name; the types each tab shows = script 193. */
    static final String[] TAB_NAMES = {"", "Game", "Public", "Private", "Friends", "Trade", "Assist", "Clan"};
    private static final int[][] TAB_TYPES = {
        {},
        {0, 4, 14, 26, 27, 28, 29, 109, 110, 117},
        {1, 2, 17, 116},
        {3, 5, 6, 7, 18, 19, 30, 31},
        {9, 11, 20},
        {100, 101, 103, 105, 106, 108, 111, 112, 113, 114, 118},
        {102, 104},
        {41, 42, 43, 44, 45, 46, 107},
    };

    private static final class Saved {
        final int type;
        final int flags;
        final String name;
        final String nameUnfiltered;
        final String displayName;
        final String clan;
        final int quickChatId;
        final String message;
        final long time;

        Saved(ChatLine line) {
            this.type = line.type;
            this.flags = line.flags;
            this.name = line.name;
            this.nameUnfiltered = line.nameUnfiltered;
            this.displayName = line.displayName;
            this.clan = line.clan;
            this.quickChatId = line.quickChatId;
            this.message = line.message;
            this.time = line.time;
        }
    }

    private static final Deque<Saved> messageQueue = new ArrayDeque<Saved>();
    private static final Deque<String> friends = new ArrayDeque<String>();
    private static boolean replay;
    /** Last copied text (tests). */
    static String lastCopied;

    private RspsChatHistory() {
    }

    private static boolean on(String key) {
        return RspsHudConfig.enabled(PLUGIN) && RspsHudConfig.bool(PLUGIN + "." + key);
    }

    /** Static102: a login dropped every line. */
    static void login() {
        replay = true;
    }

    /** onChatMessage (ChatHistory.add), not for replayed lines. */
    static void added(ChatLine line) {
        if (!RspsHudConfig.enabled(PLUGIN)) {
            messageQueue.clear();
            friends.clear();
            return;
        }
        if (line.type == 0 && replay && RspsChatFilter.removeTags(line.message).startsWith("Welcome to")) {
            replay = false;
            if (on("retainChatHistory")) {
                for (Saved s : messageQueue) {
                    ChatHistory.replay(s.type, s.flags, s.name, s.nameUnfiltered, s.displayName, s.clan, s.quickChatId, s.message, s.time);
                }
            }
            return;
        }
        boolean out = RspsChatFilter.isPrivateOut(line.type);
        if (out || RspsChatFilter.isPrivate(line.type)) {
            String name = RspsChatFilter.removeTags(line.name);
            if (!friends.remove(name) && friends.size() >= FRIENDS_MAX_SIZE) {
                friends.remove();
            }
            friends.add(name);
        }
        if (out || RspsChatFilter.isPlayerChat(line.type) || line.type == 43 || line.type == 46) {
            if (messageQueue.size() >= 100) {
                messageQueue.remove();
            }
            messageQueue.add(new Saved(line));
        }
    }

    /** InterfaceManager.addMiniMenuOptions, before the component's own options (the first added = the bottom, above Cancel). */
    static void addOptions(Component component) {
        if (component == null || component.onOp == null) {
            return;
        }
        if (component.slot == RspsChatTimestamps.CHAT_LAYER) {
            ChatLine line = on("copyToClipboard") ? copyLine(component) : null;
            if (line != null) {
                MiniMenu.addEntryInner(false, -1, line.uid, component.id, component.slot, "Copy to clipboard", ACTION_COPY + 2000, true, -1, component.opBase, line.uid, false);
            }
            return;
        }
        int tab = component.slot >>> 16 == CHAT_TABS && on("clearHistory") ? tab(component) : -1;
        if (tab >= 0) {
            MiniMenu.addEntryInner(false, -1, tab, component.id, component.slot, clearOption(tab), ACTION_CLEAR + 2000, true, -1, "", tab, false);
        }
    }

    /** The line a chatbox component shows when it is another player's (RuneLite: the lines with a Report option), friend or not; else null. */
    static ChatLine copyLine(Component component) {
        Object[] hook = component.onOp;
        if (hook == null || hook.length < 4 || !Integer.valueOf(LINE_SCRIPT).equals(hook[0]) || !(hook[3] instanceof Integer)) {
            return null;
        }
        ChatLine line = RspsChatFilter.line((Integer) hook[3]);
        boolean other = line != null && RspsChatFilter.isPlayerChat(line.type) && !RspsChatFilter.sanitize(line.name).equalsIgnoreCase(RspsChatFilter.ownName());
        return other ? line : null;
    }

    /** The chat tab of a 751 button, -1 = another button (Report). */
    static int tab(Component component) {
        Object[] hook = component.onOp;
        if (hook == null || hook.length < 3 || !Integer.valueOf(TAB_SCRIPT).equals(hook[0]) || !(hook[2] instanceof Integer)) {
            return -1;
        }
        int tab = (Integer) hook[2];
        return tab >= 0 && tab < TAB_TYPES.length ? tab : -1;
    }

    static String clearOption(int tab) {
        return tab == 0 ? "Clear history" : "<col=ffff00>" + TAB_NAMES[tab] + ":</col> Clear history";
    }

    /** MiniMenu: the two client-only options. */
    static boolean handle(int action, long value) {
        if (action == ACTION_CLEAR) {
            clear((int) value);
            return true;
        }
        if (action != ACTION_COPY) {
            return false;
        }
        for (int i = 0; i < 100; i++) {
            ChatLine line = RspsChatFilter.line(i);
            if (line != null && line.uid == (int) value) {
                lastCopied = RspsChatFilter.unescape(RspsChatFilter.text(i));
                AvTrace.log("[chathistory] copy " + lastCopied);
                try {
                    if (client.clipboard != null) {
                        client.clipboard.setContents(new StringSelection(lastCopied), null);
                    }
                } catch (IllegalStateException busy) {
                    // another program holds the clipboard
                }
                break;
            }
        }
        return true;
    }

    /** clearChatboxHistory: the tab's lines go, here and from what a relog brings back. */
    static void clear(int tab) {
        if (tab < 0 || tab >= TAB_TYPES.length) {
            return;
        }
        if (tab == 0 || tab == 3) {
            friends.clear();
        }
        for (Iterator<Saved> it = messageQueue.iterator(); it.hasNext(); ) {
            if (inTab(tab, it.next().type)) {
                it.remove();
            }
        }
        List<ChatLine> keep = new ArrayList<ChatLine>();
        for (ChatLine line : ChatHistory.lines) {
            if (line != null && !inTab(tab, line.type)) {
                keep.add(line);
            }
        }
        for (int i = 0; i < ChatHistory.lines.length; i++) {
            ChatHistory.lines[i] = i < keep.size() ? keep.get(i) : null;
        }
        ChatHistory.refresh();
    }

    static boolean inTab(int tab, int type) {
        if (tab == 0) {
            return true;
        }
        for (int t : TAB_TYPES[tab]) {
            if (t == type) {
                return true;
            }
        }
        return false;
    }

    /** client key loop: Tab while typing a private message = the previous person you talked to; the text typed so far stays. */
    static boolean key(KeyLog log) {
        if (log.getKeyCode() != KEY_TAB || Static511.varcs == null || Static511.varcs[VARC_INPUT_MODE] != INPUT_PRIVATE_MESSAGE || !on("pmTargetCycling")) {
            return false;
        }
        if (log.getType() != KeyLog.TYPE_PRESSED) {
            return true; // the rest of the same key press
        }
        String target = findPreviousFriend(Static37.varcstrs[VARCSTR_TARGET]);
        if (target == null) {
            return false;
        }
        String typed = Static37.varcstrs[VARCSTR_INPUT];
        run(OPEN_PRIVATE_MESSAGE, target);
        run(INPUT_REBUILD, typed == null ? "" : typed);
        AvTrace.log("[chathistory] pm target " + target);
        return true;
    }

    private static void run(int script, String argument) {
        HookRequest hook = new HookRequest();
        hook.arguments = new Object[] {script, argument};
        ScriptRunner.executeHookInner(hook);
    }

    static String findPreviousFriend(String currentTarget) {
        if (currentTarget == null || friends.isEmpty()) {
            return null;
        }
        for (Iterator<String> it = friends.descendingIterator(); it.hasNext(); ) {
            if (it.next().equals(currentTarget)) {
                return it.hasNext() ? it.next() : friends.getLast();
            }
        }
        return friends.getLast();
    }

    static void clearForTest() {
        messageQueue.clear();
        friends.clear();
        replay = false;
    }
}
