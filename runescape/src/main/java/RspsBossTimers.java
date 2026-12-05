import java.util.ArrayList;
import java.util.List;

/**
 * RUNELITE-PLUGINS-12/07: RuneLite Boss Timers (net.runelite.client.plugins.bosstimer, BSD-2). A RespawnTimer infobox per boss:
 * the pet item as image, the time left as the Timer text (m:ss, white, red in the last 10 %), the npc name as tooltip; a new
 * kill of the same boss replaces its timer (clearTimer), plugin off removes them all (shutDown).
 * <p>
 * The server sends {@code bosst|<petItem>|<ticks>|<name>} when the boss starts waiting its respawn (server BossTimers), with
 * this server's own respawn delay, so nothing here guesses OSRS respawn times.
 */
final class RspsBossTimers {

    static final String PLUGIN = "bosstimers";

    private static final int WHITE = 0xFFFFFFFF;
    private static final int RED = 0xFFFF0000;

    private static final class Timer {
        final String name;
        final int item;
        final long end;
        final long total;

        Timer(String name, int item, long end, long total) {
            this.name = name;
            this.item = item;
            this.end = end;
            this.total = total;
        }
    }

    private static final List<Timer> timers = new ArrayList<Timer>();

    private RspsBossTimers() {
    }

    /** {@code <petItem>|<ticks>|<name>}. */
    static synchronized void handle(String rest) {
        String[] parts = rest.split("\\|", 3);
        if (parts.length < 3) {
            return;
        }
        int item;
        int ticks;
        try {
            item = Integer.parseInt(parts[0]);
            ticks = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return;
        }
        String name = parts[2];
        clear(name);
        if (ticks > 0) {
            long now = RspsHud.now();
            long end = RspsHud.endTime(ticks);
            timers.add(new Timer(name, item, end, Math.max(1L, end - now)));
        }
    }

    private static void clear(String name) {
        for (int i = timers.size() - 1; i >= 0; i--) {
            if (timers.get(i).name.equalsIgnoreCase(name)) {
                timers.remove(i);
            }
        }
    }

    static synchronized void reset() {
        timers.clear();
    }

    /** Tests: the running timers. */
    static synchronized int count() {
        return timers.size();
    }

    /** Infoboxes of this frame; an ended timer goes away (Timer.cull). */
    static synchronized void addInfoboxes() {
        long now = RspsHud.now();
        for (int i = timers.size() - 1; i >= 0; i--) {
            if (timers.get(i).end <= now) {
                timers.remove(i);
            }
        }
        if (!RspsHudConfig.enabled(PLUGIN)) {
            timers.clear();
            return;
        }
        for (Timer t : timers) {
            long left = t.end - now;
            int colour = left < t.total / 10L ? RED : WHITE;
            int sprite = t.item >= 0 ? RspsSprites.item(t.item) : -1;
            RspsInfoBoxes.add(sprite, RspsHud.countdown(t.end), colour, t.name);
        }
    }
}
