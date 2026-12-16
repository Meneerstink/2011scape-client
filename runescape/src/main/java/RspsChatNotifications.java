import com.jagex.core.constants.WindowMode;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RUNELITE-GELIJK-1212/14: RuneLite's Chat Notifications (net.runelite.client.plugins.chatnotifications 1.13.10, enabledByDefault =
 * false): "Highlight and notify you of chat messages" - highlighted words / regular expressions / your own name, and a notification
 * for a trade, a duel, a broadcast, a private message, your name or a highlight. Notifications go through RspsChatNotices (Windows
 * tray + taskbar flash, never while the game window is active = RuneLite's own defaults).
 * <p>
 * Highlights are stored in the line the way RuneLite stores them ({@code <colHIGHLIGHT>} / {@code <colNORMAL>}) and get their colour
 * when the chatbox reads the line ({@link #colours}), so they follow the transparent / opaque chatbox.
 */
final class RspsChatNotifications {

    static final String PLUGIN = "chatnotification";
    private static final String HIGHLIGHT = "<colHIGHLIGHT>";
    private static final String NORMAL = "<colNORMAL>";
    /** 667 chat types of a trade request and a duel challenge (server ChatMessageType), and the OSRS broadcast type. */
    private static final int TRADE_REQ = 100;
    private static final int DUEL_REQ = 101;
    private static final int BROADCAST = 14;
    /** This server's broadcasts are game messages in the OSRS broadcast colour (DeadmanChestWorld.BROADCAST_COLOUR). */
    private static final String BROADCAST_COLOUR = "<col=a53fff>";

    private static final List<Pattern> highlightPatterns = new ArrayList<Pattern>();
    private static int textRevision = -1;
    private static String matcherName;
    private static Pattern usernameMatcher;

    private RspsChatNotifications() {
    }

    private static boolean bool(String key) {
        return RspsHudConfig.bool(PLUGIN + "." + key);
    }

    private static void updateHighlights() {
        if (textRevision == RspsHudConfig.textRevision) {
            return;
        }
        textRevision = RspsHudConfig.textRevision;
        highlightPatterns.clear();
        StringBuilder joined = new StringBuilder();
        for (String word : RspsChatFilter.csv(RspsHudConfig.text(PLUGIN + ".highlightWordsString"))) {
            joined.append(joined.length() == 0 ? "" : "|").append(quoteAndIgnoreColor(RspsChatFilter.escape(word)));
        }
        if (joined.length() > 0) {
            // \b alone does not match <word>: also white space, the start and the end (RuneLite).
            highlightPatterns.add(Pattern.compile("(?:\\b|(?<=\\s)|\\A)(?:" + joined + ")(?:\\b|(?=\\s)|\\z)", Pattern.CASE_INSENSITIVE));
        }
        for (String regex : RspsChatFilter.lines(RspsHudConfig.text(PLUGIN + ".highlightRegexString"))) {
            Pattern pattern = RspsChatFilter.compile(regex);
            if (pattern != null) {
                highlightPatterns.add(pattern);
            }
        }
    }

    /** onChatMessage (ChatHistory.add): notifies and returns the message with its highlights. */
    static String added(int type, String name, String channel, String message) {
        if (message == null || !RspsHudConfig.enabled(PLUGIN)) {
            return message;
        }
        updateHighlights();
        if (type == TRADE_REQ && message.contains("wishes to trade with you.")) {
            notify("notifyOnTrade", "", name + " " + message);
        } else if (type == DUEL_REQ && message.contains("wishes to duel with you")) {
            notify("notifyOnDuel", "", name + " " + message);
        } else if (type == BROADCAST || type == 0 && message.startsWith(BROADCAST_COLOUR)) {
            notify("notifyOnBroadcast", "", message);
        } else if (RspsChatFilter.isPrivate(type) && !RspsHudConfig.bool(RspsChatNotices.NOTIFY_PM_KEY)) { // that one notifies by itself
            notify("notifyOnPM", "", name + ": " + message);
        }
        boolean playerChat = RspsChatFilter.isPlayerChat(type);
        String own = RspsChatFilter.ownName();
        if (RspsChatFilter.isPrivateOut(type) || playerChat && !RspsChatFilter.isPrivate(type) && RspsChatFilter.sanitize(name).equalsIgnoreCase(own)) {
            return message; // your own line
        }

        String originalMessage = message;
        if (!own.isEmpty() && bool("highlightOwnName")) {
            if (!own.equals(matcherName)) {
                matcherName = own;
                StringBuilder pattern = new StringBuilder();
                for (String part : own.split(" ")) {
                    pattern.append(pattern.length() == 0 ? "" : "[  ]").append(part.isEmpty() ? "" : Pattern.quote(part));
                }
                usernameMatcher = Pattern.compile("\\b" + pattern + "\\b", Pattern.CASE_INSENSITIVE);
            }
            Matcher matcher = usernameMatcher.matcher(message);
            if (matcher.find()) {
                String original = message;
                StringBuffer out = new StringBuffer();
                do {
                    matcher.appendReplacement(out, Matcher.quoteReplacement(HIGHLIGHT + "<u>" + own + "</u>" + lastColour(original.substring(0, matcher.start()))));
                } while (matcher.find());
                message = matcher.appendTail(out).toString();
                if (playerChat) {
                    notify("notifyOnOwnName", channel, name + ": " + originalMessage);
                }
            }
        }

        boolean matches = false;
        for (Pattern pattern : highlightPatterns) {
            Matcher matcher = pattern.matcher(message);
            if (!matcher.find()) {
                continue;
            }
            String original = message;
            StringBuffer out = new StringBuffer();
            do {
                String value = matcher.group().replaceAll("(<col=[0-9a-f]+>|</col>)", "");
                matcher.appendReplacement(out, Matcher.quoteReplacement(HIGHLIGHT + value + lastColour(original.substring(0, matcher.end()))));
                matches = true;
            } while (matcher.find());
            message = matcher.appendTail(out).toString();
        }
        if (matches) {
            notify("notifyOnHighlight", channel, (name == null || name.isEmpty() ? "" : name + ": ") + originalMessage);
        }
        return message;
    }

    private static void notify(String setting, String sender, String text) {
        if (bool(setting)) {
            String from = sender == null || sender.isEmpty() ? "" : "[" + sender + "] ";
            RspsChatNotices.notifyUnfocused("78", from + RspsChatFilter.unescape(text));
        }
    }

    private static String quoteAndIgnoreColor(String word) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            sb.append(Pattern.quote(String.valueOf(word.charAt(i)))).append("(?:<col=[^>]*?>)?");
        }
        return sb.toString();
    }

    /** getLastColor: the colour to go back to after a highlight. */
    private static String lastColour(String text) {
        int open = text.lastIndexOf("<col=");
        if (text.lastIndexOf("</col>") > open || open == -1) {
            return NORMAL;
        }
        int close = text.indexOf('>', open);
        return close == -1 ? NORMAL : text.substring(open, close + 1);
    }

    /** ChatMessageManager: the line's highlight / normal tags in the colours of the chatbox drawn now. */
    static String colours(int type, String message) {
        if (message == null || !message.contains(HIGHLIGHT)) {
            return message;
        }
        return colours(type, message, RspsChatbox.windowModeFor(84, InterfaceManager.getWindowMode()) >= WindowMode.RESIZABLE);
    }

    static String colours(int type, String message, boolean transparent) {
        return message.replace(HIGHLIGHT, "<col=" + highlight(type, transparent) + ">").replace(NORMAL, normal(type, transparent));
    }

    /** ChatColorConfig's default highlight colours. */
    private static String highlight(int type, boolean transparent) {
        if (RspsChatFilter.isPrivate(type) || RspsChatFilter.isPrivateOut(type)) {
            return transparent ? "ffffff" : "002783";
        }
        if (RspsChatFilter.isPlayerChat(type)) {
            return transparent ? "ffffff" : "000000";
        }
        if (type >= 27 && type <= 29) {
            return transparent ? "00ff00" : "0000ff";
        }
        return "ef1020";
    }

    /** The colour script 84 writes in front of this type's message; the other types use the line's own colour. */
    private static String normal(int type, boolean transparent) {
        if (RspsChatFilter.isPublic(type)) {
            return transparent ? "<col=7fa9ff>" : "<col=0000ff>";
        }
        if (RspsChatFilter.isPrivate(type) || RspsChatFilter.isPrivateOut(type) || type == 5) {
            return transparent ? "<col=ff5256>" : "<col=800000>";
        }
        if (type == TRADE_REQ) {
            return transparent ? "<col=ff78d9>" : "<col=800080>";
        }
        if (type == DUEL_REQ || type >= 105 && type <= 107 || type == 117 || type == 118) {
            return "<col=7e3200>";
        }
        return "</col>";
    }
}
