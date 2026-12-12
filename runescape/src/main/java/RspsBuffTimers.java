import java.util.HashMap;
import java.util.Map;

/**
 * RUNELITE-GELIJK-1212/13: the rest of RuneLite's Timers & Buffs (1.13.10, plugins/timersandbuffs: GameTimer, GameCounter, TimerTimer,
 * ElapsedTimer) as infoboxes: potions, raid supplies, spells, the Dragonfire shield, the Fight Caves clock and the burn damage still to
 * come. The server names the active ones with its own remaining ticks ({@code buf|key:ticks;...}, server BuffTimers.Buff); this class
 * has each one's icon, RuneLite's description (the tooltip) and the setting that shows it. Home and minigame teleport come with the
 * {@code tmr} payload ({@link RspsHudTimers}).
 *
 * Countdowns are m:ss, white, bright red in the last 10 % of their duration; a higher value than the running one starts the duration
 * anew (TimersAndBuffsPlugin.updateVarTimer). The Fight Caves clock counts up (ElapsedTimer), a counter is its number (BuffCounter).
 */
final class RspsBuffTimers {

    private static final int WHITE = 0xFFFFFFFF;

    private static final int COUNTDOWN = 0;
    private static final int ELAPSED = 1;
    private static final int COUNTER = 2;

    private static final class Buff {
        final String key;
        final String setting;
        final int icon;
        final String description;
        final int mode;

        long end = -1L;
        long total = 1L;
        int value;

        Buff(String key, String setting, int icon, String description, int mode) {
            this.key = key;
            this.setting = "timers." + setting;
            this.icon = icon;
            this.description = description;
            this.mode = mode;
        }
    }

    private static Buff item(String key, String setting, int item, String description) {
        return new Buff(key, setting, RspsSprites.item(item), description, COUNTDOWN);
    }

    private static Buff sprite(String key, String setting, int sprite, String description) {
        return new Buff(key, setting, sprite, description, COUNTDOWN);
    }

    /** RuneLite's GameTimer order. The items are this server's ids of the same OSRS items (cfg/toa/ids.tsv, cfg/cox/ids.tsv, Items). */
    private static final Buff[] BUFFS = {
        item("sta", "showStamina", 23271, "Stamina"),
        item("af", "showAntiFire", 2452, "Antifire"),
        sprite("imb", "showMagicImbue", RspsSprites.MAGIC_IMBUE, "Magic imbue"),
        item("saf", "showAntiFire", 15304, "Super antifire"),
        item("heart", "showImbuedHeart", 25477, "Imbued/Saturated heart"),
        item("ovl", "showOverload", 24906, "Overload"),
        item("enh", "showPrayerEnhance", 24874, "Prayer enhance"),
        sprite("gwd", "showGodWarsAltar", 201, "God wars altar"),
        sprite("chg", "showCharge", RspsSprites.CHARGE, "Charge"),
        item("sotd", "showStaffOfTheDead", 22759, "Staff of the Dead"),
        item("dfs", "showDfsSpecial", 11283, "Dragonfire Shield Special"),
        sprite("pick", "showPickpocketStun", 206, "Stunned"),
        item("salt", "showOverload", 24705, "Smelling salts"),
        item("men", "showMenaphiteRemedy", 23332, "Menaphite remedy"),
        item("adr", "showLiquidAdrenaline", 24701, "Liquid adrenaline"),
        item("silk", "showSilkDressing", 24685, "Silk dressing"),
        item("scar", "showBlessedCrystalScarab", 24697, "Blessed crystal scarab"),
        sprite("swap", "showSpellbookSwap", RspsSprites.SPELLBOOK_SWAP, "Spellbook Reset"),
        item("goad", "showGoading", 23356, "Goading potion"),
        item("preg", "showPrayerRegeneration", 23340, "Prayer regeneration"),
        item("surge", "showSurgePotion", 23348, "Surge potion"),
        new Buff("tzh", "showTzhaarTimers", RspsSprites.item(6570), "Elapsed time: ", ELAPSED),
        new Buff("burn", "showBurnDamageAccumulated", RspsSprites.OSRS_BURN_SPLAT, "Burn damage accumulated", COUNTER),
    };

    private static final Map<String, Buff> BY_KEY = new HashMap<String, Buff>();

    static {
        for (Buff buff : BUFFS) {
            BY_KEY.put(buff.key, buff);
        }
    }

    private RspsBuffTimers() {
    }

    /** {@code key:value;...}: every active buff of this moment; one that is not named is over. An unknown key (newer server) is skipped. */
    static void update(String rest) {
        long now = RspsHud.now();
        Map<String, Integer> values = new HashMap<String, Integer>();
        for (String part : rest.split(";")) {
            int colon = part.indexOf(':');
            if (colon > 0) {
                values.put(part.substring(0, colon), Integer.parseInt(part.substring(colon + 1)));
            }
        }
        for (Buff buff : BUFFS) {
            Integer sent = values.get(buff.key);
            int value = sent == null ? 0 : sent;
            if (buff.mode == COUNTDOWN) {
                long end = RspsHud.endTime(value);
                if (end > 0L && (buff.end <= now || end > buff.end + 1_000L)) {
                    buff.total = Math.max(1L, end - now);
                }
                buff.end = end;
            } else if (buff.mode == ELAPSED) {
                // The moment the clock started.
                buff.end = value <= 0 ? -1L : now - value * RspsHud.TICK_MS;
            }
            buff.value = value;
        }
    }

    static void reset() {
        for (Buff buff : BUFFS) {
            buff.end = -1L;
            buff.total = 1L;
            buff.value = 0;
        }
    }

    /** ElapsedTimer: "mm:ss" (minutes run on past the hour) in the box, "HH:mm:ss" in the tooltip. */
    static String elapsed(long millis, boolean hours) {
        long seconds = Math.max(0L, millis) / 1_000L;
        return hours ? String.format("%02d:%02d:%02d", seconds / 3_600L, seconds / 60L % 60L, seconds % 60L)
            : String.format("%02d:%02d", seconds / 60L, seconds % 60L);
    }

    static void addInfoboxes() {
        long now = RspsHud.now();
        for (Buff buff : BUFFS) {
            if (buff.value <= 0 || !RspsHudConfig.bool(buff.setting)) {
                continue;
            }
            if (buff.mode == COUNTER) {
                RspsInfoBoxes.add(buff.icon, Integer.toString(buff.value), WHITE, buff.description);
            } else if (buff.mode == ELAPSED) {
                long millis = now - buff.end;
                RspsInfoBoxes.add(buff.icon, elapsed(millis, false), WHITE, buff.description + elapsed(millis, true));
            } else {
                RspsHudTimers.timer(buff.end, buff.total, buff.icon, buff.description);
            }
        }
    }

    /** Tests: whether the buff [key] shows a running timer or counter now. */
    static boolean showing(String key) {
        Buff buff = BY_KEY.get(key);
        return buff != null && buff.value > 0 && (buff.mode != COUNTDOWN || buff.end > RspsHud.now()) && RspsHudConfig.bool(buff.setting);
    }

    /** Tests: every key the server may send, for the comparison with BuffTimers.Buff. */
    static java.util.Set<String> keys() {
        return BY_KEY.keySet();
    }
}
