import java.util.Arrays;

/**
 * SPELER-20261211-2: the sort buttons of the OSRS friends list (clientscripts 125 / 1669 / 1670, cache 2686): which mode a click
 * gives, and the order of each mode.
 */
public final class FriendSortRegressionTest {

    private static final int NAME = 0;
    private static final int CHANGE = 1;
    private static final int WORLD = 2;
    private static final int LEGACY = 3;
    private static final int OWN = 345;

    public static void main(String[] args) {
        // never set (-1) and the old divider positions the varc may still hold (74 from the cache, 60 sent by the server) mean legacy
        for (int old : new int[]{-1, -1 & ~RspsFriendSort.MARKER, 0, 60, 74}) {
            require(RspsFriendSort.friendMode(old) == 0 && RspsFriendSort.ignoreMode(old) == 0, "old divider value " + old + " = legacy");
            require(RspsFriendSort.state(old, LEGACY) == 1, "legacy button active for " + old);
        }

        int state = RspsFriendSort.click(60, NAME);
        require(RspsFriendSort.friendMode(state) == 2 && RspsFriendSort.state(state, NAME) == 1, "first click on name = a..z");
        state = RspsFriendSort.click(state, NAME);
        require(RspsFriendSort.friendMode(state) == 3 && RspsFriendSort.state(state, NAME) == 2, "second click on name = z..a");
        require(RspsFriendSort.state(state, WORLD) == 0 && RspsFriendSort.state(state, LEGACY) == 0, "the other buttons are not active");
        state = RspsFriendSort.click(state, WORLD);
        require(RspsFriendSort.friendMode(state) == 4 && RspsFriendSort.previousMode(state) == 3, "world keeps name z..a inside a world");
        state = RspsFriendSort.click(state, WORLD);
        require(RspsFriendSort.friendMode(state) == 5 && RspsFriendSort.previousMode(state) == 3, "turning world round keeps it too");
        require(RspsFriendSort.friendMode(RspsFriendSort.click(state, CHANGE)) == 9, "last world change starts with the newest");

        int ignore = RspsFriendSort.click(state, RspsFriendSort.IGNORE);
        require(RspsFriendSort.ignoreMode(ignore) == 2 && RspsFriendSort.friendMode(ignore) == 5, "the ignore list has its own mode");

        // name, world, referred, added, changed
        RspsFriendSort.Entry[] list = {
            entry(0, "zoe", 0, 1, 9),
            entry(1, "Bob", OWN, 2, 4),
            entry(2, "adam", 301, 3, 7),
            entry(3, "Carl", OWN, 4, 5),
            entry(4, "eve", 0, 5, 1),
        };
        check(list, 0, 0, "Bob Carl adam zoe eve");
        check(list, 1, 0, "eve zoe adam Carl Bob");
        check(list, 2, 0, "adam Bob Carl eve zoe");
        check(list, 3, 0, "Carl Bob adam zoe eve");
        check(list, 8, 0, "Bob Carl adam eve zoe");
        check(list, 9, 0, "adam Carl Bob zoe eve");
        check(list, 4, 3, "Carl Bob adam zoe eve");
        check(list, 4, 2, "Bob Carl adam eve zoe");
        System.out.println("FriendSortRegressionTest OK");
    }

    private static RspsFriendSort.Entry entry(int index, String name, int world, int added, int changed) {
        return new RspsFriendSort.Entry(index, name, world, false, added, changed);
    }

    private static void check(RspsFriendSort.Entry[] list, int mode, int previous, String expected) {
        RspsFriendSort.Entry[] sorted = list.clone();
        Arrays.sort(sorted, RspsFriendSort.comparator(mode, previous, OWN));
        StringBuilder names = new StringBuilder();
        for (RspsFriendSort.Entry entry : sorted) {
            names.append(names.length() == 0 ? "" : " ").append(entry.name);
        }
        require(expected.equals(names.toString()), "mode " + mode + ": " + names + ", expected " + expected);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
