/**
 * Guards RUNELITE-GELIJK-1212/14: RuneLite's Chat Filter, Chat History and Chat Notifications (1.13.10) on the 667 chat.
 */
public final class ChatPluginsRegressionTest {

    private static final int GAME = 0;
    private static final int PUBLIC = 2;
    private static final int PM_IN = 3;
    private static final int PM_OUT = 6;

    public static void main(String[] args) throws Exception {
        RspsHudConfig.resetToDefaults();
        RspsHudConfig.clearTextsForTest();
        require(!RspsHudConfig.enabled("chatfilter") && RspsHudConfig.enabled("chathistory") && !RspsHudConfig.enabled("chatnotification"), "RuneLite's enabledByDefault");
        PlayerEntity.self = player();
        PlayerEntity.self.displayName = "Own Name";
        filter();
        collapse();
        notifications();
        history();
        System.out.println("ChatPluginsRegressionTest OK");
    }

    private static void filter() throws Exception {
        empty();
        say(PUBLIC, "Bob", "that is a Badword, badword!");
        RspsHudConfig.setText("chatfilter.filteredWords", "badword, other");
        require("that is a Badword, badword!".equals(shown(0)), "plugin off: untouched");
        RspsHudConfig.put("chatfilter.enabled", "true");
        require("that is a *******, *******!".equals(shown(0)), "words become stars, case-insensitive: " + shown(0));
        say(PUBLIC, "Own Name", "badword");
        require("badword".equals(shown(0)), "your own line is never filtered");
        say(GAME, "", "badword");
        require("badword".equals(shown(0)), "game chat only with its own setting");
        RspsHudConfig.put("chatfilter.filterGameChat", "true");
        require("*******".equals(shown(0)), "filter game chat");
        RspsHudConfig.put("chatfilter.filterType", "CENSOR_MESSAGE");
        require(RspsChatFilter.CENSOR_MESSAGE.equals(shown(0)), "censor message");
        RspsHudConfig.put("chatfilter.filterType", "REMOVE_MESSAGE");
        require("badword".equals(shown(0)) && RspsChatFilter.line(1) == null, "removed lines leave no gap: the own line moves up");
        require(ChatHistory.getLine(2) != null, "the history itself keeps every line");

        RspsHudConfig.put("chatfilter.filterType", "CENSOR_WORDS");
        RspsHudConfig.setText("chatfilter.filteredWords", "");
        RspsHudConfig.setText("chatfilter.filteredRegex", "[broken\nb[o0]nd");
        RspsHudConfig.setText("chatfilter.filteredNames", "^spam.*");
        empty();
        say(PUBLIC, "Bob", "sell <lt>b0nd<gt>");
        require("sell <lt>****<gt>".equals(shown(0)), "regex, a broken one skipped, escapes kept: " + shown(0));
        say(PUBLIC, "<img=1>Spam_bot", "hello");
        require("*****".equals(shown(0)), "filtered name: the whole message");
        FriendsList.names[0] = "Spam bot";
        FriendsList.count = 1;
        FriendsList.lastTransmit++;
        require("hello".equals(shown(0)), "friends are not filtered by default");
        RspsHudConfig.put("chatfilter.filterFriends", "true");
        require("*****".equals(shown(0)), "filter friends");
        PlayerEntity spam = player();
        spam.displayName = "Spam bot";
        require("*****".equals(RspsChatFilter.overhead(spam, "hello")), "overhead text too");
        require("hi".equals(RspsChatFilter.overhead(PlayerEntity.self, "hi")), "own overhead text untouched");
        FriendsList.count = 0;
        RspsHudConfig.resetToDefaults();
        RspsHudConfig.clearTextsForTest();
    }

    private static void collapse() {
        RspsHudConfig.put("chatfilter.enabled", "true");
        RspsHudConfig.put("chatfilter.collapseGameChat", "true");
        RspsHudConfig.put("chatfilter.collapsePlayerChat", "true");
        empty();
        say(GAME, "", "You mine some ore.");
        say(GAME, "", "Something else.");
        say(GAME, "", "You mine some ore.");
        require("You mine some ore. (2)".equals(shown(0)) && "Something else.".equals(shown(1)) && RspsChatFilter.line(2) == null, "duplicate game lines collapse into the newest");
        say(PUBLIC, "Bob", "wave");
        say(PUBLIC, "Jan", "wave");
        require("wave".equals(shown(0)) && "wave".equals(shown(1)), "another player's same text is no duplicate");
        RspsHudConfig.put("chatfilter.maxRepeatedPublicChats", "2");
        say(PUBLIC, "Bob", "wave");
        require("wave (2)".equals(shown(0)), "second time: still shown");
        say(PUBLIC, "Bob", "wave");
        require("Jan".equals(RspsChatFilter.line(0).name), "third time: blocked by the repeat filter");
        RspsHudConfig.resetToDefaults();
    }

    private static void notifications() {
        RspsHudConfig.put("chatnotification.enabled", "true");
        RspsHudConfig.setText("chatnotification.highlightWordsString", "dragon");
        empty();
        say(PUBLIC, "Bob", "hey own name look");
        String raw = ChatHistory.getLine(0).message;
        require("hey <colHIGHLIGHT><u>Own Name</u><colNORMAL> look".equals(raw), "own name: " + raw);
        require("hey <col=000000><u>Own Name</u><col=0000ff> look".equals(RspsChatNotifications.colours(PUBLIC, raw, false)), "opaque colours");
        require("hey <col=ffffff><u>Own Name</u><col=7fa9ff> look".equals(RspsChatNotifications.colours(PUBLIC, raw, true)), "transparent colours");
        say(GAME, "", "<col=ff0000>A dragon</col> drops a dragonfruit and a Dragon.");
        raw = ChatHistory.getLine(0).message;
        require("<col=ff0000>A <colHIGHLIGHT>dragon<col=ff0000></col> drops a dragonfruit and a <colHIGHLIGHT>Dragon<colNORMAL>.".equals(raw), "whole words, back to the line's colour: " + raw);
        say(PUBLIC, "Own Name", "my dragon");
        require("my dragon".equals(ChatHistory.getLine(0).message), "your own line is not highlighted");

        RspsChatNotices.lastNotification = null;
        say(100, "Bob", "wishes to trade with you.");
        require(RspsChatNotices.lastNotification == null, "every notification is off by default");
        RspsHudConfig.put("chatnotification.notifyOnTrade", "true");
        RspsHudConfig.put("chatnotification.notifyOnDuel", "true");
        RspsHudConfig.put("chatnotification.notifyOnBroadcast", "true");
        RspsHudConfig.put("chatnotification.notifyOnPM", "true");
        RspsHudConfig.put("chatnotification.notifyOnHighlight", "true");
        say(100, "Bob", "wishes to trade with you.");
        notified("Bob wishes to trade with you.");
        say(101, "Bob", "wishes to duel with you (stake).");
        notified("Bob wishes to duel with you (stake).");
        say(GAME, "", "<col=a53fff>News: a chest spawned</col>");
        notified("News: a chest spawned");
        say(PM_IN, "Bob", "psst");
        notified("Bob: psst");
        say(PUBLIC, "Bob", "a dragon!");
        notified("Bob: a dragon!");
        say(PUBLIC, "Bob", "own name saw a dragon!");
        notified("Bob: own name saw a dragon!");
        require(ChatHistory.getLine(0).message.contains("<u>Own Name</u>"), "the chat still highlights the display name");
        RspsHudConfig.resetToDefaults();
        RspsHudConfig.clearTextsForTest();
    }

    private static void history() {
        RspsChatHistory.clearForTest();
        empty();
        say(PUBLIC, "Bob", "before");
        say(PM_OUT, "Jan", "to jan");
        say(GAME, "", "You mine some ore.");
        long time = ChatHistory.getLine(1).time;
        empty();
        RspsChatHistory.login();
        say(GAME, "", "Loading");
        require(ChatHistory.getLine(1) == null, "nothing back before the welcome message");
        say(GAME, "", "Welcome to 78legacy.");
        require("to jan".equals(shown(0)) && "before".equals(shown(1)) && "Welcome to 78legacy.".equals(shown(2)), "player chat back after the welcome message, no game lines");
        require(ChatHistory.getLine(0).time == time, "with its own time");
        say(GAME, "", "Welcome to 78legacy.");
        require("to jan".equals(shown(1)), "once per login");

        say(PM_IN, "Bob", "hi");
        require("Jan".equals(RspsChatHistory.findPreviousFriend("Bob")) && "Bob".equals(RspsChatHistory.findPreviousFriend("Jan")), "Tab cycles the private message targets");
        require("Bob".equals(RspsChatHistory.findPreviousFriend("Unknown")), "an unknown target goes to the last one");

        Component tab = new Component();
        tab.slot = 751 << 16 | 5;
        tab.onOp = new Object[] {175, 1, 3};
        require(RspsChatHistory.tab(tab) == 3 && RspsChatHistory.clearOption(3).equals("<col=ffff00>Private:</col> Clear history"), "the Private tab");
        tab.onOp = new Object[] {1, 1, 3};
        require(RspsChatHistory.tab(tab) == -1, "another button is no tab");

        Component row = new Component();
        row.onOp = new Object[] {86, 1, "Bob", 0};
        say(PUBLIC, "Own Name", "mine");
        require(RspsChatHistory.copyLine(row) == null, "no copy option on your own line");
        row.onOp[3] = 1;
        ChatLine line = RspsChatHistory.copyLine(row);
        require(line != null && "hi".equals(line.message), "copy option on another player's line");
        require(RspsChatHistory.handle(RspsChatHistory.ACTION_COPY, line.uid) && "hi".equals(RspsChatHistory.lastCopied), "copy");
        require(!RspsChatHistory.handle(44, 1), "other actions go on");

        RspsChatHistory.handle(RspsChatHistory.ACTION_CLEAR, 3);
        for (int i = 0; i < 100; i++) {
            ChatLine left = ChatHistory.getLine(i);
            require(left == null || left.type != PM_IN && left.type != PM_OUT, "private lines gone");
        }
        require(RspsChatHistory.findPreviousFriend("Bob") == null, "and the targets");
        require("before".equals(shown(2)), "the other lines stay: " + shown(2));
        RspsChatHistory.handle(RspsChatHistory.ACTION_CLEAR, 0);
        require(ChatHistory.getLine(0) == null, "All clears everything");
        RspsChatHistory.login();
        say(GAME, "", "Welcome to 78legacy.");
        require(ChatHistory.getLine(1) == null, "cleared lines do not come back at the next login");
    }

    /** Without the cache there are no graphics / worn defaults, so no constructor. */
    private static PlayerEntity player() throws Exception {
        java.lang.reflect.Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (PlayerEntity) ((sun.misc.Unsafe) field.get(null)).allocateInstance(PlayerEntity.class);
    }

    private static void empty() {
        for (int i = 0; i < ChatHistory.lines.length; i++) {
            ChatHistory.lines[i] = null;
        }
        ChatHistory.version++;
        RspsChatFilter.login();
    }

    private static void say(int type, String name, String message) {
        ChatHistory.add(type, 0, name, name, name, null, -1, message);
    }

    private static String shown(int index) {
        return RspsChatFilter.text(index);
    }

    private static void notified(String text) {
        require(text.equals(RspsChatNotices.lastNotification), "notification '" + text + "', was " + RspsChatNotices.lastNotification);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
