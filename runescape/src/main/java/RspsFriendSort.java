import com.jagex.core.stringtools.general.NameTools;
import com.jagex.game.DelayedStateChange;
import com.jagex.core.io.ConnectionInfo;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * SPELER-20261211-2: the sort buttons above the OSRS friends list (429) and ignore list (432). OSRS keeps the chosen mode in varc 183
 * (friends), the mode before it in varc 205 and the ignore mode in varc 184 (clientscripts 125 / 129 / 1669 / 1670, cache 2686):
 * <pre>
 * 0 / 1 legacy, 2 / 3 name, 8 / 9 last world change, 4 / 5 world (own world first, then the mode before it inside a world)
 * </pre>
 * Every mode but legacy puts online friends first. Here the three live together in the permanent varc 1036: it held the position of
 * the 667 name / world divider, which the OSRS list does not have. A value without {@link #MARKER} is such an old position = legacy.
 * <p>
 * The lists themselves are reordered, so every clientscript that reads them by index sees the same order.
 */
final class RspsFriendSort {

    static final int VARC = 1036;
    static final int MARKER = 0x1000000;

    /** Clientscript opcodes of the two lists: column -> 0 not active / 1 first mode / 2 second mode, and the click on a column. */
    static final int OP_STATE = 3650;
    static final int OP_CLICK = 3651;

    /** Columns of the ignore list start here. */
    static final int IGNORE = 4;

    /** Per column: first mode, second mode, mode of the first click (OSRS script 1669's three arguments). */
    static final int[][] COLUMNS = {
        {2, 3, 2}, // Sort by name
        {8, 9, 9}, // Sort by last world change
        {4, 5, 4}, // Sort by world
        {0, 1, 0}, // Legacy sort
        {2, 3, 2}, // ignore list: Sort by name
        {0, 1, 0}, // ignore list: Legacy sort
    };

    /** One friend for the comparison; [index] is the place in the client's arrays. */
    static final class Entry {
        final int index;
        final String name;
        final int world;
        final boolean referred;
        final int added;
        final int changed;

        Entry(int index, String name, int world, boolean referred, int added, int changed) {
            this.index = index;
            this.name = name == null ? "" : name;
            this.world = world;
            this.referred = referred;
            this.added = added;
            this.changed = changed;
        }
    }

    /** Name -> {order in which it came in, order of its last world change}. */
    private static final Map<String, int[]> friendOrder = new HashMap<String, int[]>();
    private static final Map<String, Integer> ignoreOrder = new HashMap<String, Integer>();
    private static int sequence;

    private RspsFriendSort() {
    }

    /** A chosen order, not an old divider position and not the -1 of a varc that was never set (a new player). */
    private static boolean chosen(int state) {
        return state >>> 24 == MARKER >>> 24;
    }

    static int friendMode(int state) {
        return !chosen(state) ? 0 : state & 0xF;
    }

    static int previousMode(int state) {
        return !chosen(state) ? 0 : state >> 4 & 0xF;
    }

    static int ignoreMode(int state) {
        return !chosen(state) ? 0 : state >> 8 & 0xF;
    }

    static int state(int state, int column) {
        int mode = column >= IGNORE ? ignoreMode(state) : friendMode(state);
        return mode == COLUMNS[column][0] ? 1 : mode == COLUMNS[column][1] ? 2 : 0;
    }

    /** The state after a click on [column]. */
    static int click(int state, int column) {
        int[] modes = COLUMNS[column];
        int active = state(state, column);
        int next = active == 1 ? modes[1] : active == 2 ? modes[0] : modes[2];
        int friends = friendMode(state);
        int previous = previousMode(state);
        int ignores = ignoreMode(state);
        if (column >= IGNORE) {
            ignores = next;
        } else {
            if (active == 0) {
                previous = friends; // turning the same column round keeps the mode before it
            }
            friends = next;
        }
        return MARKER | friends | previous << 4 | ignores << 8;
    }

    static Comparator<Entry> comparator(final int mode, final int previous, final int ownWorld) {
        return new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (mode <= 1) {
                    int legacy = legacy(a, b, ownWorld);
                    return mode == 0 ? legacy : -legacy;
                }
                int order = Boolean.compare(b.world != 0, a.world != 0);
                if (order == 0 && (mode == 4 || mode == 5)) {
                    order = Boolean.compare(b.world == ownWorld, a.world == ownWorld);
                    if (order == 0) {
                        order = mode == 4 ? Integer.compare(a.world, b.world) : Integer.compare(b.world, a.world);
                    }
                    if (order == 0) {
                        order = single(a, b, previous == 3 || previous == 8 || previous == 9 ? previous : 2);
                    }
                } else if (order == 0) {
                    order = single(a, b, mode);
                }
                return order != 0 ? order : Integer.compare(a.added, b.added);
            }
        };
    }

    private static int single(Entry a, Entry b, int mode) {
        switch (mode) {
            case 3:
                return b.name.compareToIgnoreCase(a.name);
            case 8:
                return Integer.compare(a.changed, b.changed);
            case 9:
                return Integer.compare(b.changed, a.changed);
            default:
                return a.name.compareToIgnoreCase(b.name);
        }
    }

    /** The order the 667 client keeps itself: own world, online, referred friends, then as they came in. */
    private static int legacy(Entry a, Entry b, int ownWorld) {
        int order = Boolean.compare(b.world == ownWorld, a.world == ownWorld);
        if (order == 0) {
            order = Boolean.compare(b.world != 0, a.world != 0);
        }
        if (order == 0) {
            order = Boolean.compare(b.referred, a.referred);
        }
        return order != 0 ? order : Integer.compare(a.added, b.added);
    }

    private static String key(String name) {
        String key = name == null ? null : NameTools.format(name);
        return key == null ? "" : key;
    }

    /** A friend was added to the list ([FriendsList.count] already counts it). */
    static void friendAdded(String name) {
        if (FriendsList.count <= 1) {
            friendOrder.clear();
        }
        sequence++;
        friendOrder.put(key(name), new int[]{sequence, sequence});
    }

    static void friendChangedWorld(String name) {
        int[] order = friendOrder.get(key(name));
        if (order != null) {
            order[1] = ++sequence;
        }
    }

    static int state(int column) {
        return column < 0 || column >= COLUMNS.length ? 0 : state(Static511.varcs[VARC], column);
    }

    static void click(int column) {
        if (column < 0 || column >= COLUMNS.length) {
            return;
        }
        Static511.varcs[VARC] = click(Static511.varcs[VARC], column);
        DelayedStateChange.resetVarc(VARC);
        Static624.varcSaveRecommended |= Static118.permVarcs[VARC];
        if (column >= IGNORE) {
            sortIgnores();
        } else {
            sortFriends();
        }
    }

    static void sortFriends() {
        int count = FriendsList.count;
        Entry[] entries = new Entry[count];
        for (int i = 0; i < count; i++) {
            int[] order = friendOrder.get(key(FriendsList.names[i]));
            entries[i] = new Entry(i, FriendsList.names[i], FriendsList.worlds[i], FriendsList.referredFlags[i],
                order == null ? 0 : order[0], order == null ? 0 : order[1]);
        }
        int state = Static511.varcs[VARC];
        Arrays.sort(entries, comparator(friendMode(state), previousMode(state), ConnectionInfo.login.world));
        String[] names = FriendsList.names.clone();
        String[] formerNames = FriendsList.formerNames.clone();
        String[] worldNames = FriendsList.worldNames.clone();
        int[] worlds = FriendsList.worlds.clone();
        int[] ranks = FriendsList.ranks.clone();
        boolean[] sameGame = FriendsList.sameGameFlags.clone();
        boolean[] referred = FriendsList.referredFlags.clone();
        for (int i = 0; i < count; i++) {
            int from = entries[i].index;
            FriendsList.names[i] = names[from];
            FriendsList.formerNames[i] = formerNames[from];
            FriendsList.worldNames[i] = worldNames[from];
            FriendsList.worlds[i] = worlds[from];
            FriendsList.ranks[i] = ranks[from];
            FriendsList.sameGameFlags[i] = sameGame[from];
            FriendsList.referredFlags[i] = referred[from];
        }
    }

    static void sortIgnores() {
        int count = IgnoreList.count;
        Entry[] entries = new Entry[count];
        for (int i = 0; i < count; i++) {
            String key = key(IgnoreList.names[i]);
            Integer order = ignoreOrder.get(key);
            if (order == null) {
                order = ++sequence;
                ignoreOrder.put(key, order);
            }
            entries[i] = new Entry(i, IgnoreList.names[i], 0, false, order, order);
        }
        Arrays.sort(entries, comparator(ignoreMode(Static511.varcs[VARC]), 0, -1));
        String[] names = IgnoreList.names.clone();
        String[] namesUnfiltered = IgnoreList.namesUnfiltered.clone();
        String[] formerNames = IgnoreList.formerNames.clone();
        String[] formerNamesUnfiltered = IgnoreList.formerNamesUnfiltered.clone();
        boolean[] temporary = IgnoreList.temporary.clone();
        for (int i = 0; i < count; i++) {
            int from = entries[i].index;
            IgnoreList.names[i] = names[from];
            IgnoreList.namesUnfiltered[i] = namesUnfiltered[from];
            IgnoreList.formerNames[i] = formerNames[from];
            IgnoreList.formerNamesUnfiltered[i] = formerNamesUnfiltered[from];
            IgnoreList.temporary[i] = temporary[from];
        }
    }
}
