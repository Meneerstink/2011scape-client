import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * N189 / N72 (owner 2026-10-22 "spells verbergen en verslepen/herordenen zoals de RuneLite Spellbook-plugin ... volgorde wordt onthouden,
 * per boek"; 2026-10-31 18:2x DEFINITIEF: "met enable spellfiltering kun je vervolgens rechtermuisknop op spell doen hide unhide en je
 * kunt em ook verslepen"): RuneLite's Spellbook plugin inside the OSRS spell filtering of the three 667 books.
 * <ul>
 *   <li>"Enable spell reordering" / "Disable spell reordering" on the magic tab stone (RuneLite's own switch, apart from the game's "spell
 *       filtering"; SPELLBOOK-FILTER-OSRS, owner 2026-12-12), with RuneLite's chat line;</li>
 *   <li>while reordering every spell the filters let through has right-click "Hide" / "Unhide", a hidden spell stays, see-through
 *       (opacity 100), and a drag (no Shift) puts a spell in another spell's place, the ones between move up ({@link RspsIconDrag});</li>
 *   <li>not reordering: the hidden spells leave the book (the same layout route as the OSRS filters, {@link RspsSpellFilters#hidden}), the
 *       rest closes up; the player's order stays;</li>
 *   <li>while reordering "Reset spellbook layout" (N497: every spell back, the cache's order) for the open book.</li>
 * </ul>
 * Kept per book on the player's machine ({@code spellbook.properties} beside RuneLite-style {@code overlays.properties}), as RuneLite
 * keeps its plugin config.
 */
final class RspsSpellbookEdit {

    static final int ACTION_RESET = 1974;
    static final int ACTION_HIDE = 1975;
    static final int ACTION_REORDER = 1976;
    private static final int LOW = 2000;
    /** RuneLite SpellbookPlugin: a hidden spell shown while reordering, setOpacity(100). */
    static final int DIMMED = 100;
    /** RuneLite SpellbookPlugin.reordering. Not saved; a new client starts with it off. */
    static boolean reordering;

    /** Per book: the player's order (component hashes) and hidden spells. */
    static final Map<Integer, List<Integer>> order = new HashMap<>();
    static final Map<Integer, Set<Integer>> hiddenSpells = new HashMap<>();
    private static boolean loaded;

    private RspsSpellbookEdit() {
    }

    // ------------------------------------------------------------------------------------------------------- state

    static boolean isSpellOfBook(int hash) {
        return RspsSpellFilters.layoutSpells.contains(hash);
    }

    static boolean isHidden(int hash) {
        load();
        Set<Integer> set = hiddenSpells.get(hash >>> 16);
        return set != null && set.contains(hash);
    }

    static void toggleHidden(int hash) {
        load();
        Set<Integer> set = hiddenSpells.computeIfAbsent(hash >>> 16, k -> new LinkedHashSet<>());
        if (!set.remove(hash)) {
            set.add(hash);
        }
        save();
    }

    /** Moving / hiding is on: reordering, no filter menu open, the book on screen. */
    static boolean editable(int iface) {
        return reordering && !RspsSpellFilters.panelOpen && iface == RspsSpellFilters.currentBook() && RspsSpellFilters.bookShown(iface);
    }

    /**
     * The shown spells of a book in the player's order: the saved order first (spells still shown), then every other shown spell in
     * the cache's own order.
     */
    static List<Integer> ordered(List<Integer> cacheOrder, List<Integer> saved) {
        List<Integer> out = new ArrayList<>();
        if (saved != null) {
            for (Integer hash : saved) {
                if (cacheOrder.contains(hash) && !out.contains(hash)) {
                    out.add(hash);
                }
            }
        }
        for (Integer hash : cacheOrder) {
            if (!out.contains(hash)) {
                out.add(hash);
            }
        }
        return out;
    }

    /** Moves [moved] to the place of [target] in [list] (the rest shifts one place). */
    static List<Integer> move(List<Integer> list, int moved, int target) {
        List<Integer> out = new ArrayList<>(list);
        if (moved == target || !out.contains(moved) || !out.contains(target)) {
            return out;
        }
        int to = out.indexOf(target);
        out.remove(Integer.valueOf(moved));
        out.add(to, moved);
        return out;
    }

    // ------------------------------------------------------------------------------------- after every cache layout

    /**
     * RspsSpellFilters.decorate, before the OSRS grid: the shown spells take the cache's places in the player's order; while
     * reordering the hidden ones (still shown) are see-through.
     */
    static void apply(int iface) {
        load();
        List<Component> shown = new ArrayList<>();
        for (Integer hash : RspsSpellFilters.layoutSpells) {
            if ((hash >>> 16) != iface) {
                continue;
            }
            Component spell = InterfaceList.getComponent(hash, -1);
            if (spell == null) {
                continue;
            }
            see(spell, hash);
            if (!spell.hidden) {
                shown.add(spell);
            }
        }
        if (shown.size() < 2) {
            return;
        }
        shown.sort((a, b) -> a.originalY != b.originalY ? Integer.compare(a.originalY, b.originalY) : Integer.compare(a.originalX, b.originalX));
        List<Integer> cacheOrder = new ArrayList<>();
        List<int[]> places = new ArrayList<>();
        Map<Integer, Component> byHash = new HashMap<>();
        for (Component spell : shown) {
            cacheOrder.add(spell.slot);
            places.add(new int[] {spell.originalX, spell.originalY});
            byHash.put(spell.slot, spell);
        }
        List<Integer> mine = ordered(cacheOrder, order.get(iface));
        for (int i = 0; i < mine.size(); i++) {
            Component spell = byHash.get(mine.get(i));
            int[] at = places.get(i);
            if (spell.originalX != at[0] || spell.originalY != at[1]) {
                spell.originalX = at[0];
                spell.originalY = at[1];
                InterfaceManager.resizeAndReposition(spell);
                InterfaceManager.redraw(spell);
            }
        }
    }

    /** How see-through [hash] is: hidden while reordering (RuneLite), else faded while it can not be cast again (OSRS 2614). */
    private static void see(Component spell, int hash) {
        int wanted = reordering && isHidden(hash) ? DIMMED : RspsSpellFilters.recasting(hash, RspsHudTimers.recasting()) ? RspsSpellFilters.RECAST_FADE : 0;
        if (spell.transparency != wanted) {
            spell.transparency = wanted;
            InterfaceManager.redraw(spell);
        }
    }

    /** A cooldown started or ran out: only the see-through changes, nothing moves. */
    static void fade(int iface) {
        for (Integer hash : RspsSpellFilters.layoutSpells) {
            Component spell = (hash >>> 16) == iface ? InterfaceList.getComponent(hash, -1) : null;
            if (spell != null) {
                see(spell, hash);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------- moving

    /** RspsIconDrag: [c] is a spell of the open book that may be moved now. */
    static boolean movable(Component c) {
        return c != null && c.id == -1 && isSpellOfBook(c.slot) && editable(c.slot >>> 16);
    }

    /**
     * RspsIconDrag: spell [moved] dropped on spell [target] - it takes the target's place. RuneLite counts over the whole book, also the
     * spells a filter keeps out right now: those keep their place between their neighbours.
     */
    static void drop(int moved, int target) {
        if (moved == target || (target >>> 16) != (moved >>> 16)) {
            return;
        }
        int iface = moved >>> 16;
        order.put(iface, move(wholeBook(iface), moved, target));
        save();
        RspsSpellFilters.trace("moved " + (moved >>> 16) + ":" + (moved & 0xFFFF) + " to the place of " + (target & 0xFFFF));
        RspsSpellFilters.relayout();
    }

    /** Every spell of [iface] in the player's order (default: by level, the ones on screen as they stand there). */
    static List<Integer> wholeBook(int iface) {
        List<Component> spells = new ArrayList<>();
        List<Integer> out = new ArrayList<>();
        List<Integer> book = new ArrayList<>();
        for (Integer hash : RspsSpellFilters.layoutSpells) {
            if ((hash >>> 16) != iface) {
                continue;
            }
            Component spell = InterfaceList.getComponent(hash, -1);
            if (spell != null && !spell.hidden) {
                spells.add(spell);
            } else {
                out.add(hash);
            }
        }
        spells.sort((a, b) -> a.originalY != b.originalY ? Integer.compare(a.originalY, b.originalY) : Integer.compare(a.originalX, b.originalX));
        for (Component spell : spells) {
            book.add(spell.slot);
        }
        // A spell that is out goes in front of the first one on screen with a higher level.
        for (Integer hash : out) {
            int at = 0;
            while (at < book.size() && level(book.get(at)) <= level(hash)) {
                at++;
            }
            book.add(at, hash);
        }
        return ordered(book, order.get(iface));
    }

    /** The Magic level of spell [hash] (script 21's argument; 0 before its first redraw). */
    static int level(int hash) {
        int[] a = RspsSpellFilters.args.get(hash);
        return a == null ? 0 : a[3];
    }

    // ------------------------------------------------------------------------------------------------- menu

    /** InterfaceManager.addMiniMenuOptions (through RspsSpellFilters.addOptions): Hide / Unhide under the spell's own options. */
    static void addOptions(Component component) {
        if (component.id == -1 && isSpellOfBook(component.slot) && editable(component.slot >>> 16)) {
            MiniMenu.addEntryInner(false, -1, component.slot, component.id, component.slot, isHidden(component.slot) ? "Unhide" : "Hide", ACTION_HIDE + LOW, true, -1,
                component.opBase == null ? "" : component.opBase, 0L, false);
        }
    }

    /** The magic tab stone's right-click: RuneLite's switch and, while reordering, our reset (N497) - added first = listed lower. */
    static void addTabOptions(Component component) {
        if (reordering) {
            MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, "Reset spellbook layout", ACTION_RESET + LOW, true, -1, "", 0L, false);
        }
        MiniMenu.addEntryInner(false, -1, 0L, component.id, component.slot, reordering ? "Disable spell reordering" : "Enable spell reordering",
            ACTION_REORDER + LOW, true, -1, "", 0L, false);
    }

    static boolean handle(int action, long v1) {
        if (action == ACTION_RESET) {
            int iface = RspsSpellFilters.currentBook();
            load();
            order.remove(iface);
            hiddenSpells.remove(iface);
            save();
            RspsSpellFilters.trace("reset book " + iface);
            RspsSpellFilters.relayout();
            return true;
        }
        if (action == ACTION_REORDER) {
            reordering = !reordering;
            ChatHistory.add(0, 0, "", "", "", "Spell book reordering is now " + (reordering ? "enabled." : "disabled."));
            RspsSpellFilters.relayout();
            return true;
        }
        if (action == ACTION_HIDE) {
            toggleHidden((int) v1);
            RspsSpellFilters.relayout();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------- storage

    static File file() {
        return new File(RspsOverlayLayout.file().getParentFile(), "spellbook.properties");
    }

    static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        File file = file();
        if (!file.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(file)) {
            p.load(in);
        } catch (IOException ignored) {
            return;
        }
        for (String key : p.stringPropertyNames()) {
            String[] parts = key.split("\\.");
            if (parts.length != 2) {
                continue;
            }
            try {
                int iface = Integer.parseInt(parts[0]);
                List<Integer> hashes = new ArrayList<>();
                for (String s : p.getProperty(key).split(",")) {
                    if (!s.trim().isEmpty()) {
                        hashes.add((iface << 16) | Integer.parseInt(s.trim()));
                    }
                }
                if (parts[1].equals("order")) {
                    order.put(iface, hashes);
                } else if (parts[1].equals("hidden")) {
                    hiddenSpells.put(iface, new LinkedHashSet<>(hashes));
                }
            } catch (NumberFormatException ignored) {
                // a hand-edited line: skip it
            }
        }
    }

    static void save() {
        Properties p = new Properties();
        for (Map.Entry<Integer, List<Integer>> e : order.entrySet()) {
            p.setProperty(e.getKey() + ".order", components(e.getValue()));
        }
        for (Map.Entry<Integer, Set<Integer>> e : hiddenSpells.entrySet()) {
            p.setProperty(e.getKey() + ".hidden", components(e.getValue()));
        }
        File file = file();
        File dir = file.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
            return;
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            p.store(out, "78 client: spellbook order and hidden spells per book (interface.order / interface.hidden = component ids)");
        } catch (IOException ignored) {
            // not saved: the order still holds for this session
        }
    }

    private static String components(Iterable<Integer> hashes) {
        StringBuilder sb = new StringBuilder();
        for (Integer h : hashes) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(h & 0xFFFF);
        }
        return sb.toString();
    }
}
