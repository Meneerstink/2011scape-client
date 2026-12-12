import com.jagex.core.constants.ChatLineType;
import rs2.client.clan.channel.ClanChannel;
import rs2.client.clan.channel.ClanChannelUser;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * RUNELITE-GELIJK-1212/14: RuneLite's Chat Filter (net.runelite.client.plugins.chatfilter 1.13.10, enabledByDefault = false):
 * "Censor user configurable words or patterns from chat", collapse duplicate game / player chat, the repeat filter.
 * <p>
 * RuneLite changes a line when the chatbox script asks for it (chatFilterCheck): replace its text or leave it out. The 667 scripts
 * (84 chatbox, 89 split private chat, 90 / 193 tab filters) read the lines by index, so here they get a view of the chat history
 * without the blocked lines ({@link #line}) and with the changed text ({@link #text}); the history itself is never touched, so
 * switching the plugin off brings everything back.
 */
final class RspsChatFilter {

    static final String PLUGIN = "chatfilter";
    static final String CENSOR_MESSAGE = "Hey, everyone, I just tried to say something very silly!";
    private static final int MAX_ENTRIES = 100;

    private static final class Duplicate {
        int messageId;
        int count;
    }

    private static List<Pattern> filteredPatterns = Collections.emptyList();
    private static List<Pattern> filteredNamePatterns = Collections.emptyList();
    private static final Map<String, Duplicate> duplicateChatCache = new LinkedHashMap<String, Duplicate>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Duplicate> eldest) {
            return size() > MAX_ENTRIES;
        }
    };
    /** Line uid -> its censored text (null = removed), so a regex runs once per line (RuneLite FilterCacheMap). */
    private static final Map<Integer, String> filterCache = new LinkedHashMap<Integer, String>();

    private static final ChatLine[] view = new ChatLine[MAX_ENTRIES];
    private static final String[] viewText = new String[MAX_ENTRIES];
    private static boolean viewBuilt;
    private static int viewVersion;
    private static int viewFriends;
    private static int viewFriendChat;
    private static int configRevision = -1;
    private static int textRevision = -1;
    private static boolean wasOn;

    private RspsChatFilter() {
    }

    static boolean on() {
        return RspsHudConfig.enabled(PLUGIN);
    }

    /** The chat scripts' line [index]: the history's own line, or the next one the filter lets through. */
    static ChatLine line(int index) {
        if (index < 0 || index >= MAX_ENTRIES || !on()) {
            return ChatHistory.getLine(index);
        }
        refresh();
        return view[index];
    }

    /** CHAT_GETHISTORY message text of line [index]. */
    static String text(int index) {
        if (index < 0 || index >= MAX_ENTRIES || !on()) {
            ChatLine line = ChatHistory.getLine(index);
            return line == null ? null : line.message;
        }
        refresh();
        return viewText[index];
    }

    private static boolean configChanged() {
        return configRevision != RspsHudConfig.revision || textRevision != RspsHudConfig.textRevision;
    }

    private static void refresh() {
        if (configChanged()) {
            configRevision = RspsHudConfig.revision;
            textRevision = RspsHudConfig.textRevision;
            updateFilteredPatterns();
            viewBuilt = false;
        }
        // The friends / friends chat lists decide who may be filtered, so a change there rebuilds the view as well.
        if (viewBuilt && viewVersion == ChatHistory.version && viewFriends == FriendsList.lastTransmit && viewFriendChat == Static352.lastClanTransmit) {
            return;
        }
        viewBuilt = true;
        viewVersion = ChatHistory.version;
        viewFriends = FriendsList.lastTransmit;
        viewFriendChat = Static352.lastClanTransmit;
        Arrays.fill(view, null);
        Arrays.fill(viewText, null);
        int out = 0;
        for (int i = 0; i < MAX_ENTRIES; i++) {
            ChatLine line = ChatHistory.getLine(i);
            if (line == null) {
                continue;
            }
            String shown = check(line);
            if (shown != null) {
                view[out] = line;
                viewText[out++] = shown;
            }
        }
    }

    /** Every game tick: a changed setting redraws the chat at once (client.refreshChat). */
    static void tick() {
        boolean on = on();
        if (on != wasOn) {
            wasOn = on;
            configRevision = -1;
            if (!on) {
                duplicateChatCache.clear();
                filterCache.clear();
            }
            ChatHistory.refresh();
        } else if (on && configChanged()) {
            ChatHistory.refresh();
            refresh();
        }
    }

    // 667 chat line types (script 84 / 193) as RuneLite's ChatMessageType groups.

    static boolean isPublic(int type) {
        return type == ChatLineType.PUBLIC || type == ChatLineType.PUBLIC_RANK || type == ChatLineType.QUICKCHAT_PUBLIC;
    }

    static boolean isPrivate(int type) {
        return type == ChatLineType.PRIVATE || type == ChatLineType.PRIVATE_RANK || type == ChatLineType.QUICKCHAT_PRIVATE;
    }

    static boolean isPrivateOut(int type) {
        return type == ChatLineType.PRIVATE_ECHO || type == ChatLineType.QUICKCHAT_PRIVATE_ECHO;
    }

    static boolean isFriendsChat(int type) {
        return type == ChatLineType.FRIENDCHANNEL || type == ChatLineType.QUICKCHAT_FRIENDCHAT;
    }

    static boolean isClanChat(int type) {
        return type == ChatLineType.CLANCHANNEL_AFFINED || type == ChatLineType.QUICKCHAT_CLANCHANNEL_AFFINED
            || type == ChatLineType.CLANCHANNEL_UNAFFINED || type == ChatLineType.QUICKCHAT_CLANCHANNEL_UNAFFINED
            || type == ChatLineType.PLAYER_GROUP || type == ChatLineType.QUICKCHAT_PLAYER_GROUP;
    }

    static boolean isPlayerChat(int type) {
        return isPublic(type) || isPrivate(type) || isFriendsChat(type) || isClanChat(type);
    }

    /** GAMEMESSAGE, ENGINE (4), the three examines (27-29) and the filterable game messages (105 / 109). */
    private static boolean isCollapsibleGame(int type) {
        return type == 0 || type == 4 || type >= 27 && type <= 29 || type == 105 || type == 109;
    }

    /** The above plus the friends chat (11) and clan (43, 46) notices. */
    private static boolean isGameChat(int type) {
        return isCollapsibleGame(type) || type == 11 || type == 43 || type == 46;
    }

    /** chatFilterCheck: the text to show for [line], or null when it is blocked. */
    static String check(ChatLine line) {
        String message = line.message == null ? "" : line.message;
        boolean player = isPlayerChat(line.type);
        if (player ? canFilterPlayer(sanitize(line.name)) : isGameChat(line.type) && RspsHudConfig.bool(PLUGIN + ".filterGameChat")) {
            message = cached(line, player ? line.name : null, message);
            if (message == null) {
                return null;
            }
        }
        boolean collapse = isPublic(line.type) ? RspsHudConfig.bool(PLUGIN + ".collapsePlayerChat")
            : isCollapsibleGame(line.type) && RspsHudConfig.bool(PLUGIN + ".collapseGameChat");
        if (collapse) {
            Duplicate duplicate = duplicateChatCache.get(line.name + ":" + message);
            // messageId -1 = a replayed message (Chat History): shown uncollapsed, like RuneLite.
            if (duplicate != null && duplicate.messageId != -1) {
                int max = RspsHudConfig.integer(PLUGIN + ".maxRepeatedPublicChats");
                if (duplicate.messageId != line.uid || isPublic(line.type) && max > 0 && duplicate.count > max) {
                    return null;
                }
                if (duplicate.count > 1) {
                    return message + " (" + duplicate.count + ")";
                }
            }
        }
        return message;
    }

    private static String cached(ChatLine line, String username, String message) {
        if (filterCache.containsKey(line.uid)) {
            return filterCache.get(line.uid);
        }
        if (filterCache.size() > 4 * MAX_ENTRIES) {
            filterCache.clear();
        }
        String censored = censorMessage(username, message);
        filterCache.put(line.uid, censored);
        return censored;
    }

    /** onChatMessage (ChatHistory.add): count the duplicates. */
    static void added(ChatLine line) {
        if (!on() || !isPublic(line.type) && !isCollapsibleGame(line.type)) {
            return;
        }
        String key = line.name + ":" + (line.message == null ? "" : line.message);
        Duplicate duplicate = duplicateChatCache.remove(key); // remove and re-insert = the end of the list
        if (duplicate == null) {
            duplicate = new Duplicate();
        }
        duplicate.count++;
        duplicate.messageId = line.uid;
        duplicateChatCache.put(key, duplicate);
    }

    /** Login drops every line (Static102): the counted lines are gone. */
    static void login() {
        for (Duplicate duplicate : duplicateChatCache.values()) {
            duplicate.messageId = -1;
        }
        filterCache.clear();
    }

    /** onOverheadTextChanged: the text above a player's head. */
    static String overhead(PlayerEntity player, String text) {
        if (!on() || player == null || player.displayName == null || text == null || !canFilterPlayer(sanitize(player.displayName))) {
            return text;
        }
        refresh();
        String message = censorMessage(player.displayName, text);
        return message == null ? " " : message;
    }

    static boolean canFilterPlayer(String name) {
        if (name.equalsIgnoreCase(ownName())) {
            return false;
        }
        return (RspsHudConfig.bool(PLUGIN + ".filterFriends") || !isFriend(name))
            && (RspsHudConfig.bool(PLUGIN + ".filterClan") || !isFriendsChatMember(name))
            && (RspsHudConfig.bool(PLUGIN + ".filterClanChat") || !isClanMember(name));
    }

    static String ownName() {
        PlayerEntity self = PlayerEntity.self;
        return self == null || self.displayName == null ? "" : sanitize(self.displayName);
    }

    private static boolean isFriend(String name) {
        for (int i = 0; i < FriendsList.count; i++) {
            if (name.equalsIgnoreCase(sanitize(FriendsList.names[i]))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFriendsChatMember(String name) {
        if (FriendChat.users == null) {
            return false;
        }
        for (int i = 0; i < FriendChat.count; i++) {
            FriendChatUser user = FriendChat.users[i];
            if (user != null && name.equalsIgnoreCase(sanitize(user.name))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isClanMember(String name) {
        return inChannel(ClanChannel.affined, name) || inChannel(ClanChannel.listened, name);
    }

    private static boolean inChannel(ClanChannel channel, String name) {
        if (channel == null || channel.users == null) {
            return false;
        }
        for (ClanChannelUser user : channel.users) {
            if (user != null && name.equalsIgnoreCase(sanitize(user.displayName))) {
                return true;
            }
        }
        return false;
    }

    /** ChatFilterPlugin.censorMessage; null = REMOVE_MESSAGE. */
    static String censorMessage(String username, String message) {
        String type = RspsHudConfig.get(PLUGIN + ".filterType");
        if (username != null && isNameFiltered(username)) {
            if (type.equals("REMOVE_MESSAGE")) {
                return null;
            }
            return type.equals("CENSOR_MESSAGE") ? CENSOR_MESSAGE : stars(unescape(message).length());
        }
        String stripped = printable(unescape(message));
        String accents = stripAccents(stripped);
        if (accents.length() != stripped.length()) {
            accents = stripped;
        }
        boolean filtered = false;
        for (Pattern pattern : filteredPatterns) {
            Matcher m = pattern.matcher(accents);
            StringBuilder sb = new StringBuilder();
            int idx = 0;
            while (m.find()) {
                if (type.equals("REMOVE_MESSAGE")) {
                    return null;
                }
                if (type.equals("CENSOR_MESSAGE")) {
                    return CENSOR_MESSAGE;
                }
                sb.append(stripped, idx, m.start()).append(stars(m.end() - m.start()));
                idx = m.end();
                filtered = true;
            }
            stripped = sb.append(stripped.substring(idx)).toString();
        }
        return filtered ? escape(stripped) : message;
    }

    static boolean isNameFiltered(String playerName) {
        String name = sanitize(playerName).toLowerCase(); // Text.standardize
        for (Pattern pattern : filteredNamePatterns) {
            if (pattern.matcher(name).find()) {
                return true;
            }
        }
        return false;
    }

    static void updateFilteredPatterns() {
        List<Pattern> patterns = new ArrayList<Pattern>();
        List<Pattern> names = new ArrayList<Pattern>();
        for (String word : csv(RspsHudConfig.text(PLUGIN + ".filteredWords"))) {
            patterns.add(Pattern.compile(Pattern.quote(stripAccents(word)), Pattern.CASE_INSENSITIVE));
        }
        for (String regex : lines(RspsHudConfig.text(PLUGIN + ".filteredRegex"))) {
            Pattern pattern = compile(stripAccents(regex));
            if (pattern != null) {
                patterns.add(pattern);
            }
        }
        for (String regex : lines(RspsHudConfig.text(PLUGIN + ".filteredNames"))) {
            Pattern pattern = compile(stripAccents(regex));
            if (pattern != null) {
                names.add(pattern);
            }
        }
        filteredPatterns = patterns;
        filteredNamePatterns = names;
        filterCache.clear();
    }

    // RuneLite Text helpers, shared with Chat History and Chat Notifications.

    static Pattern compile(String regex) {
        try {
            return Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        } catch (PatternSyntaxException wrong) {
            return null;
        }
    }

    static List<String> csv(String text) {
        return split(text, ",");
    }

    static List<String> lines(String text) {
        return split(text, "\n");
    }

    private static List<String> split(String text, String separator) {
        List<String> out = new ArrayList<String>();
        for (String part : text.split(separator)) {
            if (!part.trim().isEmpty()) {
                out.add(part.trim());
            }
        }
        return out;
    }

    static String stripAccents(String input) {
        if (!RspsHudConfig.bool(PLUGIN + ".stripAccents")) {
            return input;
        }
        return Normalizer.normalize(input, Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    private static String stars(int count) {
        char[] out = new char[count];
        Arrays.fill(out, '*');
        return new String(out);
    }

    /** Text.sanitize: no icon / colour tags, a normal space. */
    static String sanitize(String name) {
        return removeTags(name).replace(' ', ' ').replace('_', ' ').trim();
    }

    static String removeTags(String text) {
        return text == null ? "" : text.replaceAll("<[^>]*>", "");
    }

    /** Text.unescapeJagex: lt / gt / br become characters, every other tag goes. */
    static String unescape(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int close = c == '<' ? text.indexOf('>', i) : -1;
            if (close == -1) {
                sb.append(c);
                continue;
            }
            String tag = text.substring(i + 1, close);
            if (tag.equals("lt")) {
                sb.append('<');
            } else if (tag.equals("gt")) {
                sb.append('>');
            } else if (tag.equals("br")) {
                sb.append('\n');
            }
            i = close;
        }
        return sb.toString();
    }

    static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') {
                sb.append("<lt>");
            } else if (c == '>') {
                sb.append("<gt>");
            } else if (c == '\n') {
                sb.append("<br>");
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String printable(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 32 && c != 127) {
                sb.append(c == ' ' ? ' ' : c);
            }
        }
        return sb.toString();
    }
}
