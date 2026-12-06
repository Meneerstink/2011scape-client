import com.jagex.core.datastruct.key.Node;

/**
 * TESTHOOK-MENU-TEKST (nachtrun 05-12): the TestHook command 'menu <text>' clicks the open right-click menu line whose text contains
 * <text> (case ignored, colour tags stripped) instead of a fixed pixel. Chat 495f796f clicked Examine (bush) for Label Tile because
 * the line moved. Lives in the default package because MiniMenu does; TestHook reaches it by reflection.
 * Line baseline = MiniMenu.y + 31 + (innerEntryCount - index - 1) * 16 (MiniMenu.drawWithoutSprites); the click goes 5 px above it.
 */
public final class RspsMenuHook {
    private RspsMenuHook() {
    }

    /** "x y line" of the first matching line, or "err ..." (menu closed, collapsed or no match - then the lines it has). */
    public static String find(String wanted) {
        if (!MiniMenu.open) {
            return "err menu not open (right-click first)";
        }
        if (MiniMenu.collapsed) {
            return "err menu collapsed (grouped entries not supported)";
        }
        String needle = wanted.trim().toLowerCase();
        // SPELER-20261206-3: 'sub <text>' = a line of the open sub-menu (RuneLite 'Swap left-click' / 'Swap shift-click'), drawn
        // beside the menu: baseline openedEntryY + 31 + index * 16 (MiniMenu.drawOpenedPlain / the collapsed menu's open entry).
        if (needle.startsWith("sub ")) {
            needle = needle.substring(4).trim();
            final MiniMenuEntry sub = MiniMenu.openedEntry;
            if (sub == null) {
                return "err no sub-menu open (point at its row first)";
            }
            final StringBuilder seenSub = new StringBuilder();
            int i = 0;
            for (MiniMenuEntryInner e = (MiniMenuEntryInner) sub.innerEntries.first(); e != null; e = (MiniMenuEntryInner) sub.innerEntries.next()) {
                final String line = strip(MiniMenu.getLineText(e));
                if (line.toLowerCase().contains(needle)) {
                    final int y = MiniMenu.openedEntryY + 31 + i * 16 - 5;
                    final int x = MiniMenu.openedEntryX + Math.min(20, MiniMenu.openedEntryWidth / 2);
                    return x + " " + y + " " + line;
                }
                seenSub.append(i == 0 ? "" : " | ").append(line);
                i++;
            }
            return "err no sub-menu line with '" + needle + "' in: " + seenSub;
        }
        final StringBuilder seen = new StringBuilder();
        final Node sentinel = MiniMenu.innerEntryQueue.sentinel;
        int index = 0;
        for (Node n = sentinel.next; n != null && n != sentinel; n = n.next) {
            final String line = strip(MiniMenu.getLineText((MiniMenuEntryInner) n));
            if (line.toLowerCase().contains(needle)) {
                final int y = MiniMenu.y + 31 + (MiniMenu.innerEntryCount - index - 1) * 16 - 5;
                final int x = MiniMenu.x + Math.min(20, MiniMenu.width / 2);
                return x + " " + y + " " + line;
            }
            seen.append(index == 0 ? "" : " | ").append(line);
            index++;
        }
        return "err no line with '" + wanted + "' in: " + seen;
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("<[^>]*>", "").trim();
    }
}
